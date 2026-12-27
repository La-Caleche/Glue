package fr.lacaleche.glue.testmod.render.block.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.transform.GlueTransformStack;
import fr.lacaleche.glue.compat.RenderCompat;
import fr.lacaleche.glue.testmod.blocks.demo.TickingBlockEntity;
import fr.lacaleche.glue.testmod.registries.TestShaders;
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
 * Demonstrates advanced {@link GlueTransformStack} use, through the stack's {@code then()} inline-render hook: a
 * central item with its own look, plus four pseudo-randomly orbiting shards, each rendered through a
 * {@link GluePipeline} via {@link GluePipeline#wrap(SubmitNodeCollector)}.
 *
 * <p>The {@code then()} hook is shown here deliberately; its counterpart,
 * {@link TestOutlineBlockEntityRenderer}, draws with a plain submit call between
 * {@code pushPose()} and {@code popPose()} instead — two idioms, one demo each.</p>
 */
public class TestSpinningBlockEntityRenderer
        implements BlockEntityRenderer<TickingBlockEntity, TestSpinningBlockEntityRenderer.State> {

    private static final ItemStackTemplate NETHER_STAR = new ItemStackTemplate(Items.NETHER_STAR);
    private static final ItemStackTemplate AMETHYST = new ItemStackTemplate(Items.AMETHYST_SHARD);

    private static final float STAR_HEIGHT = 2.2f;
    private static final float AMETHYST_HEIGHT = 1.75f;
    private static final float ORBIT_RADIUS = 1f;
    private static final float GROUP_SPIN_SPEED = 40f;
    private static final float STAR_SPIN_SPEED = 60f;
    private static final float BOB_SPEED = 1.5f;
    private static final float BOB_AMP = 0.05f;

    private static final int SHARD_COUNT = 4;
    private static final float SHARD_SCALE = 0.5f;

    private final ItemModelResolver itemModels;

    public TestSpinningBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModels = context.itemModelResolver();
    }

    private static float pseudoRandom(long seed, int index) {
        long h = seed * 6364136223846793005L + index * 1442695040888963407L;
        h = (h ^ (h >>> 33)) * 0xff51afd7ed558ccdL;
        return (float) ((h >>> 40) & 0xFFFFF) / (float) 0xFFFFF;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TickingBlockEntity entity, State state, float partialTick, Vec3 cameraPos,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, cameraPos, breakProgress);
        state.time = (entity.getTicks() + partialTick) / 20f;
        this.itemModels.updateForTopItem(state.star, NETHER_STAR.create(), ItemDisplayContext.FIXED,
                entity.getLevel(), null, 0);
        this.itemModels.updateForTopItem(state.shard, AMETHYST.create(), ItemDisplayContext.FIXED,
                entity.getLevel(), null, 0);
    }

    @Override
    public void submit(State state, PoseStack matrices, SubmitNodeCollector collector, CameraRenderState camera) {
        if (RenderCompat.isRenderingShadowPass()) return;

        float time = state.time;
        float globalBob = (float) Math.sin(time * BOB_SPEED) * BOB_AMP;
        long seed = state.blockPos.asLong();
        GlueTransformStack stack = GlueTransformStack.of(matrices);
        SubmitNodeCollector hologram = TestShaders.HOLOGRAM.wrap(collector);

        stack.pushPose()
                .translate(0.5, STAR_HEIGHT + globalBob, 0.5)
                .rotateYDegrees(time * STAR_SPIN_SPEED)
                .scale(0.8f, 0.8f, 0.8f)
                .then(() -> state.star.submit(matrices, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0))
                .popPose();

        stack.pushPose()
                .translate(0.5, AMETHYST_HEIGHT + (globalBob * 0.5f), 0.5)
                .rotateYDegrees(time * GROUP_SPIN_SPEED);
        for (int i = 0; i < SHARD_COUNT; i++) {
            float angle = i * (360f / SHARD_COUNT);
            float rng = pseudoRandom(seed, i);

            float selfSpeed = 20f + rng * 40f;
            float tiltX = 10f + rng * 30f;
            float tiltZ = (rng - 0.5f) * 20f;
            float bobOffset = rng * 6.28f;
            float shardBob = (float) Math.sin(time * (1.0f + rng) + bobOffset) * 0.04f;

            stack.pushPose()
                    .rotateYDegrees(angle)
                    .translate(ORBIT_RADIUS, shardBob, 0)
                    .rotateXDegrees(tiltX)
                    .rotateZDegrees(tiltZ)
                    .rotateYDegrees(time * selfSpeed)
                    .scale(SHARD_SCALE, SHARD_SCALE, SHARD_SCALE)
                    .then(() -> state.shard.submit(matrices, hologram, state.lightCoords, OverlayTexture.NO_OVERLAY, 0))
                    .popPose();
        }
        stack.popPose();
    }

    public static final class State extends BlockEntityRenderState {

        private final ItemStackRenderState star = new ItemStackRenderState();
        private final ItemStackRenderState shard = new ItemStackRenderState();
        private float time;
    }
}
