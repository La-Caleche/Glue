package fr.lacaleche.glue.testmod.gametest.render;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.shader.effect.PostEffects;
import fr.lacaleche.glue.client.shader.effect.TimedPostEffect;
import fr.lacaleche.glue.client.viewport.GameViewport;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import fr.lacaleche.glue.testmod.render.ShowcasePostEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector4f;

import java.awt.Rectangle;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;

/**
 * Glue's full-screen effects through the game's own list, in front of a black wall: what they cover, who else may ask
 * for the same one, whose values it is drawn with, and what becomes of one that fails.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class PostEffectsClientTest extends RenderClientTests.Arena {

    /** Adds to every pixel the colour of its uniform block, {@link #JSON_GAIN} by its JSON. */
    private static final Identifier TINT = id("tint");
    private static final String TINT_BLOCK = "TintConfig";
    /** Shows the brightest each pixel has been since the effect came on, kept in a persistent target. */
    private static final Identifier TRAIL = id("trail");
    /** Reads the target of the entities' outlines, which the game gives to no post effect. */
    private static final Identifier OUT_OF_REACH = id("out_of_reach");
    private static final Identifier MISSING = id("missing");

    private static final String MISSING_LOG = "Requested post effect does not exist: " + MISSING;
    private static final String OUT_OF_REACH_LOG = "Requested post chain " + OUT_OF_REACH + " can not be used";
    private static final String THROWING_LOG = "Failed to apply post effect " + TINT;
    private static final String NO_BLOCK_LOG = "No pass of " + ShowcasePostEffects.GRAYSCALE + " has a uniform block Typo";
    private static final String UNFILLED_LOG = "Uniform block ImpactConfig is 16 bytes long, 4 were written";

    /** Longer than the scenario: these are stopped, never left to end. */
    private static final int LONG = 72_000;
    private static final float ADDED = 0.25f;
    private static final TimedPostEffect RED_TINT = tint(values -> values.putVec4(ADDED, 0, 0, 0));
    private static final TimedPostEffect BLUE_TINT = tint(values -> values.putVec4(0, 0, ADDED, 0));

    /** What a pixel gains from a tint drawn once, {@link #ADDED} in one channel: a second time would double it. */
    private static final int NO_GAIN = 0;
    private static final int RED_GAIN = 0x400000;
    private static final int JSON_GAIN = 0x004000;
    private static final int BLUE_GAIN = 0x000040;
    private static final int TOLERANCE = 12;

    /** On the wall, clear of the crosshair, in the 1280x720 image. */
    private static final Rectangle WALL = new Rectangle(700, 250, 40, 40);

    private static final Rectangle PAINTED = new Rectangle(60, 60, 200, 100);
    private static final Rectangle OUTLINED = new Rectangle(500, 120, 280, 240);
    private static final Rectangle HAND = new Rectangle(1190, 330, 80, 90);
    private static final Rectangle FIRE = new Rectangle(100, 640, 300, 70);
    private static final Rectangle HEARTS = new Rectangle(458, 640, 164, 20);

    private static final GameViewport.Bounds VIEWPORT = new GameViewport.Bounds(200, 120, 800, 450);

    private static boolean painting;
    private static boolean broken;

    static {
        RenderEvents.POST_WORLD_RENDER.register(() -> {
            if (painting) paint();
        });
    }

    @Override
    protected void renderTest() {
        this.setWall(-12, 12, 0, 12, DyeColor.BLACK);
        this.time(NOON);
        this.pose(0, 0, 4, 180, 0);
        this.world.getConnection().waitForChunksRender();
        try {
            this.covered();
            this.toggleHud();
            this.askedForTwice();
            this.lastPlayedWins();
            this.viewport();
            this.persistentTarget();
            this.leftOut();
            this.toggleHud();
        } finally {
            this.context.runOnClient(client -> {
                for (Identifier postEffect : new Identifier[] {TINT, TRAIL, OUT_OF_REACH, MISSING,
                        ShowcasePostEffects.GRAYSCALE}) {
                    PostEffects.remove(postEffect);
                }
                PostEffects.stop(RED_TINT);
                PostEffects.stop(BLUE_TINT);
                painting = false;
                HandItem.look = (pose, collector) -> { };
            });
        }
    }

    /** An effect takes the colour out of all the game draws before the interface, and out of nothing else. */
    private void covered() {
        this.world.getServer().runCommand(HandItem.giveCommand(HELD_SLOT));
        this.world.getServer().runCommand("summon minecraft:block_display -0.5 2 -1"
                + " {block_state:\"minecraft:black_concrete\",Glowing:1b,glow_color_override:16711680}");
        this.world.getServer().runCommand("gamerule fire_damage false");
        this.onPlayer(player -> player.setRemainingFireTicks(LONG));
        this.waitUntil("item in hand", client -> !client.player.getMainHandItem().isEmpty());
        this.waitUntil("player on fire", client -> client.player.isOnFire());
        this.context.runOnClient(client -> {
            painting = true;
            HandItem.look = (pose, collector) -> HandItem.redSquare(pose, collector,
                    RenderTypes.text(Identifier.withDefaultNamespace("textures/block/white_concrete.png")));
        });
        // The hand comes up with the item it was just given.
        this.context.waitTicks(20);
        Pixels colourful = this.shot("covered-before");
        this.context.runOnClient(client -> PostEffects.add(ShowcasePostEffects.GRAYSCALE));
        Pixels grey = this.shot("covered");

        requireCovered("the hand", HAND, 0.5, colourful, grey);
        requireCovered("the fire over the screen", FIRE, 0.1, colourful, grey);
        requireCovered("the outline of a glowing entity", OUTLINED, 0.005, colourful, grey);
        requireCovered("what POST_WORLD_RENDER draws", PAINTED, 0.95, colourful, grey);
        require(coloured(grey, HEARTS) > 0.2, "The interface must keep its colours");

        this.context.runOnClient(client -> {
            PostEffects.remove(ShowcasePostEffects.GRAYSCALE);
            painting = false;
        });
        this.world.getServer().runCommand("kill @e[type=minecraft:block_display]");
        this.onPlayer(player -> player.setRemainingFireTicks(0));
        this.waitUntil("fire out", client -> !client.player.isOnFire());
    }

    private static void requireCovered(String what, Rectangle area, double enough, Pixels without, Pixels with) {
        double before = coloured(without, area);
        double after = coloured(with, area);
        require(before > enough, what + " must be on the image, only " + before + " of its place is coloured");
        require(after == 0, what + " must lose its colour, " + after + " of its place keeps one");
    }

    /** What share of an area has a hue. */
    private static double coloured(Pixels shot, Rectangle area) {
        int coloured = 0;
        for (int x = area.x; x < area.x + area.width; x++) {
            for (int y = area.y; y < area.y + area.height; y++) {
                if (Pixels.hue(shot.at(x, y)) != Pixels.Hue.NONE) coloured++;
            }
        }
        return (double) coloured / (area.width * area.height);
    }

    /** Glue and the server may both want an effect: it is drawn once, for as long as one of them does. */
    private void askedForTwice() {
        Pixels without = this.shot("asked-nobody");
        this.context.runOnClient(client -> PostEffects.add(TINT));
        this.requireWallGained("asked-glue", without, JSON_GAIN);
        this.onPlayer(player -> player.addPostEffect(TINT));
        this.waitForServersTint(true);
        this.requireWallGained("asked-both", without, JSON_GAIN);
        this.context.runOnClient(client -> PostEffects.remove(TINT));
        this.requireWallGained("asked-server", without, JSON_GAIN);

        this.context.runOnClient(client -> PostEffects.play(RED_TINT));
        this.requireWallGained("asked-server-played", without, RED_GAIN);
        this.context.runOnClient(client -> PostEffects.stop(RED_TINT));
        this.requireWallGained("asked-server-stopped", without, JSON_GAIN);

        this.context.runOnClient(client -> PostEffects.add(TINT));
        this.onPlayer(player -> player.removePostEffect(TINT));
        this.waitForServersTint(false);
        this.requireWallGained("asked-glue-again", without, JSON_GAIN);
        this.context.runOnClient(client -> PostEffects.remove(TINT));
        this.requireWallGained("asked-nobody-again", without, NO_GAIN);
    }

    private void waitForServersTint(boolean on) {
        this.waitUntil("the server's effect synchronized", client ->
                client.player.getActivePostEffects().contains(TINT) == on);
    }

    /** Two timed effects on one post effect: drawn once, with the values of the last one played. */
    private void lastPlayedWins() {
        Pixels without = this.shot("played-none");
        this.context.runOnClient(client -> PostEffects.play(RED_TINT));
        this.requireWallGained("played-red", without, RED_GAIN);
        this.context.runOnClient(client -> PostEffects.play(BLUE_TINT));
        this.requireWallGained("played-red-then-blue", without, BLUE_GAIN);
        this.context.runOnClient(client -> PostEffects.stop(BLUE_TINT));
        this.requireWallGained("played-blue-stopped", without, RED_GAIN);
        this.context.runOnClient(client -> PostEffects.stop(RED_TINT));
        this.requireWallGained("played-both-stopped", without, NO_GAIN);
    }

    /** The effect fills the viewport to its corners, and leaves the rest of the window alone. */
    private void viewport() {
        this.context.runOnClient(client -> GameViewport.set(VIEWPORT));
        Pixels without = this.shot("viewport-before");
        this.context.runOnClient(client -> PostEffects.add(TINT));
        Pixels with = this.shot("viewport");
        this.context.runOnClient(client -> {
            PostEffects.remove(TINT);
            GameViewport.clear();
        });

        int right = VIEWPORT.x() + VIEWPORT.width();
        int bottom = VIEWPORT.y() + VIEWPORT.height();
        for (int x : new int[] {VIEWPORT.x(), right - 1}) {
            for (int y : new int[] {VIEWPORT.y(), bottom - 1}) {
                int before = without.at(x, y);
                int gained = Pixels.green(with.at(x, y)) - Pixels.green(before);
                require(gained > TOLERANCE || Pixels.green(before) > 0xFF - TOLERANCE,
                        "The effect must reach the viewport's corner " + x + ", " + y);
            }
        }
        for (int x = 0; x < with.width(); x++) {
            for (int y = 0; y < with.height(); y++) {
                boolean inside = x >= VIEWPORT.x() && x < right && y >= VIEWPORT.y() && y < bottom;
                require(inside || without.at(x, y) == with.at(x, y),
                        "The effect must not leave the viewport: " + x + ", " + y);
            }
        }
    }

    /** What an effect remembers goes with it: played again, it does not start on its last image. */
    private void persistentTarget() {
        TimedPostEffect trail = TimedPostEffect.builder(TRAIL).duration(LONG).build();
        this.setWall(-2, 2, 0, 4, DyeColor.WHITE);
        Pixels white = this.shot("trail-white");
        this.context.runOnClient(client -> PostEffects.play(trail));
        this.shot("trail-played-on-white");
        this.setWall(-2, 2, 0, 4, DyeColor.BLACK);
        Pixels remembered = this.shot("trail-remembered");
        require(Pixels.distance(wall(white), wall(remembered)) <= TOLERANCE, "The effect must remember the white: "
                + Pixels.hex(wall(remembered)));

        this.context.runOnClient(client -> PostEffects.stop(trail));
        Pixels black = this.shot("trail-stopped");
        require(Pixels.distance(wall(white), wall(black)) > 60, "The wall must be black again");
        this.context.runOnClient(client -> PostEffects.play(trail));
        this.requireWallGained("trail-played-again", black, NO_GAIN);
        this.context.runOnClient(client -> PostEffects.stop(trail));
    }

    /** What the game cannot draw is logged once and left out, and the frame goes on. A reload tries it again. */
    private void leftOut() {
        TimedPostEffect throwingTint = tint(values -> {
            if (broken) throw new IllegalStateException("Broken on purpose");
            values.putVec4(ADDED, 0, 0, 0);
        });
        TimedPostEffect unfilledImpact = TimedPostEffect.builder(ShowcasePostEffects.IMPACT.postEffect()).duration(LONG)
                .uniforms("ImpactConfig").build();
        TimedPostEffect withoutBlock = TimedPostEffect.builder(ShowcasePostEffects.GRAYSCALE).duration(LONG)
                .uniforms("Typo").build();

        Pixels without = this.shot("left-out-before");
        this.context.runOnClient(client -> {
            broken = true;
            PostEffects.add(MISSING);
            PostEffects.add(OUT_OF_REACH);
            PostEffects.play(throwingTint);
            PostEffects.play(unfilledImpact);
            PostEffects.play(withoutBlock);
        });
        this.requireWallGained("left-out", without, NO_GAIN);
        this.context.runOnClient(client -> broken = false);
        this.requireWallGained("left-out-until-reload", without, NO_GAIN);
        for (String message : new String[] {MISSING_LOG, OUT_OF_REACH_LOG, THROWING_LOG, UNFILLED_LOG,
                NO_BLOCK_LOG}) {
            this.requireLogged(message, 1);
        }
        this.backAfterReload(throwingTint, without);
    }

    private void backAfterReload(TimedPostEffect throwingTint, Pixels without) {
        this.reloadResources();
        require(!this.context.computeOnClient(client -> PostEffects.isPlaying(throwingTint)),
                "A reload must end a timed effect");
        this.context.runOnClient(client -> PostEffects.play(throwingTint));
        this.requireWallGained("left-out-back", without, RED_GAIN);
        this.requireLogged(MISSING_LOG, 2);
        this.requireLogged(THROWING_LOG, 1);
        this.context.runOnClient(client -> PostEffects.stop(throwingTint));
    }

    private void requireLogged(String message, int times) {
        Path log = this.context.computeOnClient(client -> client.gameDirectory.toPath().resolve("logs/latest.log"));
        try {
            long logged = Files.readAllLines(log).stream().filter(line -> line.contains(message)).count();
            require(logged == times, "Logged " + logged + " times instead of " + times + ": " + message);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    /** Fails unless the wall is as it was in {@code without}, plus this colour. */
    private void requireWallGained(String name, Pixels without, int added) {
        int before = wall(without);
        int now = wall(this.shot(name));
        int red = Pixels.red(now) - Pixels.red(before);
        int green = Pixels.green(now) - Pixels.green(before);
        int blue = Pixels.blue(now) - Pixels.blue(before);
        require(Math.abs(red - Pixels.red(added)) <= TOLERANCE && Math.abs(green - Pixels.green(added)) <= TOLERANCE
                        && Math.abs(blue - Pixels.blue(added)) <= TOLERANCE,
                name + ": the wall gained " + red + ", " + green + ", " + blue + " instead of " + Pixels.hex(added));
    }

    private static int wall(Pixels shot) {
        return shot.mean(WALL);
    }

    private Pixels shot(String name) {
        return this.lastFrame("post-effects-" + name);
    }

    private void setWall(int fromX, int toX, int fromY, int toY, DyeColor color) {
        BlockState block = Blocks.CONCRETE.pick(color).defaultBlockState();
        this.world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            for (int x = fromX; x < toX; x++) {
                for (int y = fromY; y < toY; y++) {
                    level.setBlockAndUpdate(new BlockPos(x, y, -4), block);
                }
            }
        });
        BlockPos last = new BlockPos(toX - 1, toY - 1, -4);
        this.waitUntil("wall synchronized", client -> client.level.getBlockState(last).equals(block));
        this.world.getConnection().waitForChunksRender();
    }

    private void onPlayer(Consumer<ServerPlayer> action) {
        this.world.getServer().runOnServer(server -> action.accept(server.getPlayerList().getPlayers().getFirst()));
    }

    /** A red rectangle over the finished world, {@link #PAINTED}. */
    private static void paint() {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                main.getColorTexture(), new Vector4f(1, 0, 0, 1), main.getDepthTexture(), 0,
                PAINTED.x, main.height - PAINTED.y - PAINTED.height, PAINTED.width, PAINTED.height, 0);
    }

    private static TimedPostEffect tint(Consumer<Std140Builder> values) {
        return TimedPostEffect.builder(TINT).duration(LONG)
                .uniforms(TINT_BLOCK, (block, progress) -> values.accept(block)).build();
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("glue-showcase-tests", path);
    }
}
