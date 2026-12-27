package fr.lacaleche.glue.testmod.gametest.render;

import fr.lacaleche.glue.client.events.DrawSelectionEvents;
import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import fr.lacaleche.glue.client.render.outline.GlueOutlineRenderer;
import fr.lacaleche.glue.client.shader.TimedPostEffect;
import fr.lacaleche.glue.testmod.Testmod;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import fr.lacaleche.glue.testmod.registries.TestShaders;
import fr.lacaleche.glue.testmod.render.TestPostShaderHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/**
 * The outline a mod draws on the targeted block, and the effects over the whole image: each must change a wall of red
 * and white squares, then leave it as it was.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class WorldEffectsClientTest extends RenderClientTests.Arena {

    private static final Identifier OUTLINE = Testmod.id("example");
    /** Out of the 14,400 pixels {@link #changed} looks at: more than the light's changes, less than any effect's. */
    private static final int A_FEW = 150;
    /** What the light alone moves a pixel by, out of 255. */
    private static final int NOISE = 12;
    /** Pixels right of the middle, on the targeted block. */
    private static final int BESIDE_THE_CROSSHAIR = 20;
    /** More pixels than an edge of the outline is thick, fewer than half a filled face. */
    private static final int THICKER_THAN_A_LINE = 10;
    /** From the white square in the middle of the view to the red one on its right, in pixels. */
    private static final int NEXT_SQUARE = 150;
    /** Black all over on an 8-bit image, by the values the showcase gives it. */
    private static final String ALL_BLACK = "impact";

    private static boolean outlined;

    static {
        DrawSelectionEvents.BLOCK.register((client, level, camera, hit, matrices, collector) -> {
            if (!outlined || !(hit instanceof BlockHitResult block)) return false;
            if (hit.getType() != HitResult.Type.BLOCK) return false;

            BlockPos pos = block.getBlockPos();
            GlueOutlineRenderer renderer = Objects.requireNonNull(GlueClientRegistries.OUTLINE_RENDERERS.get(OUTLINE));
            matrices.pushPose();
            Vec3 corner = Vec3.atLowerCornerOf(pos).subtract(camera);
            matrices.translate(corner.x, corner.y, corner.z);
            VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
            renderer.render(client, level, shape, matrices, collector, pos, camera);
            matrices.popPose();
            return true;
        });
    }

    @Override
    protected void renderTest() {
        try {
            this.outline();
            this.effects();
        } finally {
            this.context.runOnClient(client -> outlined = false);
        }
    }

    private void outline() {
        this.world.getServer().runOnServer(server -> server.overworld()
                .setBlockAndUpdate(new BlockPos(0, 1, 0), Blocks.CONCRETE.pick(DyeColor.WHITE).defaultBlockState()));
        this.pose(0.5, 0, 4, 180, 0);
        this.waitUntil("the block is targeted", client -> client.hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(new BlockPos(0, 1, 0)));
        Pixels vanilla = this.shot("outline-vanilla");
        int middle = vanilla.height() / 2;
        // Down to the hotbar, whose hearts are red.
        int bottom = vanilla.height() * 3 / 4;
        require(redBesideTheCrosshair(vanilla, 0, bottom) == 0, "Nothing may be red before the outline");
        this.context.runOnClient(client -> outlined = true);
        Pixels outline = this.shot("outline-example");
        requireLine("top", redBesideTheCrosshair(outline, 0, middle));
        requireLine("bottom", redBesideTheCrosshair(outline, middle, bottom));
    }

    private static void requireLine(String edge, int red) {
        require(red > 0 && red < THICKER_THAN_A_LINE, "The outline's " + edge + " edge must be a red line, not "
                + red + " pixels of a column");
    }

    private void effects() {
        this.world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            for (int x = -8; x <= 8; x++) {
                for (int y = 0; y < 9; y++) {
                    DyeColor color = (x + y) % 2 == 0 ? DyeColor.RED : DyeColor.WHITE;
                    level.setBlockAndUpdate(new BlockPos(x, y, 0), Blocks.CONCRETE.pick(color).defaultBlockState());
                }
            }
        });
        this.time(NOON);
        this.pose(0.5, 2, 4, 180, 0);
        this.toggleHud();
        try {
            this.world.getConnection().waitForChunksRender();
            TestPostShaderHandler effects = TestPostShaderHandler.INSTANCE;
            this.checkToggled("grayscale", () -> effects.toggleByHandle(TestShaders.GRAYSCALE));
            this.checkToggled("blur", () -> effects.toggleByHandle(TestShaders.BLUR));
            this.checkTimed("chromatic", TestPostShaderHandler.CHROMATIC);
            this.checkTimed("shattered", TestPostShaderHandler.SHATTERED);
            this.checkTimed("impact", TestPostShaderHandler.IMPACT);
            for (String name : new String[] {"chromatic", "departure_vortex", "denial_pulse"}) {
                Identifier id = Testmod.id(name);
                this.checkPlayed("registry-" + name,
                        () -> effects.triggerFromRegistry(id), () -> effects.isRegistryActive(id));
            }
        } finally {
            this.toggleHud();
        }
    }

    private void checkTimed(String name, TimedPostEffect effect) {
        this.checkPlayed(name, effect::trigger, effect::isActive);
    }

    private void checkToggled(String name, Runnable toggle) {
        Pixels before = this.shot("effect-" + name + "-before");
        this.context.runOnClient(client -> toggle.run());
        this.requireEffect(name, before);
        this.context.runOnClient(client -> toggle.run());
        this.requireBack(name, before);
    }

    private void checkPlayed(String name, Runnable trigger, BooleanSupplier playing) {
        Pixels before = this.shot("effect-" + name + "-before");
        this.context.runOnClient(client -> trigger.run());
        this.requireEffect(name, before);
        this.waitUntil(name + " ends", client -> !playing.getAsBoolean());
        this.requireBack(name, before);
    }

    /** An effect changes the image it is given: one that lost it would draw a plain colour, without the squares. */
    private void requireEffect(String name, Pixels before) {
        Pixels during = this.shot("effect-" + name);
        require(changed(before, during) > A_FEW, name + " must change the image");
        if (name.equals(ALL_BLACK)) return;

        int x = during.width() / 2;
        int y = during.height() / 2;
        require(Pixels.distance(during.at(x, y), during.at(x + NEXT_SQUARE, y)) > 40, name + " must keep the squares");
    }

    private void requireBack(String name, Pixels before) {
        int left = changed(before, this.shot("effect-" + name + "-after"));
        require(left <= A_FEW, name + " must leave the image as it was, " + left + " samples differ");
    }

    private Pixels shot(String name) {
        return this.lastFrame("world-effects-" + name);
    }

    /** How many pixels changed, looking at one in eight both ways. */
    private static int changed(Pixels before, Pixels after) {
        int changed = 0;
        for (int x = 0; x < before.width(); x += 8) {
            for (int y = 0; y < before.height(); y += 8) {
                if (Pixels.distance(before.at(x, y), after.at(x, y)) > NOISE) changed++;
            }
        }
        return changed;
    }

    /** The red pixels of one column, between two rows. */
    private static int redBesideTheCrosshair(Pixels shot, int top, int bottom) {
        int x = shot.width() / 2 + BESIDE_THE_CROSSHAIR;
        int red = 0;
        for (int y = top; y < bottom; y++) {
            if (Pixels.hue(shot.at(x, y)) == Pixels.Hue.RED) red++;
        }
        return red;
    }
}
