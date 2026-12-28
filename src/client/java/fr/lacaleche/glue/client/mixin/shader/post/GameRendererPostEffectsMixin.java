package fr.lacaleche.glue.client.mixin.shader.post;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import fr.lacaleche.glue.client.shader.effect.internal.ActivePostEffects;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Adds Glue's effects to those the game draws this frame, and sets the uniforms of the timed ones as each is drawn. */
@Environment(EnvType.CLIENT)
@Mixin(GameRenderer.class)
public class GameRendererPostEffectsMixin {

    @Shadow
    @Final
    private List<Identifier> requestedPostEffects;

    /** The list is rebuilt here each frame: the player's effects are in it, and the spectated entity's. */
    @Inject(method = "update", at = @At("TAIL"))
    private void glue$requestPostEffects(DeltaTracker deltaTracker, CallbackInfo ci) {
        ActivePostEffects.INSTANCE.appendTo(requestedPostEffects);
    }

    /** What is thrown from here is caught by the game, which leaves the effect out. */
    @WrapOperation(method = "applyPostEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/PostChain;process(Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;)V"))
    private void glue$drawPostEffect(PostChain chain, RenderTarget target, GraphicsResourceAllocator allocator,
                                     Operation<Void> original) {
        ActivePostEffects.INSTANCE.withTimedUniforms(chain, () -> original.call(chain, target, allocator));
    }
}
