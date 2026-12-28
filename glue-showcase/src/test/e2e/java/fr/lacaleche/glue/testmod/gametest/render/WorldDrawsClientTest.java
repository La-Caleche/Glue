package fr.lacaleche.glue.testmod.gametest.render;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.render.BillboardSprite;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.PendingRuntimePipeline;
import fr.lacaleche.glue.client.shader.RuntimePipelineResult;
import fr.lacaleche.glue.client.shader.ShadedBufferSource;
import fr.lacaleche.glue.client.shader.ShaderContext;
import fr.lacaleche.glue.client.shader.bloom.Bloom;
import fr.lacaleche.glue.testmod.Testmod;
import fr.lacaleche.glue.testmod.gametest.Pixels;
import fr.lacaleche.glue.testmod.gametest.ShaderPack;
import fr.lacaleche.glue.testmod.registries.TestShaders;
import fr.lacaleche.glue.testmod.render.AdditiveSpriteRenderer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix4f;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.IntStream;

/**
 * What Glue draws onto the world, judged on the pixels. A wall fills the left of the view up to the middle column, so a
 * square centred there is hidden on its left when it is behind the wall, and seen on its right.
 */
@SuppressWarnings("PMD.TestClassWithoutTestCases")
public final class WorldDrawsClientTest extends RenderClientTests.Arena {

    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/block/white_concrete.png");
    private static final GluePipeline TRIANGLES = GluePipeline.builder(id("triangles"),
                    Testmod.id("core/additive_sprite"), Testmod.id("core/additive_sprite"))
            .vertexFormat(DefaultVertexFormat.ENTITY, PrimitiveTopology.TRIANGLES)
            .blend(BlendFunction.ADDITIVE)
            .depthWrite(false)
            .samplers("Sampler0")
            .build();
    private static final GluePipeline SCENE_COPY = GluePipeline.builder(id("scene_copy"),
                    id("core/scene_copy"), id("core/scene_copy"))
            .noBlend()
            .depthWrite(false)
            .samplers("SceneColor", "SceneDepth")
            .build();
    /** In blocks from the camera: the wall is between the two. */
    private static final float IN_FRONT_OF_THE_WALL = 2;
    private static final float BEHIND_THE_WALL = 6;
    /** Where a centred shape is looked at, in pixels from the middle column, where the wall ends. */
    private static final int ON_THE_WALL = -20;
    private static final int IN_THE_OPEN = 20;
    /** A name no shader declares, which one using it does not compile with. */
    private static final String UNDECLARED = "undeclared";

    /** Run by every frame until replaced: one over the finished world, the other as the level collects its draws. */
    private static Runnable overFinishedWorld = () -> { };
    private static Consumer<LevelRenderContext> inLevel = context -> { };

