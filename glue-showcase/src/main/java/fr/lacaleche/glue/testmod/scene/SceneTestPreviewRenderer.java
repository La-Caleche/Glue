package fr.lacaleche.glue.testmod.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.lacaleche.glue.client.render.WorldLines;
import fr.lacaleche.glue.client.render.scene.BlockSceneRenderer;
import fr.lacaleche.glue.data.components.TransformationComponent;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Positions each block using its preview transform; the base renderer draws them in one pass. */
final class SceneTestPreviewRenderer extends BlockSceneRenderer {

    private final SceneTestController controller;

    SceneTestPreviewRenderer(SceneTestController controller) {
        this.controller = controller;
        this.setHalfExtentX(SceneTestController.HALF_X);
        this.setHalfExtentZ(SceneTestController.HALF_Z);
        this.setMinY(SceneTestController.MIN_Y);
        this.setMaxY(SceneTestController.MAX_Y);
    }

    @Override
    protected void renderBlock(PoseStack matrices, BlockPos position, BlockState state, int x, int y, int z) {
        TransformationComponent transform = this.controller.getBlockTransform(position);
        if (transform == null) {
            super.renderBlock(matrices, position, state, x, y, z);
            return;
        }
        matrices.translate(transform.translation().x(), transform.translation().y(), transform.translation().z());
        matrices.rotate(transform.leftRotation());
        matrices.scale(transform.scale().x(), transform.scale().y(), transform.scale().z());
        matrices.rotate(transform.rightRotation());
        matrices.translate(-0.5f, -0.5f, -0.5f);
    }

    @Override
    protected void renderGrid(PoseStack matrices) {
        this.drawSubmits(collector ->
                collector.submitCustomGeometry(matrices, RenderTypes.linesTranslucent(), SceneTestPreviewRenderer::grid));
    }

    private static void grid(PoseStack.Pose pose, VertexConsumer lines) {
        int min = -5;
        int max = 6;
        for (int step = min; step <= max; step++) {
            line(pose, lines, step, min, step, max);
            line(pose, lines, min, step, max, step);
        }
    }

    private static void line(PoseStack.Pose pose, VertexConsumer lines, float fromX, float fromZ, float toX, float toZ) {
        float normalX = Math.signum(toX - fromX);
        float normalZ = Math.signum(toZ - fromZ);
        float width = WorldLines.width();
        lines.addVertex(pose, fromX, 0, fromZ).setColor(1f, 1f, 1f, 0.4f).setNormal(pose, normalX, 0, normalZ).setLineWidth(width);
        lines.addVertex(pose, toX, 0, toZ).setColor(1f, 1f, 1f, 0.4f).setNormal(pose, normalX, 0, normalZ).setLineWidth(width);
    }
}
