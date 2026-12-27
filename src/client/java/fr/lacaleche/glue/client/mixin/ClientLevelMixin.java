package fr.lacaleche.glue.client.mixin;

import fr.lacaleche.glue.client.events.ParticleManagerEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ClientLevel.class)
public class ClientLevelMixin {

    @Redirect(method = "addDestroyBlockEffect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getShape(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/phys/shapes/VoxelShape;"))
    private VoxelShape glue$breakParticlesShape(BlockState state, BlockGetter getter, BlockPos pos) {
        return ParticleManagerEvents.BLOCK_BREAK.invoker()
                .onGetBreakParticlesShape(state, (ClientLevel) (Object) this, getter, pos);
    }
}
