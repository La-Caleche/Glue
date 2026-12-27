package fr.lacaleche.glue.testmod.render.block.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.lacaleche.glue.client.transform.GlueTransformStack;
import fr.lacaleche.glue.testmod.blocks.demo.TickingBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Demonstrates the {@link GlueTransformStack} fluent API: bobs and spins a
 * displayed item with {@code rotateCentered()} + {@code translate()}.
 *
 * <p>The plain submit call between {@code pushPose()} and {@code popPose()} is shown here
 * deliberately; its counterpart, {@link TestSpinningBlockEntityRenderer}, draws through the
 * stack's {@code then()} inline-render hook instead — two idioms, one demo each.</p>
 */
public class TestOutlineBlockEntityRenderer
        implements BlockEntityRenderer<TickingBlockEntity, TestOutlineBlockEntityRenderer.State> {

    private static final ItemStackTemplate DISPLAY_ITEM = new ItemStackTemplate(Items.SEA_LANTERN);

    private final ItemModelResolver itemModels;

    public TestOutlineBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModels = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TickingBlockEntity entity, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, cameraPos, breakProgress);
        float delta = (float) entity.getTicks() / 5;
        state.rotation = delta + partialTick / 20.0F;
        state.height = (float) Math.sin(delta / 10) / 10;
        this.itemModels.updateForTopItem(state.item, DISPLAY_ITEM.create(), ItemDisplayContext.GROUND,
                entity.getLevel(), null, (int) entity.getBlockPos().asLong());
    }

    @Override
    public void submit(State state, PoseStack matrices, SubmitNodeCollector collector, CameraRenderState camera) {
        GlueTransformStack stack = GlueTransformStack.of(matrices);
        stack.pushPose()
                .rotateCentered((float) Math.toRadians(-state.rotation), Direction.UP)
                .translate(.5, 1.3 + state.height, .5);

        state.item.submit(matrices, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);

        stack.popPose();
    }

    public static final class State extends BlockEntityRenderState {

        private final ItemStackRenderState item = new ItemStackRenderState();
        private float rotation;
        private float height;
    }
}
