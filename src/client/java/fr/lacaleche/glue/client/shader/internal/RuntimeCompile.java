package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/**
 * One compile of a runtime pipeline by the game's device. Its text is checked and translated in the background; the
 * driver then compiles it in {@link #finish()}, on the render thread, which waits for it. So {@link #ready()} lets
 * one compile a frame finish, and compiles started together spread over frames. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class RuntimeCompile {

    /** Whether the driver compiled a pipeline since the last {@link #endFrame()}. */
    private static boolean finishedThisFrame;

    private final RenderPipeline pipeline;
    private final CompileScope scope = new CompileScope();
    private final CompletableFuture<CompiledRenderPipeline.Pending> translation;
    private boolean ended;

    private RuntimeCompile(RenderPipeline pipeline, ShaderSource source) {
        this.pipeline = pipeline;
        this.translation = scope.during(() -> RenderSystem.getDevice()
                .compilePipeline(pipeline, source, scope.wrapping(Util.backgroundExecutor())));
        translation.whenComplete((pending, failure) -> source.close());
    }

    /** Starts compiling {@code pipeline} from {@code source}, which is closed once it has been read. */
    public static RuntimeCompile start(RenderPipeline pipeline, ShaderSource source) {
        RenderSystem.assertOnRenderThread();
        return new RuntimeCompile(pipeline, source);
    }

    /** Lets another compile finish; called as each frame ends. */
    static void endFrame() {
        finishedThisFrame = false;
    }

    /** Whether {@link #finish()} is worth calling now: the text is translated, and the frame has room for a compile. */
    public boolean ready() {
        RenderSystem.assertOnRenderThread();
        if (ended) return false;
        return translation.isDone() && (!finishedThisFrame || refused());
    }

    /**
     * Waits for the translation if it is not done, then has the driver compile it.
     *
     * @return the pipeline, which the caller now closes, or null when it did not compile: {@link #log()} says why
     */
    public @Nullable CompiledRenderPipeline finish() {
        RenderSystem.assertOnRenderThread();
        if (ended) throw new IllegalStateException("Compile of " + pipeline.getLocation() + " already finished");
        ended = true;
        try {
            CompiledRenderPipeline.Pending translated = translation.join();
            if (!refused()) finishedThisFrame = true;
            return scope.during(translated::finishCompile);
        } catch (CompletionException e) {
            scope.add("Couldn't compile pipeline (" + pipeline.getLocation() + "): " + e.getCause());
            return null;
        }
    }

    /** What the compiler and the driver said, empty when all went well. */
    public String log() {
        return scope.text();
    }

    /** Drops the compile. The driver compiles nothing more of it, and what the translation made is freed. */
    public void cancel() {
        RenderSystem.assertOnRenderThread();
        if (ended) return;
        ended = true;
        scope.abandon();
        // The game frees a translation only as it finishes, which stops at once for an abandoned one.
        translation.thenAcceptAsync(translated -> scope.during(translated::finishCompile), Minecraft.getInstance());
    }

    /**
     * Whether the translation already failed, so that finishing costs nothing. The game says why before it gives up;
     * what it then returns cannot tell, since Iris wraps it.
     */
    private boolean refused() {
        return translation.isCompletedExceptionally() || !scope.text().isEmpty();
    }
}
