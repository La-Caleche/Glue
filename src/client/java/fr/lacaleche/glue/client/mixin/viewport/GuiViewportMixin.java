package fr.lacaleche.glue.client.mixin.viewport;

import com.mojang.blaze3d.platform.Window;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Lays screens out against the active game viewport and extracts them inside it. */
@Mixin(Gui.class)
public class GuiViewportMixin {

    @Redirect(method = "setScreen", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledWidth()I"))
    private int glue$screenInitWidth(Window window) {
        return GameViewportStage.effectiveGuiWidth(window);
    }

    @Redirect(method = "setScreen", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledHeight()I"))
    private int glue$screenInitHeight(Window window) {
        return GameViewportStage.effectiveGuiHeight(window);
    }

    @Redirect(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"))
    private void glue$extractScreenInViewport(Screen screen, GuiGraphicsExtractor graphics,
                                              int mouseX, int mouseY, float deltaTick) {
        GameViewportStage.beginGuiScope(graphics);
        try {
            screen.extractRenderStateWithTooltipAndSubtitles(graphics, mouseX, mouseY, deltaTick);
        } finally {
            GameViewportStage.endGuiScope(graphics);
        }
    }
}
