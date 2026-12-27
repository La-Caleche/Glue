package fr.lacaleche.glue.testmod.render.block.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.lacaleche.glue.client.render.BillboardSprite;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.ShadedBufferSource;
import fr.lacaleche.glue.client.shader.bloom.Bloom;
import fr.lacaleche.glue.compat.RenderCompat;
import fr.lacaleche.glue.testmod.TestmodClient;
import fr.lacaleche.glue.testmod.blocks.demo.TestAdditiveSpriteBlockEntity;
import fr.lacaleche.glue.testmod.render.AdditiveSpriteRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/**
 * Renderer for the additive sprite block entity: a cluster of overlapping, camera-facing glows that
 * bob and pulse above the block, drawn in one {@link ShadedBufferSource}, one of the {@link WorldEffects}.
 *
 * <p>The pipeline does not write depth, so the sprites add up whatever their order and their dark
 * texels never hide one another. The bob height comes from {@link TestAdditiveSpriteBlockEntity#spriteCenterY}.</p>
 *
 * <p>The cluster is drawn a second time, dimmer, inside {@link Bloom#capture}: that light spreads into a halo
 * around the sprites once the world is drawn. It takes a twin of the pipeline, made for the bloom's texture.</p>
 */
public class TestAdditiveSpriteBlockEntityRenderer
        implements BlockEntityRenderer<TestAdditiveSpriteBlockEntity, TestAdditiveSpriteBlockEntityRenderer.State> {

    private static final Identifier SPRITE_TEXTURE =
            TestmodClient.id("textures/imported/particle01.png");
    private static final float SPRITE_HALF_SIZE = 0.3f;
    /** How much of the sprites' light spreads into their halo. */
    private static final float GLOW_STRENGTH = 0.6f;
    /** Each sprite's offset from its cluster's centre, as {x, y, z}: overlapping, at different depths. */
    private static final float[][] CLUSTER_SPRITES = {
            {0f, 0f, -0.3f},
            {0.15f, 0.1f, 0f},
            {-0.12f, -0.08f, 0.3f},
    };

    private final BillboardSprite sprite = new BillboardSprite();

    public TestAdditiveSpriteBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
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
    public void extractRenderState(TestAdditiveSpriteBlockEntity entity, State state, float partialTick,
                                   Vec3 cameraPos, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(entity, state, partialTick, cameraPos, breakProgress);
        state.halfSize = SPRITE_HALF_SIZE * entity.pulse(partialTick);
        state.centerY = (float) entity.spriteCenterY(partialTick);
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (RenderCompat.isRenderingShadowPass()) return;

        Matrix4f pose = new Matrix4f(poseStack.last().pose());
        WorldEffects.add(() -> {
            sprite.facingCamera(Minecraft.getInstance().gameRenderer.mainCamera());
            drawCluster(AdditiveSpriteRenderer.getPipeline(), pose, state, 1.0f);
            if (Bloom.enabled()) {
                Bloom.capture(() -> drawCluster(AdditiveSpriteRenderer.glowPipeline(), pose, state, GLOW_STRENGTH));
            }
        });
    }

    private void drawCluster(GluePipeline pipeline, Matrix4f pose, State state, float colorMultiplier) {
        RenderType renderType = pipeline.renderType(SPRITE_TEXTURE);
        try (ShadedBufferSource shadedSource = pipeline.wrap()) {
            for (float[] offset : CLUSTER_SPRITES) {
                sprite.emit(shadedSource.getBuffer(renderType), pose,
                        0.5f + offset[0], state.centerY + offset[1], 0.5f + offset[2],
                        state.halfSize, state.halfSize,
                        (int) (255 * colorMultiplier), (int) (125 * colorMultiplier), (int) (185 * colorMultiplier), 255,
                        LightCoordsUtil.FULL_BRIGHT);
            }
        }
    }

    public static final class State extends BlockEntityRenderState {

        private float halfSize;
        private float centerY;
    }
}
