package fr.lacaleche.glue.testmod.gametest.scene;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import fr.lacaleche.glue.client.render.BillboardSprite;
import fr.lacaleche.glue.client.render.scene.AbstractSceneRenderer;
import fr.lacaleche.glue.client.shader.ShadedBufferSource;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import fr.lacaleche.glue.testmod.gametest.Pixels.Hue;
import fr.lacaleche.glue.testmod.gametest.WorldClientTest;
import fr.lacaleche.glue.testmod.registries.TestShaders;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import org.joml.Matrix4f;

import java.util.concurrent.CompletableFuture;

/**
 * A scene drawn by {@link AbstractSceneRenderer#renderRedirected} into a target of the test's own: a block, drawn by
 * the game's feature renderer, then a sprite, through a pipeline's wrap, land there. The rest of that target does not
 * change, nor does the game's.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class RedirectedSceneClientTest extends WorldClientTest {

    private static final int WIDTH = 320;
    private static final int HEIGHT = 240;
    private static final int CLEAR_COLOR = 0x331A66;

    private final BlockAndSprite scene = new BlockAndSprite();
    private RenderTarget target;

    @Override
    protected void test() {
        try {
            this.context.runOnClient(client -> {
                this.target = FramebufferHelper.resizeOrCreate(null, WIDTH, HEIGHT);
                FramebufferHelper.clear(this.target, ARGB.redFloat(CLEAR_COLOR), ARGB.greenFloat(CLEAR_COLOR),
                        ARGB.blueFloat(CLEAR_COLOR), 1);
            });
            this.game.waitForWorldFrames(5);
            Captures captures = this.context.computeOnClient(client -> {
                RenderPassDescriptor pass = RenderPassDescriptor.builder(() -> "Redirected scene")
                        .withColorAttachment(this.target.getColorTextureView())
                        .withDepthAttachment(this.target.getDepthTextureView())
                        .build();
                RenderTarget main = client.gameRenderer.mainRenderTarget();
                CompletableFuture<Pixels> before = capture(client, main, "redirected-scene-main-before");
                this.scene.renderRedirected(pass, WIDTH, HEIGHT, client);
                return new Captures(before, capture(client, main, "redirected-scene-main-after"),
                        capture(client, this.target, "redirected-scene"));
            });
            this.checkTarget(this.awaitSaved(captures.target));
            this.checkUnchanged(this.awaitSaved(captures.mainBefore), this.awaitSaved(captures.mainAfter));
        } finally {
            this.context.runOnClient(client -> {
                this.scene.cleanup();
                if (this.target != null) this.target.destroyBuffers();
            });
        }
    }

    /** The block is alone in the left half, the sprite in the right one, and the rest is as it was cleared. */
    private void checkTarget(Pixels pixels) {
        int blockPixels = 0;
        int spritePixels = 0;
        for (int y = 0; y < HEIGHT; y++) {
            for (int x = 0; x < WIDTH; x++) {
                int color = pixels.at(x, y);
                if (Pixels.distance(color, CLEAR_COLOR) <= 1) continue;

                Hue expected = x < WIDTH / 2 ? Hue.RED : Hue.GREEN;
                require(Pixels.hue(color) == expected,
                        "%s at %d, %d, neither %s nor the clear colour".formatted(Pixels.hex(color), x, y, expected));
                if (expected == Hue.RED) blockPixels++;
                else spritePixels++;
            }
        }
        // Its front face is one block wide and nearer than the sprite, so larger; the side it shows adds to it.
        double face = Math.pow(this.scene.pixelsPerBlock(BlockAndSprite.DISTANCE - BlockAndSprite.BLOCK_CENTER), 2);
        require(blockPixels > face * 0.95 && blockPixels < face * 1.6,
                "The block covers " + blockPixels + " pixels, its face " + face);
        double quad = Math.pow(this.scene.pixelsPerBlock(BlockAndSprite.DISTANCE), 2);
        require(Math.abs(spritePixels - quad) < quad * 0.05,
                "The sprite covers " + spritePixels + " pixels instead of " + quad);
    }

    private void checkUnchanged(Pixels before, Pixels after) {
        require(before.width() == after.width() && before.height() == after.height(), "The main target was resized");
        for (int y = 0; y < before.height(); y++) {
            for (int x = 0; x < before.width(); x++) {
                require(before.at(x, y) == after.at(x, y), "The main target changed from %s to %s at %d, %d"
                        .formatted(Pixels.hex(before.at(x, y)), Pixels.hex(after.at(x, y)), x, y));
            }
        }
    }

    private record Captures(CompletableFuture<Pixels> mainBefore, CompletableFuture<Pixels> mainAfter,
                            CompletableFuture<Pixels> target) {
    }

    /** A red block up on the left, then a green hologram down on the right, seen face on. */
    private static final class BlockAndSprite extends AbstractSceneRenderer {

        private static final float DISTANCE = 4;
        private static final float ASIDE = 1.5f;
        private static final float UP = 0.8f;
        /** A scene is seen centred on the middle of the block at its origin, not on that block's corner. */
        private static final float BLOCK_CENTER = 0.5f;
        private static final Identifier SPRITE = Identifier.withDefaultNamespace("textures/block/lime_concrete.png");

        @Override
        protected Matrix4f buildViewMatrix() {
            return new Matrix4f().translation(0, 0, -DISTANCE);
        }

        @Override
        protected float getScale() {
            return 1;
        }

        /** How many pixels of the target one block spans, this far from the camera. */
        private double pixelsPerBlock(double distance) {
            return HEIGHT / 2.0 / Math.tan(Math.toRadians(this.fov) / 2) / distance;
        }

        @Override
        protected void renderScene(Minecraft client, PoseStack matrices) {
            BlockModelRenderState block = new BlockModelRenderState();
            new BlockModelResolver(client.getModelManager()).update(block,
                    Blocks.CONCRETE.pick(DyeColor.RED).defaultBlockState(), BlockDisplayContext.create());
            matrices.pushPose();
            matrices.translate(-ASIDE, UP, 0);
            this.drawSubmits(collector ->
                    block.submit(matrices, collector, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0));
            matrices.popPose();

            try (ShadedBufferSource source = TestShaders.HOLOGRAM.wrap()) {
                new BillboardSprite().emit(source.getBuffer(TestShaders.HOLOGRAM.renderType(SPRITE)),
                        matrices.last().pose(), ASIDE + BLOCK_CENTER, -UP + BLOCK_CENTER, BLOCK_CENTER, 0.5f, 0.5f,
                        255, 255, 255, 255, LightCoordsUtil.FULL_BRIGHT);
            }
        }
    }
}
