package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import fr.lacaleche.glue.client.shader.ShaderSources;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;

/**
 * The compiled pipelines built from {@link ShaderSources}, which Glue owns and the game's own lookup finds here
 * first. The game's cache cannot hold them: it reads its shaders from resources and is closed at each resource
 * reload. Each is compiled again after a reload, since it may include a resource, and is drawn as it was until then.
 * Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class RuntimePipelines {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/runtime-shader");
    private static final Map<RenderPipeline, Live> LIVE = new IdentityHashMap<>();
    private static final Map<RenderPipeline, RuntimeCompile> RECOMPILES = new IdentityHashMap<>();

    private static int serial;
    private static boolean shutdown;

    private RuntimePipelines() {
    }

    /** An id no other build has, so that the compiler's messages name the build. */
    public static Identifier nextShaderId(Identifier location) {
        return location.withPath("runtime/" + location.getPath() + "/" + serial++);
    }

    /** Starts compiling {@code sources} into {@code pipeline}; nothing is kept here before {@link #register}. */
    public static RuntimeCompile compile(RenderPipeline pipeline, ShaderSources sources) {
        return RuntimeCompile.start(pipeline, new RuntimeShaderSource(sources, RuntimePipelines::readResource));
    }

    /** Keeps {@code compiled} and draws {@code pipeline} through it until its {@link #release}. */
    public static void register(RenderPipeline pipeline, ShaderSources sources, CompiledRenderPipeline compiled) {
        RenderSystem.assertOnRenderThread();
        LIVE.put(pipeline, new Live(sources, compiled));
    }

    /** The compiled form of a pipeline registered here, null for any other. */
    public static @Nullable CompiledRenderPipeline compiled(RenderPipeline pipeline) {
        Live live = LIVE.get(pipeline);
        return live == null ? null : live.compiled();
    }

    public static void release(RenderPipeline pipeline) {
        RenderSystem.assertOnRenderThread();
        RuntimeCompile recompile = RECOMPILES.remove(pipeline);
        if (recompile != null) recompile.cancel();
        Live live = LIVE.remove(pipeline);
        if (live != null) live.compiled().close();
    }

    /** Called once a resource reload has put the game's new pipelines in place. */
    public static void recompileAll() {
        if (shutdown) return;
        LIVE.forEach((pipeline, live) -> {
            RuntimeCompile previous = RECOMPILES.put(pipeline, compile(pipeline, live.sources()));
            if (previous != null) previous.cancel();
        });
    }

    /** Called as each frame ends: allows one more driver compile, which a pipeline waiting since a reload takes first. */
    public static void endFrame() {
        RuntimeCompile.endFrame();
        Iterator<Map.Entry<RenderPipeline, RuntimeCompile>> recompiles = RECOMPILES.entrySet().iterator();
        while (recompiles.hasNext()) {
            Map.Entry<RenderPipeline, RuntimeCompile> recompile = recompiles.next();
            if (!recompile.getValue().ready()) continue;
            replace(recompile.getKey(), recompile.getValue());
            recompiles.remove();
        }
    }

    /** Closes every pipeline, while the device they came from still exists. */
    public static void shutdown() {
        if (shutdown) return;
        shutdown = true;
        RECOMPILES.values().forEach(RuntimeCompile::cancel);
        RECOMPILES.clear();
        LIVE.values().forEach(live -> live.compiled().close());
        LIVE.clear();
    }

    private static void replace(RenderPipeline pipeline, RuntimeCompile recompile) {
        CompiledRenderPipeline compiled = recompile.finish();
        if (compiled == null) {
            LOGGER.error("[Glue] Runtime pipeline {} no longer compiles after the resource reload, and is drawn as before:\n{}",
                    pipeline.getLocation(), recompile.log());
            return;
        }
        Live replaced = LIVE.put(pipeline, new Live(LIVE.get(pipeline).sources(), compiled));
        replaced.compiled().close();
    }

    /** Runs on the compiler's threads, inside a native callback: an unreadable file is reported by the shader. */
    private static @Nullable String readResource(Identifier location) {
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty()) return null;
        try {
            return resource.get().readAllAsString();
        } catch (IOException e) {
            return "#error Couldn't read " + location + ": " + e.getMessage() + "\n";
        }
    }

    private record Live(ShaderSources sources, CompiledRenderPipeline compiled) {
    }
}
