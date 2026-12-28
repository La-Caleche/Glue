package fr.lacaleche.glue.testmod.gametest.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import fr.lacaleche.glue.testmod.gametest.ShaderPack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * What is submitted through a pipeline from the first-person hand, whose collector is not the level's: the pipeline
 * draws it, unless a shader pack does. The geometry is red, the pipeline makes it green. The HUD stays on, as hiding it
 * hides the hand.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class HandDrawsClientTest extends RenderClientTests.Arena {

    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/block/white_concrete.png");
    private static final int RED = 0xFFFF0000;
    private static final Pixels.Hue OWN_LOOK = Pixels.Hue.RED;
    private static final Pixels.Hue SHADED = Pixels.Hue.GREEN;

    @Override
    protected void renderTest() {
        this.world.getServer().runCommand("item replace entity @a hotbar." + HELD_SLOT
                + " with minecraft:stick[minecraft:item_model=\"" + HandItem.ID + "\"]");
        this.waitUntil("item in hand", client -> !client.player.getMainHandItem().isEmpty());
        this.time(NOON);
        this.pose(0, 0, 4, 180, -60);
        GluePipeline pipeline = this.context.computeOnClient(client -> PlainShader.greenBlock("in_hand"));
        try {
            // Under a pack Iris asks a block for a normal, which the text type does not have.
            Pixels.Hue expected = ShaderPack.wanted() ? OWN_LOOK : SHADED;
            require(this.countPixels("nothing", (pose, collector) -> { }, expected) == 0,
                    "Nothing may be " + expected + " yet");
            int drawn = this.countPixels("text",
                    (pose, collector) -> submit(pose, pipeline.wrap(collector), RenderTypes.text(TEXTURE)), expected);
            require(drawn > 1000, "Only " + drawn + " pixels of the hand are " + expected);
            this.requireBinderRefused(pipeline);
        } finally {
            this.show((pose, collector) -> { });
            this.context.runOnClient(client -> pipeline.release());
        }
    }

    private void requireBinderRefused(GluePipeline pipeline) {
        RenderType bound = this.context.computeOnClient(client ->
                pipeline.createRenderType(TEXTURE, "bound", pass -> { }));
        CompletableFuture<String> refusal = new CompletableFuture<>();
        this.show((pose, collector) -> {
            try {
                submit(pose, pipeline.wrap(collector), bound);
                refusal.complete("");
            } catch (IllegalArgumentException refused) {
                refusal.complete(refused.getMessage());
            }
        });
        this.waitUntil("the hand is drawn", client -> refusal.isDone());
        require(refusal.join().contains("binder"), "A render type created with a binder must be refused in the hand");
    }

    /** How many pixels have this hue in the right quarter of the image, under the game's notices: the hand is there. */
    private int countPixels(String name, BiConsumer<PoseStack, SubmitNodeCollector> look, Pixels.Hue hue) {
        this.show(look);
        Pixels shot = this.lastFrame("hand-draws-" + name);
        int count = 0;
        for (int x = shot.width() * 3 / 4; x < shot.width(); x++) {
            for (int y = shot.height() / 4; y < shot.height(); y++) {
                if (Pixels.hue(shot.at(x, y)) == hue) count++;
            }
        }
        return count;
    }

    private void show(BiConsumer<PoseStack, SubmitNodeCollector> look) {
        this.context.runOnClient(client -> HandItem.look = look);
    }

    /** A red square across the unit cube, seen from both sides. */
    private static void submit(PoseStack poseStack, SubmitNodeCollector collector, RenderType type) {
        collector.submitCustomGeometry(poseStack, type, (pose, out) -> {
            corner(out, pose, 0, 0);
            corner(out, pose, 1, 0);
            corner(out, pose, 1, 1);
            corner(out, pose, 0, 1);
            corner(out, pose, 0, 1);
            corner(out, pose, 1, 1);
            corner(out, pose, 1, 0);
            corner(out, pose, 0, 0);
        });
    }

    private static void corner(VertexConsumer out, PoseStack.Pose pose, float x, float y) {
        out.addVertex(pose, x, y, 0.5f).setColor(RED).setUv(x, y).setLight(LightCoordsUtil.FULL_BRIGHT);
    }
}
