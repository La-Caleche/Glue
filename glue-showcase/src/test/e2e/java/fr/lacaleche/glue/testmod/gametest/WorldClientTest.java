package fr.lacaleche.glue.testmod.gametest;

import com.mojang.blaze3d.pipeline.RenderTarget;
import fr.lacaleche.glue.gametest.ClientTest;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** Shared disposable-world fixture; discovery and execution belong entirely to Fabric. */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public abstract class WorldClientTest implements FabricClientGameTest {

    protected ClientGameTestContext context;
    protected ClientTest game;
    protected TestSingleplayerContext world;

    @Override
    @SuppressWarnings("PMD.AvoidCatchingGenericException") // Fixture boundary: attach diagnostics and rethrow the original failure.
    public final void runTest(ClientGameTestContext context) {
        this.context = context;
        this.game = new ClientTest(context);
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            this.world = world;
            world.getServer().runOnServer(server -> {
                ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
                player.setGameMode(GameType.SURVIVAL);
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                // The client stops flying once it stands on the ground: a player placed in the air must not fall.
                player.setNoGravity(true);
            });
            world.getConnection().waitForChunksRender();
            context.getInput().resizeWindow(1280, 720);
            context.runOnClient(client -> {
                client.options.guiScale().set(2);
                client.resizeGui();
                ShaderPack.requireActive();
            });
            try {
                this.test();
            } catch (RuntimeException | Error failure) {
                try {
                    context.takeScreenshot(this.getClass().getSimpleName() + "-FAILED");
                } catch (RuntimeException | Error captureFailure) {
                    failure.addSuppressed(captureFailure);
                }
                throw failure;
            } finally {
                context.setScreen(() -> null);
            }
        }
    }

    protected abstract void test();

    protected void waitUntil(String description, Predicate<Minecraft> condition) {
        this.game.waitUntil(description, condition, Duration.ofSeconds(60));
    }

    protected void reloadResources() {
        this.game.await("resource reload",
                this.context.computeOnClient(Minecraft::reloadResourcePacks), Duration.ofSeconds(60));
        this.waitUntil("the loading screen is gone", client -> client.gui.overlay() == null);
        this.world.getConnection().waitForChunksRender();
    }

    protected void screenshot(String name) {
        this.context.waitTicks(3);
        this.context.takeScreenshot(name);
    }

    /**
     * What the game's own loop drew last. Fabric's screenshot draws an image of its own instead, which lacks the
     * game's gizmos: the chunk borders, for one.
     */
    protected Pixels lastFrame(String name) {
        this.game.waitForWorldFrames(5);
        return this.awaitSaved(this.context.computeOnClient(client ->
                capture(client, client.gameRenderer.mainRenderTarget(), name)));
    }

    /**
     * Saves what {@code target} holds now, and reads it back once the GPU and the disk have followed. Called on the
     * client's thread; the test's thread waits with {@link #awaitSaved}.
     */
    protected static CompletableFuture<Pixels> capture(Minecraft client, RenderTarget target, String name) {
        CompletableFuture<Pixels> pixels = new CompletableFuture<>();
        String file = name + ".png";
        Path saved = client.gameDirectory.toPath().resolve(Screenshot.SCREENSHOT_DIR).resolve(file);
        Screenshot.grab(client.gameDirectory, file, target, 1,
                message -> pixels.completeAsync(() -> Pixels.read(saved)));
        return pixels;
    }

    protected Pixels awaitSaved(CompletableFuture<Pixels> capture) {
        return this.game.await("image saved", capture, Duration.ofSeconds(30));
    }

    protected static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    /**
     * The shapes enclose the same volume, give or take float rounding: a model's coordinates off the
     * binary grid land a few ulps apart once turned.
     */
    protected static void requireSame(String what, VoxelShape expected, VoxelShape actual) {
        double difference = volume(Shapes.join(expected, actual, BooleanOp.NOT_SAME));
        require(difference < 1e-6, what + " differs by " + difference + ": it is " + actual.toAabbs()
                + ", expected " + expected.toAabbs());
    }

    protected static double volume(VoxelShape shape) {
        double volume = 0;
        for (AABB box : shape.toAabbs()) volume += box.getXsize() * box.getYsize() * box.getZsize();
        return volume;
    }
}
