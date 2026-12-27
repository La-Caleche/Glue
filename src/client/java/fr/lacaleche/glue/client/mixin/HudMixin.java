package fr.lacaleche.glue.client.mixin;

import fr.lacaleche.glue.client.events.DebugEvents;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class HudMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void glue$beginViewport(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        GameViewportStage.beginGuiScope(graphics);
    }

    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V"))
    private void glue$renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        RenderEvents.RENDER_HUD.invoker().accept(graphics);
    }

    /** The viewport's scope ends first, so that listeners extract against the whole window. */
    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void glue$endViewport(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker, CallbackInfo ci) {
        GameViewportStage.endGuiScope(graphics);
        float tickDelta = deltaTracker.getGameTimeDeltaTicks();
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        RenderEvents.MAIN_RENDER.invoker().accept(graphics, tickDelta, screenWidth, screenHeight);
        DebugEvents.GUI_DEBUG_LAYERS.invoker().onRenderGuiDebug(graphics, tickDelta, screenWidth, screenHeight);
    }

    @Inject(method = "extractDebugOverlay", at = @At("HEAD"))
    private void glue$beginDebugViewport(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        GameViewportStage.beginGuiScope(graphics);
    }

    @Inject(method = "extractDebugOverlay", at = @At("RETURN"))
    private void glue$endDebugViewport(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        GameViewportStage.endGuiScope(graphics);
    }
}
