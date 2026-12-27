package fr.lacaleche.glue.testmod.render.block.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.compat.RenderCompat;
import fr.lacaleche.glue.testmod.blocks.demo.TestShaderBlockEntity;
import fr.lacaleche.glue.testmod.render.TestShaderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Demonstrates rendering an item through a {@link GluePipeline} via {@link GluePipeline#wrap(SubmitNodeCollector)},
 * selecting the active pipeline from the block entity's cycling shader index.
 */
public class TestShaderBlockEntityRenderer
        implements BlockEntityRenderer<TestShaderBlockEntity, TestShaderBlockEntityRenderer.State> {

    private static final ItemStackTemplate DISPLAY_ITEM = new ItemStackTemplate(Items.DIAMOND_SWORD);

    private final ItemModelResolver itemModels;

    public TestShaderBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModels = context.itemModelResolver();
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
        this.itemModels.updateForTopItem(state.item, DISPLAY_ITEM.create(), ItemDisplayContext.FIXED,
                entity.getLevel(), null, 0);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.pipeline == null || RenderCompat.isRenderingShadowPass()) return;

        poseStack.pushPose();
        poseStack.translate(0.5, 2.1 + Math.sin(state.time * 2) * 0.15, 0.5);
        poseStack.rotateDegrees(Axis.YP, state.time * 45f);
        poseStack.rotateDegrees(Axis.XP, 15f);
        state.item.submit(poseStack, state.pipeline.wrap(collector), state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
    }

    public static final class State extends BlockEntityRenderState {

        private final ItemStackRenderState item = new ItemStackRenderState();
        private float time;
        private @Nullable GluePipeline pipeline;
    }
}
