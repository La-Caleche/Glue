package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import fr.lacaleche.glue.client.mixin.shader.post.PostChainAccessor;
import fr.lacaleche.glue.client.mixin.shader.post.PostPassAccessor;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

@Environment(EnvType.CLIENT)
public record PostShaderHandle(Identifier id, Set<Identifier> externalTargets) {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/shader");
    /**
     * Per-ID set of handles that have already logged a missing-chain warning this session.
     */
    private static final Set<Identifier> WARNED_IDS = ConcurrentHashMap.newKeySet();

    public PostShaderHandle {
        externalTargets = Set.copyOf(externalTargets);
    }

    /**
     * Clears the warning history so each handle will warn again after a resource reload.
     */
    public static void clearWarnings() {
        WARNED_IDS.clear();
    }

    @Nullable
    public PostChain get() {
        return Minecraft.getInstance().getShaderManager().getPostChain(this.id, this.externalTargets);
    }

    public void setUniform(String blockName, int bufferSize, Consumer<Std140Builder> writer) {
        PostChain chain = this.get();
        if (chain == null) return;

        for (PostPass pass : ((PostChainAccessor) chain).glue$getPasses()) {
            Map<String, GpuBuffer> uniforms = ((PostPassAccessor) pass).glue$getCustomUniforms();
            GpuBuffer existing = uniforms.get(blockName);
            if (existing == null) continue;

            GpuBuffer newBuffer;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                Std140Builder builder = Std140Builder.onStack(stack, bufferSize);
                writer.accept(builder);
                newBuffer = RenderSystem.getDevice().createBuffer(
                        () -> this.id + " / " + blockName,
                        GpuBuffer.USAGE_UNIFORM,
                        builder.get()
                );
            }

            uniforms.put(blockName, newBuffer);
            existing.close();
        }
    }

    public void apply(RenderTarget target, GraphicsResourceAllocator resourceAllocator) {
        PostChain chain = this.get();
        if (chain == null) {
            if (WARNED_IDS.add(this.id)) {
                LOGGER.warn("[Glue] Post chain '{}' not available", this.id);
            }
            return;
        }

        // A shader pack would send the chain's passes on the main target to its own targets.
        RenderCompat.withIrisBypass(() -> chain.process(target, resourceAllocator));
    }

    public void addToFrame(FrameGraphBuilder frameGraphBuilder, int width, int height,
                           PostChain.TargetBundle targetBundle) {
        PostChain chain = this.get();
        if (chain != null) {
            chain.addToFrame(frameGraphBuilder, width, height, targetBundle);
        }
    }
}
