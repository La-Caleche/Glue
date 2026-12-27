package fr.lacaleche.glue.client.mixin.shader;

import fr.lacaleche.glue.client.shader.ShaderContext;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class FrameEndMixin {

    /** Called once a frame, after it is presented, with or without a level. */
    @Inject(method = "endFrame", at = @At("TAIL"))
    private void glue$endFrame(CallbackInfo ci) {
        ShaderContext.get().endFrame();
    }
}
