package fr.lacaleche.glue.client.mixin.viewport.axiom;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Shows Axiom's context menu in the game viewport. The menu is a screen the game does not know of: Axiom extracts it
 * after the game's GUI, laid out against the whole window, and hands it the mouse itself.
 *
 * <p>Axiom moves and drags the pointer through {@code MouseHandler.getScaledXPos}, which already answers in the
 * viewport's space. It takes three positions from the window instead: the clicks, the scroll, and the pointer the menu
 * is drawn with.
 *
 * <p>The class and each of its methods are optional, the methods named with their whole signature: one that Axiom
 * changes is left alone instead of stopping the game.
 */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.ContextMenuManager")
public class AxiomContextMenuViewportMixin {

    @WrapMethod(method = "render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", require = 0)
    private void glue$renderInViewport(GuiGraphicsExtractor graphics, int screenWidth, int screenHeight,
                                       float partialTick, Operation<Void> original) {
        if (!GameViewportStage.confinesGui()) {
            original.call(graphics, screenWidth, screenHeight, partialTick);
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        GameViewportStage.beginGuiScope(graphics);
        try {
            original.call(graphics, GameViewportStage.effectiveGuiWidth(window),
                    GameViewportStage.effectiveGuiHeight(window), partialTick);
        } finally {
            GameViewportStage.endGuiScope(graphics);
        }
    }

    @WrapOperation(method = "render(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"),
            require = 0)
    private void glue$extractWithPointer(Screen menu, GuiGraphicsExtractor graphics, int mouseX, int mouseY,
                                         float partialTick, Operation<Void> original) {
        original.call(menu, graphics, (int) glue$viewportXOr(mouseX), (int) glue$viewportYOr(mouseY), partialTick);
    }

    @ModifyVariable(method = {"mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)V",
            "mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)V"}, at = @At("HEAD"), argsOnly = true,
            require = 0)
    private MouseButtonEvent glue$buttonInViewport(MouseButtonEvent event) {
        return new MouseButtonEvent(glue$viewportXOr(event.x()), glue$viewportYOr(event.y()), event.buttonInfo());
    }

    @WrapMethod(method = "mouseScrolled(DDDD)Z", require = 0)
    private boolean glue$scrollInViewport(double mouseX, double mouseY, double scrollX, double scrollY,
                                          Operation<Boolean> original) {
        return original.call(glue$viewportXOr(mouseX), glue$viewportYOr(mouseY), scrollX, scrollY);
    }

    /** The pointer's X in the viewport, or {@code axiomX} without one. */
    @Unique
    private static double glue$viewportXOr(double axiomX) {
        if (!GameViewportStage.confinesGui()) return axiomX;

        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
    }

    @Unique
    private static double glue$viewportYOr(double axiomY) {
        if (!GameViewportStage.confinesGui()) return axiomY;

        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
    }
}
