package fr.lacaleche.glue.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.lacaleche.glue.block.GlueBlock;
import fr.lacaleche.glue.client.events.DebugEvents;
import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import fr.lacaleche.glue.client.registries.GlueOutlineRenderers;
import fr.lacaleche.glue.client.render.outline.GlueOutlineRenderer;
import fr.lacaleche.glue.math.Color;
import fr.lacaleche.glue.shaper.PlacedGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

public class BlockRenderer {

    /**
     * One box around a geometry block's model, so breaking it bursts like a vanilla block of that
     * size rather than once per box of its voxel shape.
     */
    public static VoxelShape getBreakParticleShape(BlockState blockState, ClientLevel world, BlockGetter blockView,
                                                   BlockPos blockPos) {
        if (!(blockState.getBlock() instanceof GlueBlock glueBlock))
            return null;
        List<PlacedGeometry> geometry = glueBlock.getGeometry(blockState, blockView, blockPos);
        AABB bounds = geometry == null ? null : PlacedGeometry.bounds(geometry);
        if (bounds != null) return Shapes.create(bounds);
        return blockState.getBlock().getBlockSupportShape(blockState, blockView, blockPos);
    }

    public static boolean drawBlockOutline(Minecraft client, Level world, Vec3 camera, HitResult hitResult,
                                           PoseStack matrices, SubmitNodeCollector collector) {
        if (!(hitResult instanceof BlockHitResult target) || world == null || client.player == null)
            return false;

        final BlockPos pos = target.getBlockPos();
        final BlockState blockstate = world.getBlockState(pos);
        final Block block = blockstate.getBlock();

        if (!world.getWorldBorder().isWithinBounds(pos) || !(blockstate.getBlock() instanceof GlueBlock glueBlock))
            return false;

        final List<PlacedGeometry> geometry = glueBlock.getGeometry(blockstate, world, pos);
        final VoxelShape shape = blockstate.getShape(world, pos, CollisionContext.of(client.player));

        // ReloadableRegistry handles both JSON and Java entries — single lookup
        GlueOutlineRenderer resolved = GlueClientRegistries.OUTLINE_RENDERERS.get(glueBlock.getOutlineRenderer());
        final GlueOutlineRenderer renderer = resolved != null ? resolved : GlueOutlineRenderers.BASE_OUTLINE;

        DebugEvents.BLOCK_OUTLINE.invoker().onRenderBlockOutline(client, world, pos, blockstate, camera, hitResult,
                matrices, collector);

        matrices.pushPose();
        try {
            matrices.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            if (geometry != null) renderer.render(client, world, geometry, matrices, collector, pos, camera, Color.BLACK);
            else renderer.render(client, world, shape, matrices, collector, pos, camera, Color.BLACK);
            // Hitboxes (F3+B) also show what the targeted block collides with.
            if (client.debugEntries.isCurrentlyEnabled(DebugScreenEntries.ENTITY_HITBOXES)) {
                renderer.renderCollisionBox(client, world, blockstate.getCollisionShape(world, pos, CollisionContext.of(client.player)),
                        matrices, collector, Color.RED);
            }
        } finally {
            matrices.popPose();
        }

        return true;
    }

}
