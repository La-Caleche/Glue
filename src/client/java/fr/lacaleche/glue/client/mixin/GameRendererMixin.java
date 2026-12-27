package fr.lacaleche.glue.client.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.utils.FrameMatrices;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GameRendererMixin {

    @Unique
    private static final String RENDER_LEVEL = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZZ)V";

    @Shadow
    @Final
    private RenderTarget mainRenderTarget;

    /**
     * The projection the level is drawn with, which carries the view bobbing: one rebuilt from the camera alone would
     * make anything that unprojects the depth buffer drift against the world while the player moves.
     */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = RENDER_LEVEL))
    private void glue$captureProjection(CallbackInfo ci, @Local Matrix4f projectionMatrix) {
        FrameMatrices.captureProjection(projectionMatrix);
    }

    /**
     * When a frame has gizmos drawn on top of everything, chunk borders for one, the game clears the main depth for
     * them at the end of the world unless it needs a consistent depth. What draws at
     * {@link RenderEvents#WORLD_COMPOSITED} and {@link RenderEvents#POST_WORLD_RENDER} needs one, or it would show
     * through walls. The flag has no other effect on the level.
     */
    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = RENDER_LEVEL), index = 6)
    private boolean glue$keepMainDepth(boolean consistentDepthRequired) {
        return true;
    }

    /** Listeners may use raw GL: they get the main framebuffer bound, and leave the game's record of it right. */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = RENDER_LEVEL, shift = At.Shift.AFTER))
    private void glue$postWorldRender(CallbackInfo ci) {
        int framebuffer = FramebufferHelper.getFramebufferId(this.mainRenderTarget);
        GL20.glUseProgram(0);
        glue$bindFramebuffer(framebuffer);
        GL11.glViewport(0, 0, this.mainRenderTarget.width, this.mainRenderTarget.height);

        RenderEvents.POST_WORLD_RENDER.invoker().run();

        glue$bindFramebuffer(framebuffer);
    }

    /** Bound with raw GL, whatever {@link GlStateManager} believes, then through it so that it records it. */
    @Unique
    private static void glue$bindFramebuffer(int framebuffer) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
    }
}
