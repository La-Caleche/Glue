package fr.lacaleche.glue.client.mixin.viewport.axiom;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.mojang.blaze3d.platform.Window;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps the flight speed bar of Axiom's hotbar menu under the pointer in the game viewport. While dragged, the bar
 * ignores the pointer it is given: it reads the mouse's raw Y and scales it by the window's heights, which are the
 * viewport's then, so the viewport's origin is lost.
 */
@Pseudo
@Mixin(targets = "com.moulberry.axiom.screen.SwitchHotbarScreen")
public class AxiomHotbarMenuViewportMixin {

    /** The raw Y that Axiom's scale turns into the pointer's Y in the viewport. */
    @ModifyExpressionValue(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/MouseHandler;ypos()D"), require = 0)
    private double glue$rawYInViewport(double rawY) {
        if (!GameViewportStage.confinesGui()) return rawY;

        Minecraft minecraft = Minecraft.getInstance();
        Window window = minecraft.getWindow();
        return minecraft.mouseHandler.getScaledYPos(window) * window.getScreenHeight() / window.getGuiScaledHeight();
    }
}