    static {
        RenderEvents.WORLD_COMPOSITED.register(() -> overFinishedWorld.run());
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> inLevel.accept(context));
    }

    @Override
    protected void renderTest() {
        this.world.getServer().runOnServer(server -> {
            ServerLevel level = server.overworld();
            BlockState wall = Blocks.CONCRETE.pick(DyeColor.BLUE).defaultBlockState();
            for (int x = -6; x < 0; x++) {
                for (int y = 0; y < 6; y++) {
                    level.setBlockAndUpdate(new BlockPos(x, y, 0), wall);
                }
            }
        });
        this.pose(0, 0, 4, 180, 0);
        this.toggleHud();
        try {
            this.hiddenBehindTheWall("classic");
            // Iris turns improved transparency off by itself when it draws with a pack.
            if (!ShaderPack.wanted()) {
                this.improvedTransparency(true);
                this.hiddenBehindTheWall("improved");
                this.improvedTransparency(false);
            }
            this.showChunkBorders();
            this.hiddenBehindTheWall("chunk-borders");
            this.chunkBorders(DebugScreenEntryStatus.NEVER);
            this.runtimePipeline();
            this.brokenRuntimePipeline();
            this.glow();
            this.sceneCopies("scene-copies");
            this.reload();
            this.hiddenBehindTheWall("reloaded");
            this.sceneCopies("scene-copies-reloaded");
        } finally {
            this.showNothing();
            this.improvedTransparency(false);
            this.chunkBorders(DebugScreenEntryStatus.NEVER);
            this.toggleHud();
        }
    }

    /** A red shape behind the wall, by each way there is to draw it. */
    private void hiddenBehindTheWall(String mode) {
        this.time(MIDNIGHT);
        this.requireNone(mode + "-nothing", Pixels.Hue.RED);

        this.showOverFinishedWorld(() -> square(AdditiveSpriteRenderer.getPipeline(), BEHIND_THE_WALL));
        this.requireHalfHidden(mode + "-onto-the-world", Pixels.Hue.RED);
        this.showOverFinishedWorld(WorldDrawsClientTest::triangle);
        this.requireHalfHidden(mode + "-triangles", Pixels.Hue.RED);
        this.showInLevel(context -> submit(context, TestShaders.HOLOGRAM, TestShaders.HOLOGRAM.renderType(TEXTURE)));
        int shaded = this.requireHalfHidden(mode + "-submitted", Pixels.Hue.RED);
        // The text type's vertices lack what the hologram reads, so the game draws them unshaded.
        this.showInLevel(context -> submit(context, TestShaders.HOLOGRAM, RenderTypes.text(TEXTURE)));
        int unshaded = this.requireHalfHidden(mode + "-submitted-text", Pixels.Hue.RED);
        require(Pixels.distance(shaded, unshaded) > 40, mode + ": the hologram must not shade the text type, "
                + Pixels.hex(shaded) + " and " + Pixels.hex(unshaded));
    }

    /** A pipeline compiled from text as the level is drawn, for a shape of ours then for the game's text type. */
    private void runtimePipeline() {
        this.requireNone("runtime-nothing", Pixels.Hue.GREEN);
        CompletableFuture<GluePipeline> made = new CompletableFuture<>();
        this.showOverFinishedWorld(() -> {
            if (!made.isDone()) made.complete(PlainShader.greenBlock("runtime"));
            square(made.join(), BEHIND_THE_WALL);
        });
        this.requireHalfHidden("runtime-onto-the-world", Pixels.Hue.GREEN);
        this.showInLevel(context -> submit(context, made.join(), RenderTypes.text(TEXTURE)));
        this.requireHalfHidden("runtime-submitted-text", Pixels.Hue.GREEN);
        this.showNothing();
        this.context.runOnClient(client -> made.join().release());
    }

    /** One compile finishes per frame. One that fails says why, and does not hold up the next. */
    private void brokenRuntimePipeline() {
        PendingRuntimePipeline broken = this.startCompiling(UNDECLARED);
        PendingRuntimePipeline whole = this.startCompiling(PlainShader.GREEN);
        this.context.waitTicks(20);
        this.context.runOnClient(client -> {
            require(broken.poll() instanceof RuntimePipelineResult.Failed failed && failed.log().contains(UNDECLARED),
                    "The log must name what is wrong: " + broken.poll());
            RuntimePipelineResult result = whole.poll();
            require(result != null, "A compile that failed must not take the turn of the next one");
            PlainShader.compiled(result).release();
        });
    }

    private PendingRuntimePipeline startCompiling(String colorExpression) {
        return this.context.computeOnClient(client ->
                PlainShader.builder("runtime").buildRuntimeAsync(PlainShader.sources(colorExpression)));
    }

    /** What is captured lights the image past its own edges, over the wall and over the sky. */
    private void glow() {
        this.time(MIDNIGHT);
        this.showNothing();
        Pixels before = this.shot("glow-nothing");
        this.showOverFinishedWorld(() ->
                Bloom.capture(() -> square(AdditiveSpriteRenderer.glowPipeline(), IN_FRONT_OF_THE_WALL)));
        // The halo's programs compile in the background from the first capture on, and it is skipped until then.
        this.context.waitTicks(20);
        Pixels glowing = this.shot("glow");
        int pastTheEdge = this.pixelsPerBlock(IN_FRONT_OF_THE_WALL) / 2 + 8;
        for (int fromMiddle : new int[] {-pastTheEdge, 0, pastTheEdge}) {
            int dark = colorAt(before, fromMiddle);
            int lit = colorAt(glowing, fromMiddle);
            require((lit >> 16) - (dark >> 16) > 30, "The glow must light the image " + fromMiddle
                    + " pixels from the middle: " + Pixels.hex(dark) + " became " + Pixels.hex(lit));
        }
    }

    /** A shader reads the image and the depth behind it: over the wall, then over the sky. */
    private void sceneCopies(String name) {
        this.time(NOON);
        this.showNothing();
        Pixels before = this.shot(name + "-nothing");
        int block = this.pixelsPerBlock(IN_FRONT_OF_THE_WALL);

        this.showOverFinishedWorld(() -> sceneCopy(-0.5f));
        Pixels overTheWall = this.shot(name + "-wall");
        int leftHalf = colorAt(overTheWall, -block * 3 / 4);
        int inverted = 0xFFFFFF - colorAt(before, -block * 3 / 4);
        require(Pixels.distance(leftHalf, inverted) <= 3, "The colour copy must be the image behind: "
                + Pixels.hex(leftHalf) + " instead of " + Pixels.hex(inverted));
        int rightHalf = colorAt(overTheWall, -block / 4);
        require(Pixels.hue(rightHalf) == Pixels.Hue.GREEN,
                "The depth copy must hold the wall: " + Pixels.hex(rightHalf));

        this.showOverFinishedWorld(() -> sceneCopy(0.5f));
        Pixels overTheSky = this.shot(name + "-sky");
        require(isRed(overTheSky, block * 3 / 4), "The depth copy must be empty over the sky");
    }

    private void reload() {
        this.showNothing();
        this.game.await("resource reload",
                this.context.computeOnClient(Minecraft::reloadResourcePacks), Duration.ofSeconds(60));
        this.waitUntil("the loading screen is gone", client -> client.gui.overlay() == null);
        this.world.getConnection().waitForChunksRender();
    }

    /** Fails when the view has this hue of its own where a shape is looked for. */
    private void requireNone(String name, Pixels.Hue hue) {
        this.showNothing();
        int seen = colorAt(this.shot(name), IN_THE_OPEN);
        require(Pixels.hue(seen) != hue, name + ": already " + hue + " beside the wall, " + Pixels.hex(seen));
    }

    /** Fails unless the shape shows beside the wall and not over it. Returns the colour that shows. */
    private int requireHalfHidden(String name, Pixels.Hue hue) {
        Pixels shot = this.shot(name);
        int seen = colorAt(shot, IN_THE_OPEN);
        int wall = colorAt(shot, ON_THE_WALL);
        require(Pixels.hue(seen) == hue, name + ": not drawn beside the wall, " + Pixels.hex(seen));
        require(Pixels.hue(wall) != hue, name + ": drawn over the wall that hides it, " + Pixels.hex(wall));
        return seen;
    }

    private void showNothing() {
        this.show(() -> { }, context -> { });
    }

    private void showOverFinishedWorld(Runnable draw) {
        this.show(draw, context -> { });
    }

    private void showInLevel(Consumer<LevelRenderContext> draw) {
        this.show(() -> { }, draw);
    }

    private void show(Runnable overFinishedWorld, Consumer<LevelRenderContext> inLevel) {
        this.context.runOnClient(client -> {
            WorldDrawsClientTest.overFinishedWorld = overFinishedWorld;
            WorldDrawsClientTest.inLevel = inLevel;
        });
    }

    private Pixels shot(String name) {
        return this.lastFrame("world-draws-" + name);
    }

    private void improvedTransparency(boolean improved) {
        this.context.runOnClient(client -> client.options.improvedTransparency().set(improved));
        this.world.getConnection().waitForChunksRender();
        this.waitUntil("transparency changed", client -> client.gameRenderer.useImprovedTransparency() == improved);
    }

    private void chunkBorders(DebugScreenEntryStatus status) {
        this.context.runOnClient(client -> client.debugEntries.setStatus(DebugScreenEntries.CHUNK_BORDERS, status));
    }

    /** Turns them on and fails unless their yellow lines cross the sky beside the wall. */
    private void showChunkBorders() {
        this.showNothing();
        Pixels without = this.shot("chunk-borders-off");
        this.chunkBorders(DebugScreenEntryStatus.ALWAYS_ON);
        Pixels with = this.shot("chunk-borders");
        int x = with.width() / 2 + IN_THE_OPEN;
        require(IntStream.range(0, with.height()).anyMatch(y -> isBorder(with.at(x, y)) && !isBorder(without.at(x, y))),
                "The chunk borders must be drawn");
    }

    /** The lines are pure yellow, of which a pack keeps only the hue. */
    private static boolean isBorder(int color) {
        return ShaderPack.wanted() ? Pixels.hue(color) == Pixels.Hue.YELLOW : Pixels.distance(color, 0xFFFF00) < 8;
    }

    private static void square(GluePipeline pipeline, float distance) {
        try (ShadedBufferSource source = pipeline.wrap()) {
            square(source.getBuffer(pipeline.renderType(TEXTURE)), new Matrix4f(), 0, distance);
        }
    }

    /** A red square a block wide, straight ahead, {@code x} blocks to the right. */
    private static void square(VertexConsumer out, Matrix4f pose, float x, float distance) {
        new BillboardSprite().facingCamera(Minecraft.getInstance().gameRenderer.mainCamera())
                .emit(out, pose, x, 0, -distance, 0.5f, 0.5f, 255, 0, 0, 255, LightCoordsUtil.FULL_BRIGHT);
    }

    private static void submit(LevelRenderContext context, GluePipeline pipeline, RenderType type) {
        pipeline.wrap(context.submitNodeCollector()).submitCustomGeometry(context.poseStack(), type,
                (pose, out) -> square(out, pose.pose(), 0, BEHIND_THE_WALL));
    }

    private static void triangle() {
        try (ShadedBufferSource source = TRIANGLES.wrap()) {
            VertexConsumer out = source.getBuffer(TRIANGLES.renderType(TEXTURE));
            corner(out, -1, -1);
            corner(out, 1, -1);
            corner(out, 0, 1);
        }
    }

    private static void corner(VertexConsumer out, float x, float y) {
        out.addVertex(x, y, -BEHIND_THE_WALL).setColor(255, 0, 0, 255).setUv(0, 0).setUv1(0, 0)
                .setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(0, 0, 1);
    }

    /**
     * A square a block wide, {@code x} blocks to the right: its left half inverts the image behind it, its right half
     * is green over something and red over the sky.
     */
    @SuppressWarnings("PMD.CloseResource") // Glue owns the copies, the game the sampler.
    private static void sceneCopy(float x) {
        GpuTextureView color = Objects.requireNonNull(ShaderContext.get().sceneColorCopy(), "scene colour copy");
        GpuTextureView depth = Objects.requireNonNull(ShaderContext.get().sceneDepthCopy(), "scene depth copy");
        GpuSampler nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        RenderType type = SCENE_COPY.createRenderType(TEXTURE, "scene copies", pass -> {
            pass.setUniform("SceneColor", color, nearest);
            pass.setUniform("SceneDepth", depth, nearest);
        });
        try (ShadedBufferSource source = SCENE_COPY.wrap()) {
            square(source.getBuffer(type), new Matrix4f(), x, IN_FRONT_OF_THE_WALL);
        } finally {
            SCENE_COPY.releaseRenderType(type);
        }
    }

    /** How many pixels a block spans, this far ahead. */
    private int pixelsPerBlock(float distance) {
        return this.context.computeOnClient(client -> {
            double halfView = Math.toRadians(client.gameRenderer.mainCamera().getFov()) / 2;
            return (int) (client.getWindow().getHeight() / 2.0 / Math.tan(halfView) / distance);
        });
    }

    private static boolean isRed(Pixels shot, int fromMiddle) {
        return Pixels.hue(colorAt(shot, fromMiddle)) == Pixels.Hue.RED;
    }

    /** On the row of the crosshair, this many pixels right of the middle. */
    private static int colorAt(Pixels shot, int fromMiddle) {
        return shot.at(shot.width() / 2 + fromMiddle, shot.height() / 2);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("glue-showcase-tests", path);
    }
}
