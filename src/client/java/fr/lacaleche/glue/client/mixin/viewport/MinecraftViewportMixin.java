package fr.lacaleche.glue.client.mixin.viewport;

import com.mojang.blaze3d.platform.Window;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Minecraft.class)
public class MinecraftViewportMixin {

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
