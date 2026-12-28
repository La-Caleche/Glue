package fr.lacaleche.glue.testmod.gametest.render;

import com.mojang.blaze3d.platform.Window;
import fr.lacaleche.glue.client.viewport.GameViewport;
import fr.lacaleche.glue.gametest.IrisTest;
import fr.lacaleche.glue.testmod.blocks.demo.TestShaderBlockEntity;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import fr.lacaleche.glue.testmod.gametest.ShaderPack;
import fr.lacaleche.glue.testmod.gametest.WorldClientTest;
import fr.lacaleche.glue.testmod.registries.TestBlocks;
import fr.lacaleche.glue.testmod.render.TestShaderPipelines;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

/** Independent Fabric entrypoints sharing a disposable, reproducible rendering arena. */
@SuppressWarnings({"PMD.TestClassWithoutTestCases", "PMD.MissingStaticMethodInNonInstantiatableClass"}) // Namespace for Fabric entrypoint classes.
public final class RenderClientTests {

    private RenderClientTests() {
    }

    public abstract static class Arena extends WorldClientTest {

        protected static final int NOON = 6000;
        protected static final int MIDNIGHT = 18000;
        /** The hotbar slot {@link #pose} selects. */
        protected static final int HELD_SLOT = 8;

        @Override
        protected final void test() {
            this.world.getServer().runOnServer(server -> {
                ServerLevel level = server.overworld();
                for (int x = -12; x <= 12; x++) {
                    for (int z = -12; z <= 16; z++) {
                        level.setBlockAndUpdate(new BlockPos(x, -1, z), (x < 0 ? Blocks.STONE_BRICKS : Blocks.QUARTZ_BLOCK).defaultBlockState());
                    }
                }
                for (int y = 0; y < 4; y++) {
                    level.setBlockAndUpdate(new BlockPos(4, y, 7), Blocks.DYED_TERRACOTTA.pick(DyeColor.RED).defaultBlockState());
                    level.setBlockAndUpdate(new BlockPos(7, y, 7), Blocks.DYED_TERRACOTTA.pick(DyeColor.BLUE).defaultBlockState());
                }
            });
            this.time(MIDNIGHT);
            this.world.getServer().runCommand("summon minecraft:cow 5 0 8 {NoAI:1b,Silent:1b,Invulnerable:1b}");
            this.pose(9, 0, 13, 125, 15);
            this.world.getConnection().waitForChunksRender();
            try {
                this.renderTest();
            } finally {
                this.context.runOnClient(client -> GameViewport.clear());
            }
        }

        protected abstract void renderTest();

        protected void time(int ticks) {
            this.world.getServer().runCommand("time set " + ticks);
            this.waitUntil("time synchronized", client -> Math.abs(client.level.getOverworldClockTime() - ticks) < 100);
            // A pack adapts to a new light over a few seconds, as an eye does.
            if (ShaderPack.wanted()) this.context.waitTicks(60);
        }

        protected void toggleHud() {
            this.context.runOnClient(client -> client.gui.hud.toggle());
        }

