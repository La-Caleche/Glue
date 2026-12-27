package fr.lacaleche.glue.client.mixin;

import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.shader.ShaderContext;
import fr.lacaleche.glue.client.utils.FrameMatrices;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Applied after Iris's mixin, which has the default priority and writes its pack's final pass at the point where
 * {@link RenderEvents#WORLD_COMPOSITED} fires. Before that pass, a draw on the main target is redirected to the pack's own targets or
 * lost, without a word; after it, the main target holds the final image.
 */
@Environment(EnvType.CLIENT)
@Mixin(value = LevelRenderer.class, priority = 1100)
public class LevelRendererMixin {

    @Shadow
    @Final
    private SubmitNodeStorage submitNodeStorage;

    /** The view is read here and not where the projection is: Iris moves the view bobbing into it in between. */
    @Inject(method = "render", at = @At("HEAD"))
    private void glue$beginLevel(GraphicsResourceAllocator resourceAllocator, boolean renderOutline,
                                 CameraRenderState cameraState, GpuBufferSlice terrainFog, Vector4f fogColor,
                                 boolean shouldRenderSky, boolean consistentDepthRequired, CallbackInfo ci) {
        RenderCompat.resetFrameCache();
        FrameMatrices.captureView(cameraState.viewRotationMatrix, cameraState.pos);
        ShaderContext.get().beginLevel(submitNodeStorage);
    }

    /** The frame graph has run and the model-view the level was drawn with is still in place. */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;"))
    private void glue$worldComposited(CallbackInfo ci) {
        ShaderContext.get().duringWorldComposited(() -> RenderEvents.WORLD_COMPOSITED.invoker().run());
    }
}
