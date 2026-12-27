package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.shader.internal.BatchBuffers;
import fr.lacaleche.glue.client.shader.internal.RuntimePipelines;
import fr.lacaleche.glue.client.shader.internal.SceneCopy;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;

import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Where a {@link GluePipeline#wrap() wrap} draws now, and what its shaders may read of the scene: the world's image
 * while {@link RenderEvents#WORLD_COMPOSITED} fires, or the pass opened around the wrap, such as a scene's.
 *
 * <p>The methods marked {@link ApiStatus.Internal} are Glue's own. Render thread only.</p>
 */
@Environment(EnvType.CLIENT)
public final class ShaderContext {

    private static final ShaderContext INSTANCE = new ShaderContext();

    private final BatchBuffers batchBuffers = new BatchBuffers();
    private final SceneCopy sceneDepthCopy = new SceneCopy("Glue scene depth copy");
    private final SceneCopy sceneColorCopy = new SceneCopy("Glue scene colour copy");

    /** The pass opened around the draws, null while there is none. */
    private @Nullable RenderPassDescriptor openPass;
    /** Whether the world's image is whole and still the one drawn on; see {@link RenderEvents#WORLD_COMPOSITED}. */
    private boolean worldComposited;
    /** Kept from frame to frame, since its reader comes after the wrap that drew it. */
    private @Nullable RenderTarget isolatedTarget;

    private ShaderContext() {
    }

    public static ShaderContext get() {
        return INSTANCE;
    }

    /** Whether wraps draw into a target opened around them, a scene's or the bloom's, and not onto the world. */
    public boolean isCapturing() {
        return openPass != null;
    }

    /** What the last {@link GluePipeline#wrapIsolated() isolated wrap} drew, null before the first. */
    public @Nullable RenderTarget getIsolatedTarget() {
        return isolatedTarget;
    }

    /**
     * The scene's depth as it stands the first time a frame asks for it, for a shader that samples it while drawing
     * into the scene. Null outside {@link RenderEvents#WORLD_COMPOSITED}.
     *
     * @throws IllegalStateException when it is first asked for with a render pass open, as in a
     *                               {@link RenderPassBinder}: ask before the wrap ends its batch
     */
    public @Nullable GpuTextureView sceneDepthCopy() {
        return copy(sceneDepthCopy, mainTarget().getDepthTexture());
    }

    /**
     * The world's image as it stands the first time a frame asks for it, the shader pack's final one under a pack,
     * for a shader that samples what is behind what it draws. Null outside {@link RenderEvents#WORLD_COMPOSITED}.
     *
     * @throws IllegalStateException as {@link #sceneDepthCopy()}
     */
    public @Nullable GpuTextureView sceneColorCopy() {
        return copy(sceneColorCopy, mainTarget().getColorTexture());
    }

    /** Fires {@link RenderEvents#WORLD_COMPOSITED} through {@code listeners}, which may draw onto the world. */
    @ApiStatus.Internal
    public void duringWorldComposited(Runnable listeners) {
        sceneDepthCopy.expire();
        sceneColorCopy.expire();
        worldComposited = true;
        try {
            listeners.run();
        } finally {
            worldComposited = false;
        }
    }

    /** Runs {@code draw} with its wraps drawing in {@code pass}, which each batch opens again: it must clear nothing. */
    @ApiStatus.Internal
    public void drawInto(RenderPassDescriptor pass, Runnable draw) {
        RenderPassDescriptor around = openPass;
        openPass = pass;
        try {
            draw.run();
        } finally {
            openPass = around;
        }
    }

    /** @throws IllegalStateException when the world's image cannot be drawn on now */
    @ApiStatus.Internal
    public void requireWorldComposited(String what) {
        if (!worldComposited)
            throw new IllegalStateException(what + " draws onto the finished world, so only while"
                    + " RenderEvents.WORLD_COMPOSITED fires");
    }

    /** Called once a frame, as it ends, in menus too. */
    @ApiStatus.Internal
    public void endFrame() {
        batchBuffers.endFrame();
        RuntimePipelines.endFrame();
    }

    /** Frees everything held here; called when the client stops. */
    @ApiStatus.Internal
    public void cleanup() {
        RenderSystem.assertOnRenderThread();
        batchBuffers.cleanup();
        sceneDepthCopy.cleanup();
        sceneColorCopy.cleanup();
        if (isolatedTarget != null) isolatedTarget.destroyBuffers();
        isolatedTarget = null;
    }

    BatchBuffers batchBuffers() {
        return batchBuffers;
    }

    /** @throws IllegalStateException when a wrap has nothing to draw on now */
    void requireTarget() {
        if (openPass == null && !worldComposited)
            throw new IllegalStateException("GluePipeline.wrap() draws onto the finished world while"
                    + " RenderEvents.WORLD_COMPOSITED fires, or inside an AbstractSceneRenderer. Opaque or cut out"
                    + " geometry can be drawn with the world itself instead, submitted from its renderer, where a"
                    + " shader pack draws it with its own program:"
                    + " collector.submitCustomGeometry(pose, pipeline.renderType(texture), ...)");
    }

    /** The pass a batch draws in: the isolated target's, else the one opened around it, else the world's. */
    RenderPassDescriptor passFor(boolean isolated) {
        RenderTarget main = mainTarget();
        if (isolated) {
            isolatedTarget = FramebufferHelper.resizeOrCreate(isolatedTarget, main.width, main.height);
            return RenderPassDescriptor.builder(() -> "Glue isolated wrap")
                    .withColorAttachment(isolatedTarget.getColorTextureView(), Optional.of(new Vector4f()))
                    .withDepthAttachment(isolatedTarget.getDepthTextureView(), OptionalDouble.of(0.0))
                    .build();
        }
        if (openPass != null) return openPass;
        return FramebufferHelper.passOver(() -> "Glue wrap", main);
    }

    private @Nullable GpuTextureView copy(SceneCopy copy, @Nullable GpuTexture source) {
        RenderSystem.assertOnRenderThread();
        return worldComposited && source != null ? copy.of(source) : null;
    }

    private static RenderTarget mainTarget() {
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }
}