        protected void pose(double x, double y, double z, float yaw, float pitch) {
            this.world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleportTo(x, y, z));
            this.waitUntil("player teleport synchronized", client -> client.player.position().distanceToSqr(x, y, z) < 0.01);
            this.context.runOnClient(client -> {
                client.player.setYRot(yaw);
                client.player.setXRot(pitch);
                client.player.getInventory().setSelectedSlot(HELD_SLOT);
            });
        }
    }

    /**
     * The demo blocks whose renderers draw through Glue's pipelines, in front of a black wall: each of the three effects
     * is seen, with the look its shader gives it.
     */
    public static final class DemoBlocks extends Arena {

        private static final BlockPos SHADER_BLOCK = new BlockPos(-3, 0, -1);
        /**
         * What tells the sword drawn through each shader from the one the game draws, with or without a pack: the
         * additive one burns out, the enchanted one glows gold and purple, the hologram filters red out. Whatever its
         * angle and its light, the game's sword has no pixel over 250, a seventh of warm ones at most, and at least 0.37
         * times as much red as green.
         */
        private static final Map<String, Predicate<List<Integer>>> SWORDS = Map.of(
                "additive_sprite", sword -> share(sword, color -> Pixels.light(color) >= 250) > 0.2,
                "enchanted_glow", sword -> share(sword, color -> Pixels.red(color) > Pixels.blue(color) + 10) > 0.18,
                "hologram", sword -> Pixels.red(Pixels.mean(sword)) < 0.31 * Pixels.green(Pixels.mean(sword)));
        /** Where each effect floats above its block, in pixels of the 1280x720 image. */
        private static final Rectangle SWORD = new Rectangle(260, 200, 170, 170);
        private static final Rectangle SHARDS = new Rectangle(430, 332, 290, 40);
        private static final Rectangle SPRITE = new Rectangle(740, 270, 160, 100);
        /** How much a pixel changes, out of 255, when an effect is drawn over it. */
        private static final int DRAWN_OVER = 24;
        /** An effect is judged once it covers this share of its rectangle. */
        private static final double ENOUGH = 0.05;
        /** The items turn, thin from the side, and the enchanted glow comes and goes. */
        private static final int ATTEMPTS = 8;

        @Override
        protected void renderTest() {
            this.world.getServer().runOnServer(server -> {
                ServerLevel level = server.overworld();
                for (int x = -12; x <= 12; x++) {
                    for (int y = 0; y < 9; y++) {
                        level.setBlockAndUpdate(new BlockPos(x, y, -6), Blocks.CONCRETE.pick(DyeColor.BLACK).defaultBlockState());
                    }
                }
            });
            this.time(NOON);
            this.pose(0, 0, 4, 180, 0);
            this.toggleHud();
            try {
                this.world.getConnection().waitForChunksRender();
                Pixels nothing = this.lastFrame("demo-blocks-nothing");
                this.placeBlocks();
                this.checkEffects(nothing);
            } finally {
                this.toggleHud();
            }
        }

        private void placeBlocks() {
            this.world.getServer().runOnServer(server -> {
                ServerLevel level = server.overworld();
                level.setBlockAndUpdate(SHADER_BLOCK, TestBlocks.TEST_SHADER_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(SHADER_BLOCK.east(2), TestBlocks.TEST_SPINNING_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(SHADER_BLOCK.east(4), TestBlocks.TEST_ADDITIVE_SPRITE_BLOCK.defaultBlockState());
                level.setBlockAndUpdate(SHADER_BLOCK.east(6), TestBlocks.TEST_OUTLINE_BLOCK.defaultBlockState());
            });
        }

        private void checkEffects(Pixels nothing) {
            List<String> shaders = new ArrayList<>();
            for (String shader = this.shaderName(0); !shaders.contains(shader); shader = this.shaderName(shaders.size())) {
                shaders.add(shader);
                require(SWORDS.containsKey(shader), "No look is known for " + shader);
                this.requireLook(shader, nothing, SWORD, SWORDS.get(shader));
                this.world.getServer().runOnServer(server ->
                        ((TestShaderBlockEntity) server.overworld().getBlockEntity(SHADER_BLOCK)).cycleShader());
            }
            require(shaders.size() == SWORDS.size(), "The shader block only goes through " + shaders);

            // The hologram turns the amethyst's purple into blue.
            this.requireLook("shards", nothing, SHARDS, shards -> Pixels.hue(Pixels.mean(shards)) == Pixels.Hue.BLUE);
            // The sprites add up to white where they overlap. Their halo is drawn apart, and stays pink on its own.
            this.requireLook("sprite", nothing, SPRITE, sprite ->
                    sprite.stream().anyMatch(color -> Pixels.distance(color, 0xFFFFFF) < 8));
        }

        private static double share(List<Integer> colors, IntPredicate which) {
            return (double) colors.stream().mapToInt(Integer::intValue).filter(which).count() / colors.size();
        }

        /** Waits for the block to show the shader at {@code index}, past the last one the first again. */
        private String shaderName(int index) {
            this.waitUntil("shader " + index + " synchronized", client ->
                    client.level.getBlockEntity(SHADER_BLOCK) instanceof TestShaderBlockEntity block
                            && TestShaderPipelines.nameOf(block.getShaderIndex()).equals(TestShaderPipelines.nameOf(index)));
            return this.context.computeOnClient(client -> TestShaderPipelines.nameOf(index));
        }

        /** Fails unless what is drawn in {@code area} over the bare wall comes to have this look. */
        private void requireLook(String effect, Pixels nothing, Rectangle area, Predicate<List<Integer>> look) {
            for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
                Pixels shot = this.lastFrame("demo-blocks-" + effect);
                List<Integer> drawn = new ArrayList<>();
                for (int x = area.x; x < area.x + area.width; x++) {
                    for (int y = area.y; y < area.y + area.height; y++) {
                        if (Pixels.distance(nothing.at(x, y), shot.at(x, y)) > DRAWN_OVER) drawn.add(shot.at(x, y));
                    }
                }
                if (drawn.size() > ENOUGH * area.width * area.height && look.test(drawn)) return;
                this.context.waitTicks(10);
            }
            throw new AssertionError(effect + ": not on the image, or without the look its shader gives it");
        }
    }

    public static final class ViewportSky extends Arena {

        @Override
        protected void renderTest() {
            boolean hasIris = FabricLoader.getInstance().isModLoaded("iris");
            try (IrisTest iris = hasIris ? new IrisTest(this.context) : null) {
                if (iris != null) iris.setEnabled(false);
                this.world.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SPECTATOR));
                this.time(NOON);
                this.pose(9, 160, 13, 0, 0);
                this.sky("day-window", 0, 0, 0);
                this.sky("day-viewport", 0, 0.55, 0.6);
                this.sky("day-viewport-below-horizon", 35, 0.55, 0.6);
                this.time(MIDNIGHT);
                this.sky("night-window", 0, 0, 0);
                this.sky("night-viewport", 0, 0.55, 0.6);
                this.sky("night-viewport-tall", 0, 0.28, 0.85);
                this.world.getServer().runOnServer(server -> {
                    ServerLevel nether = server.getLevel(Level.NETHER);
                    if (nether == null) throw new IllegalStateException("The Nether is not loaded");
                    server.getPlayerList().getPlayers().getFirst().teleportTo(nether, 0, 200, 0, Set.of(), 0, 0, false);
                });
                this.waitUntil("Nether synchronized", client -> client.level.dimension().equals(Level.NETHER));
                this.world.getConnection().waitForChunksRender();
                this.sky("no-sky-window", 0, 0, 0);
                this.sky("no-sky-viewport", 0, 0.55, 0.6);
            }
        }

        private void sky(String name, float pitch, double widthFraction, double heightFraction) {
            this.context.runOnClient(client -> {
                client.player.setYRot(0);
                client.player.setXRot(pitch);
                if (widthFraction == 0) {
                    GameViewport.clear();
                } else {
                    Window window = client.getWindow();
                    int width = Math.max(64, (int) (window.getWidth() * widthFraction));
                    int height = Math.max(64, (int) (window.getHeight() * heightFraction));
                    GameViewport.set(new GameViewport.Bounds((window.getWidth() - width) / 2, (window.getHeight() - height) / 2, width, height));
                }
            });
            this.game.waitForWorldFrames(5);
            this.screenshot("sky-" + name);
        }
    }
}
