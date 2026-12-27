package fr.lacaleche.glue.client.render.outline;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.lacaleche.glue.client.render.WorldLines;
import fr.lacaleche.glue.math.Color;
import fr.lacaleche.glue.shaper.ShapeGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

public class SimpleBlockOutlineRenderer implements GlueOutlineRenderer {

    private static final float OUTLINE_ALPHA = 0.4f;

    @Override
    public void render(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector, BlockPos blockPos, Vec3 cameraPos) {
        render(client, world, voxelShape, matrices, collector, blockPos, cameraPos, Color.BLACK);
    }

    @Override
    public void render(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector, BlockPos blockPos, Vec3 cameraPos, Color color) {
        collector.submitCustomGeometry(matrices, WorldLines.type(),
                (pose, consumer) -> renderShape(voxelShape, pose, consumer, color));
    }

    @Override
    public void renderCollisionBox(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector) {
        renderCollisionBox(client, world, voxelShape, matrices, collector, Color.RED);
    }

    @Override
    public void renderCollisionBox(Minecraft client, Level world, VoxelShape voxelShape, PoseStack matrices, SubmitNodeCollector collector, Color color) {
        collector.submitCustomGeometry(matrices, WorldLines.type(),
                (pose, consumer) -> renderShape(voxelShape, pose, consumer, color));
    }

    @Override
    public void renderPart(Minecraft client, Level world, ShapeGeometry.AlignedPart part, PoseStack matrices,
                           SubmitNodeCollector collector, BlockPos blockPos, Vec3 cameraPos, Color color) {
        collector.submitCustomGeometry(matrices, WorldLines.type(),
                (pose, consumer) -> renderEdges(part::forAllEdges, pose, consumer, color));
    }

    /** Draws the shape's edges, each vertex with the {@link WorldLines#width() width} of a line. */
    protected void renderShape(VoxelShape voxelShape, PoseStack.Pose transform, VertexConsumer consumer, Color color) {
        renderEdges(voxelShape::forAllEdges, transform, consumer, color);
    }

    /** Draws each edge {@code edges} gives as a line, each vertex with the {@link WorldLines#width() width} of one. */
    protected void renderEdges(Consumer<Shapes.DoubleLineConsumer> edges, PoseStack.Pose transform, VertexConsumer consumer,
                               Color color) {
        float width = WorldLines.width();
        edges.accept((x1, y1, z1, x2, y2, z2) -> {
            float xDiff = (float) (x2 - x1);
            float yDiff = (float) (y2 - y1);
            float zDiff = (float) (z2 - z1);
            float length = Mth.sqrt(xDiff * xDiff + yDiff * yDiff + zDiff * zDiff);
            if (length < 1e-6f) return;

            xDiff /= length;
            yDiff /= length;
            zDiff /= length;

            float r = color.getRed() / 255.0f;
            float g = color.getGreen() / 255.0f;
            float b = color.getBlue() / 255.0f;

            consumer.addVertex(transform.pose(), (float) x1, (float) y1, (float) z1)
                    .setColor(r, g, b, OUTLINE_ALPHA)
                    .setNormal(transform, xDiff, yDiff, zDiff)
                    .setLineWidth(width);
            consumer.addVertex(transform.pose(), (float) x2, (float) y2, (float) z2)
                    .setColor(r, g, b, OUTLINE_ALPHA)
                    .setNormal(transform, xDiff, yDiff, zDiff)
                    .setLineWidth(width);
        });
    }

}
