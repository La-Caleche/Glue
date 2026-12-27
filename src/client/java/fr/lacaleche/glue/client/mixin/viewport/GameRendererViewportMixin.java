package fr.lacaleche.glue.client.mixin.viewport;

import com.mojang.blaze3d.pipeline.RenderTarget;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class GameRendererViewportMixin {

    /** The camera reads the window's size for its projection and its frustum as it updates. */
    @Inject(method = "update", at = @At("HEAD"))
    private void glue$beginViewportFrame(DeltaTracker deltaTracker, CallbackInfo ci) {
        GameViewportStage.beginFrame();
    }

    @Inject(method = "extract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;extractRenderState(Lnet/minecraft/client/DeltaTracker;ZZ)V"))
    private void glue$beginViewportGui(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        GameViewportStage.beginGui();
    }

    @Inject(method = "render", at = @At("HEAD"))
    private void glue$beginViewportWorld(CallbackInfo ci) {
        GameViewportStage.beginWorld();
    }

    /** The post effects are applied, the GUI is next, and the game clears the main depth in between. */
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/fog/FogRenderer;endFrame()V"))
    private void glue$endViewportWorld(CallbackInfo ci) {
        GameViewportStage.endWorld((GameRenderer) (Object) this);
    }

    /** Only the accessor is overridden: the world and the blur read the field, and keep the target the game resizes. */
    @Inject(method = "mainRenderTarget", at = @At("HEAD"), cancellable = true)
    private void glue$viewportTarget(CallbackInfoReturnable<RenderTarget> cir) {
        RenderTarget override = GameViewportStage.renderTargetOverride();
        if (override != null) cir.setReturnValue(override);
    }
}
