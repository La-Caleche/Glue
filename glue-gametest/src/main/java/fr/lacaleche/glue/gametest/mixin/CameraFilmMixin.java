package fr.lacaleche.glue.gametest.mixin;

import fr.lacaleche.glue.gametest.CameraPose;
import fr.lacaleche.glue.gametest.internal.film.FilmView;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Places the camera on the film pose while the player stays where it is, unrendered. */
@Mixin(Camera.class)
public abstract class CameraFilmMixin {

    @Shadow
    protected abstract void setRotation(float yRot, float xRot);

    @Shadow
    protected abstract void setPosition(Vec3 position);

    @Inject(method = "alignWithEntity", at = @At("TAIL"))
    private void glueGametest$filmPose(float partialTicks, CallbackInfo ci) {
        CameraPose pose = FilmView.pose();
        if (pose == null) return;
        this.setRotation(pose.yaw(), pose.pitch());
        this.setPosition(pose.eye());
    }

    /** The film pose's field of view replaces the option and its sprint and effect modifiers. */
    @Inject(method = {"calculateFov", "calculateHudFov"}, at = @At("HEAD"), cancellable = true)
    private void glueGametest$filmFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
        CameraPose pose = FilmView.pose();
        if (pose != null) cir.setReturnValue(pose.fov());
    }
}
