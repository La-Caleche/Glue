package fr.lacaleche.glue.testmod.render.block.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.lacaleche.glue.client.render.BillboardSprite;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.ShadedBufferSource;
import fr.lacaleche.glue.compat.RenderCompat;
import fr.lacaleche.glue.testmod.blocks.demo.TestShaderBlockEntity;
import fr.lacaleche.glue.testmod.render.TestShaderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Demonstrates drawing through a {@link GluePipeline} with a {@link ShadedBufferSource}: an item's texture on a
 * turning quad, through the pipeline that the block entity's cycling shader index picks. They all blend, so the quad
 * is one of the {@link WorldEffects}.
 */
public class TestShaderBlockEntityRenderer
        implements BlockEntityRenderer<TestShaderBlockEntity, TestShaderBlockEntityRenderer.State> {

    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/item/diamond_sword.png");

    private final BillboardSprite quad = new BillboardSprite();

    public TestShaderBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public void extractRenderState(TestShaderBlockEntity entity, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, cameraPos, breakProgress);
        state.time = (entity.getTicks() + partialTick) / 20f;
        state.pipeline = TestShaderPipelines.get(entity.getShaderIndex());
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        GluePipeline pipeline = state.pipeline;
        if (pipeline == null || RenderCompat.isRenderingShadowPass()) return;

        poseStack.pushPose();
        poseStack.translate(0.5, 2.1 + Math.sin(state.time * 2) * 0.15, 0.5);
        poseStack.rotateDegrees(Axis.YP, state.time * 45f);
        poseStack.rotateDegrees(Axis.XP, 15f);
        Matrix4f pose = new Matrix4f(poseStack.last().pose());
        poseStack.popPose();

        WorldEffects.add(() -> {
            try (ShadedBufferSource source = pipeline.wrap()) {
                quad.emit(source.getBuffer(pipeline.renderType(TEXTURE)), pose, 0f, 0f, 0f, 0.5f, 0.5f,
                        255, 255, 255, 255, state.lightCoords);
            }
        });
    }

    public static final class State extends BlockEntityRenderState {

        private float time;
        private @Nullable GluePipeline pipeline;
    }
}
