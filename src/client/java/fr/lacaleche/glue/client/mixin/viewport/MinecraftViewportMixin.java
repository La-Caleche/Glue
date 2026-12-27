package fr.lacaleche.glue.client.mixin.viewport;

import com.mojang.blaze3d.platform.Window;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public class MinecraftViewportMixin {

    /** The camera reads the window's size for its projection and its frustum as it updates. */
    @Inject(method = "renderFrame", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;update(Lnet/minecraft/client/DeltaTracker;)V"))
    private void glue$beginGameViewport(boolean advanceGameTime, CallbackInfo ci) {
        GameViewportStage.beginFrame();
    }

    @Redirect(method = "resizeGui", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledWidth()I"))
    private int glue$screenResizeWidth(Window window) {
        return GameViewportStage.effectiveGuiWidth(window);
    }

    @Redirect(method = "resizeGui", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/Window;getGuiScaledHeight()I"))
    private int glue$screenResizeHeight(Window window) {
        return GameViewportStage.effectiveGuiHeight(window);
    }
}
