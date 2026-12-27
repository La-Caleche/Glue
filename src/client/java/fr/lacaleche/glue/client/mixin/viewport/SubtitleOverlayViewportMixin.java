package fr.lacaleche.glue.client.mixin.viewport;

import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.SubtitleOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The HUD defers its subtitles past the end of its own scope, to show them over the screen. */
@Mixin(SubtitleOverlay.class)
public class SubtitleOverlayViewportMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void glue$beginViewport(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        GameViewportStage.beginGuiScope(graphics);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void glue$endViewport(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        GameViewportStage.endGuiScope(graphics);
    }
}
