package fr.lacaleche.glue.testmod.gametest.render;

import fr.lacaleche.glue.client.viewport.GameViewport;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import fr.lacaleche.glue.testmod.gametest.Pixels.Hue;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * A viewport away from every edge of the window shows the whole view of the world, up to its corners and nowhere
 * else, with and without a screen that blurs it.
 *
 * <p>The player faces the middle of a wall of four colours, one per quadrant of the view, with a black square in its
 * centre. The viewport has the window's proportions, so it must show at every point what the window alone shows at the
 * same point of the view: the quadrants tell an offset, a flip or a missing strip, the black square a scale.</p>
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class ViewportEdgesClientTest extends RenderClientTests.Arena {

    private static final GameViewport.Bounds WINDOW = new GameViewport.Bounds(0, 0, 1280, 720);
    private static final GameViewport.Bounds VIEWPORT = new GameViewport.Bounds(200, 120, 800, 450);

    /** The corner where the four quadrants meet, in front of the player's eyes. */
    private static final BlockPos WALL_MIDDLE = new BlockPos(0, 8, -4);
    private static final int WALL_REACH = 8;

    /** Distances from the middle of the viewport, in its pixels: the black square ends between the two. */
    private static final int IN_SQUARE = 60;
    private static final int PAST_SQUARE = 140;
    /** How far above the middle a row crosses the red and the green alone, clear of the black square's blur. */
    private static final int ROW_ABOVE_SQUARE = 170;
    /** How far on each side of the middle that row is read: past the blur of the edge between the two. */
    private static final int ROW_REACH = 60;

    /** What a concrete's own texture and the rounding of its light leave between two pixels of one quadrant. */
    private static final int SAME = 8;
    private static final int DIFFERENT = 40;

    @Override
    protected void renderTest() {
        this.buildWall();
        this.time(NOON);
        // Seen by a spectator, whose view has no hand.
        this.world.getServer().runOnServer(server ->
                server.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SPECTATOR));
        float eyeHeight = this.context.computeOnClient(client -> client.player.getEyeHeight());
        this.pose(0, WALL_MIDDLE.getY() - eyeHeight, 0, 180, 0);
        this.world.getConnection().waitForChunksRender();
        this.context.waitTicks(20);
        this.toggleHud();
        try {
            Pixels sharp = this.checkEdges("viewport-edges", this::lastFrame);
            require(edgeSharpness(sharp) > 0.5, "Two quadrants must meet at a sharp edge: " + edgeSharpness(sharp));
            this.checkEdges("viewport-edges-outside-the-loop", this::frameOutsideTheLoop);

            this.context.runOnClient(client -> client.options.menuBackgroundBlurriness().set(10));
            this.context.setScreen(BlurringScreen::new);
            Pixels blurred = this.checkEdges("viewport-edges-blurred", this::lastFrame);
            require(edgeSharpness(blurred) < 0.2, "The screen must blur the world: " + edgeSharpness(blurred));
        } finally {
            this.context.runOnClient(client -> GameViewport.clear());
            this.context.setScreen(() -> null);
            this.toggleHud();
        }
    }

    private void buildWall() {
        this.world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            for (int x = -WALL_REACH; x < WALL_REACH; x++) {
                for (int y = -WALL_REACH; y < WALL_REACH; y++) {
                    boolean square = x >= -1 && x < 1 && y >= -1 && y < 1;
                    DyeColor color = square ? DyeColor.BLACK : Quadrant.at(x >= 0, y < 0).color;
                    level.setBlockAndUpdate(WALL_MIDDLE.offset(x, y, 0),
                            Blocks.CONCRETE.pick(color).defaultBlockState());
                }
            }
        });
        BlockPos last = WALL_MIDDLE.offset(WALL_REACH - 1, WALL_REACH - 1, 0);
        this.waitUntil("wall synchronized", client -> !client.level.getBlockState(last).isAir());
    }

    /** Shows the same view in the window alone, then in the viewport, which it returns. */
    private Pixels checkEdges(String name, Function<String, Pixels> frame) {
        Pixels window = this.shoot(name + "-window", null, frame);
        Pixels viewport = this.shoot(name, VIEWPORT, frame);
        int outside = viewport.at(0, 0);
        int cornerX = VIEWPORT.width() / 2;
        int cornerY = VIEWPORT.height() / 2;
        for (Quadrant quadrant : Quadrant.values()) {
            int corner = quadrant.color(window, WINDOW, WINDOW.width() / 2 - 1, WINDOW.height() / 2 - 1);
            require(Pixels.hue(corner) == quadrant.hue, quadrant.describe(name, "the window's corner", corner));
            require(Pixels.distance(corner, outside) > DIFFERENT,
                    quadrant.describe(name, "outside the viewport", outside));

            this.requireSameView(name, quadrant, window, viewport, IN_SQUARE, IN_SQUARE);
            this.requireSameView(name, quadrant, window, viewport, PAST_SQUARE, PAST_SQUARE);
            this.requireSameView(name, quadrant, window, viewport, cornerX - 1, cornerY - 1);

            this.requireOutside(name, quadrant, viewport, outside, cornerX, cornerY - 1);
            this.requireOutside(name, quadrant, viewport, outside, cornerX - 1, cornerY);
            this.requireOutside(name, quadrant, viewport, outside, cornerX, cornerY);
        }
        return viewport;
    }

    /** Fabric's screenshot has the renderer draw a frame of its own, as a mod may, outside the game's loop. */
    private Pixels frameOutsideTheLoop(String name) {
        this.game.waitForWorldFrames(5);
        return Pixels.read(this.context.takeScreenshot(name));
    }

    private Pixels shoot(String name, GameViewport.@Nullable Bounds bounds, Function<String, Pixels> frame) {
        this.context.runOnClient(client -> {
            if (bounds == null) GameViewport.clear();
            else GameViewport.set(bounds);
        });
        Pixels pixels = frame.apply(name);
        require(pixels.width() == WINDOW.width() && pixels.height() == WINDOW.height(),
                "The window is " + pixels.width() + "x" + pixels.height());
        return pixels;
    }

    /** The viewport shows, this far from its middle, what the window shows at the same point of the view. */
    private void requireSameView(String name, Quadrant quadrant, Pixels window, Pixels viewport,
                                 int reachX, int reachY) {
        int expected = quadrant.color(window, WINDOW, reachX * WINDOW.width() / VIEWPORT.width(),
                reachY * WINDOW.height() / VIEWPORT.height());
        int actual = quadrant.color(viewport, VIEWPORT, reachX, reachY);
        require(Pixels.distance(expected, actual) <= SAME, quadrant.describe(name,
                "%d, %d from the middle, where the window shows %s,"
                        .formatted(reachX, reachY, Pixels.hex(expected)), actual));
    }

    private void requireOutside(String name, Quadrant quadrant, Pixels viewport, int outside,
                                int reachX, int reachY) {
        int actual = quadrant.color(viewport, VIEWPORT, reachX, reachY);
        require(actual == outside, quadrant.describe(name,
                reachX + ", " + reachY + " from the middle, past the edge,", actual));
    }

    /** How sharp the edge from the red to the green is: 1 when one pixel makes the whole change, less when many do. */
    private static double edgeSharpness(Pixels viewport) {
        int middle = VIEWPORT.x() + VIEWPORT.width() / 2;
        int y = VIEWPORT.y() + VIEWPORT.height() / 2 - ROW_ABOVE_SQUARE;
        int steepest = 0;
        for (int x = middle - ROW_REACH; x < middle + ROW_REACH; x++) {
            steepest = Math.max(steepest, Pixels.distance(viewport.at(x, y), viewport.at(x + 1, y)));
        }
        int whole = Pixels.distance(viewport.at(middle - ROW_REACH, y), viewport.at(middle + ROW_REACH, y));
        return (double) steepest / whole;
    }

    private enum Quadrant {
        TOP_LEFT(DyeColor.RED, Hue.RED),
        TOP_RIGHT(DyeColor.LIME, Hue.GREEN),
        BOTTOM_LEFT(DyeColor.BLUE, Hue.BLUE),
        BOTTOM_RIGHT(DyeColor.WHITE, Hue.NONE);

        private final DyeColor color;
        private final Hue hue;

        Quadrant(DyeColor color, Hue hue) {
            this.color = color;
            this.hue = hue;
        }

        private static Quadrant at(boolean right, boolean bottom) {
            if (bottom) return right ? BOTTOM_RIGHT : BOTTOM_LEFT;
            return right ? TOP_RIGHT : TOP_LEFT;
        }

        /** The colour this many pixels from the middle of {@code area}, 0 being the first, on both axes. */
        private int color(Pixels pixels, GameViewport.Bounds area, int reachX, int reachY) {
            int middleX = area.x() + area.width() / 2;
            int middleY = area.y() + area.height() / 2;
            boolean right = this == TOP_RIGHT || this == BOTTOM_RIGHT;
            boolean bottom = this == BOTTOM_LEFT || this == BOTTOM_RIGHT;
            return pixels.at(right ? middleX + reachX : middleX - 1 - reachX,
                    bottom ? middleY + reachY : middleY - 1 - reachY);
        }

        private String describe(String name, String where, int color) {
            return "%s, %s: %s shows %s".formatted(name, this, where, Pixels.hex(color));
        }
    }

    /** Vanilla's background over the world, its blur included, and nothing else. */
    private static final class BlurringScreen extends Screen {

        private BlurringScreen() {
            super(CommonComponents.EMPTY);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
