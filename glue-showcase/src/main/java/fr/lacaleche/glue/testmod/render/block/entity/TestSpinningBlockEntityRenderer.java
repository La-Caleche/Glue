package fr.lacaleche.glue.testmod.render.block.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.lacaleche.glue.client.render.BillboardSprite;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.ShadedBufferSource;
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
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Demonstrates advanced {@link GlueTransformStack} use, through the stack's {@code then()} inline-render hook: a
 * central item, submitted to the game, plus four pseudo-randomly orbiting shards, quads drawn through a
 * {@link GluePipeline} as one of the {@link WorldEffects}.
 *
 * <p>The {@code then()} hook is shown here deliberately; its counterpart,
 * {@link TestOutlineBlockEntityRenderer}, draws with a plain submit call between
 * {@code pushPose()} and {@code popPose()} instead — two idioms, one demo each.</p>
 */
public class TestSpinningBlockEntityRenderer
        implements BlockEntityRenderer<TickingBlockEntity, TestSpinningBlockEntityRenderer.State> {

    private static final ItemStack NETHER_STAR = new ItemStack(Items.NETHER_STAR);
    private static final Identifier AMETHYST_TEXTURE =
            Identifier.withDefaultNamespace("textures/item/amethyst_shard.png");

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
    private final BillboardSprite shard = new BillboardSprite();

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
        this.itemModels.updateForTopItem(state.star, NETHER_STAR, ItemDisplayContext.FIXED, entity.getLevel(), null, 0);
    }

    @Override
    public void submit(State state, PoseStack matrices, SubmitNodeCollector collector, CameraRenderState camera) {
        if (RenderCompat.isRenderingShadowPass()) return;

        float time = state.time;
        float globalBob = (float) Math.sin(time * BOB_SPEED) * BOB_AMP;
        long seed = state.blockPos.asLong();
        GlueTransformStack stack = GlueTransformStack.of(matrices);

        stack.pushPose()
                .translate(0.5, STAR_HEIGHT + globalBob, 0.5)
                .rotateYDegrees(time * STAR_SPIN_SPEED)
                .scale(0.8f, 0.8f, 0.8f)
                .then(() -> state.star.submit(matrices, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0))
                .popPose();

        List<Matrix4f> shards = new ArrayList<>(SHARD_COUNT);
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
                    .then(() -> shards.add(new Matrix4f(matrices.last().pose())))
                    .popPose();
        }
        stack.popPose();

        WorldEffects.add(() -> this.drawShards(shards, state.lightCoords));
    }

    private void drawShards(List<Matrix4f> poses, int light) {
        GluePipeline pipeline = TestShaders.HOLOGRAM;
        RenderType renderType = pipeline.renderType(AMETHYST_TEXTURE);
        try (ShadedBufferSource source = pipeline.wrap()) {
            for (Matrix4f pose : poses) {
                shard.emit(source.getBuffer(renderType), pose, 0f, 0f, 0f, 0.5f, 0.5f, 255, 255, 255, 255, light);
            }
        }
    }

    public static final class State extends BlockEntityRenderState {

        private final ItemStackRenderState star = new ItemStackRenderState();
        private float time;
    }
}
