package fr.lacaleche.glue.client.render.outline;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.lacaleche.glue.math.Color;
import fr.lacaleche.glue.shaper.PlacedGeometry;
import fr.lacaleche.glue.shaper.ShapeGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

import java.util.List;

public interface GlueOutlineRenderer {

    void render(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector, BlockPos blockPos, Vec3 cameraPos);

    void render(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector, BlockPos blockPos, Vec3 cameraPos, Color color);

    void renderCollisionBox(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector);

    void renderCollisionBox(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector, Color color);

    /**
     * Outlines a block's geometry exactly, at any angle: each axis-aligned part of each placed
     * geometry goes through {@link #renderPart} under the matrix that places it.
     */
    default void render(Minecraft client, Level world, List<PlacedGeometry> geometry, PoseStack matrices,
                        SubmitNodeCollector collector, BlockPos blockPos, Vec3 cameraPos, Color color) {
        for (PlacedGeometry placed : geometry) {
            for (ShapeGeometry.AlignedPart part : placed.geometry().alignedParts()) {
                matrices.pushPose();
                matrices.mulPose(new Matrix4f(placed.transform()).mul(part.matrix()));
                renderPart(client, world, part, matrices, collector, blockPos, cameraPos, color);
                matrices.popPose();
            }
        }
    }

    /**
     * Outlines one aligned part of a geometry, already placed by {@code matrices}. Draws its shape
     * through {@link #render(Minecraft, Level, VoxelShape, PoseStack, SubmitNodeCollector, BlockPos, Vec3, Color)},
     * so a renderer that draws a voxel shape draws geometry too; drawing the part's kept edges
     * instead avoids walking the shape every frame.
     */
    default void renderPart(Minecraft client, Level world, ShapeGeometry.AlignedPart part, PoseStack matrices,
                            SubmitNodeCollector collector, BlockPos blockPos, Vec3 cameraPos, Color color) {
        render(client, world, part.shape(), matrices, collector, blockPos, cameraPos, color);
    }

}
