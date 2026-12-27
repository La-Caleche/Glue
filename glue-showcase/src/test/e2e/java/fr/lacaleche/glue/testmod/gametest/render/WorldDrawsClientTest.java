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
import fr.lacaleche.glue.client.shader.ShadedBufferSource;
import fr.lacaleche.glue.client.shader.ShaderContext;
import fr.lacaleche.glue.client.shader.bloom.Bloom;
import fr.lacaleche.glue.testmod.Testmod;
import fr.lacaleche.glue.testmod.gametest.Pixels;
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
            this.improvedTransparency(true);
            this.hiddenBehindTheWall("improved");
            this.improvedTransparency(false);
            this.chunkBorders(DebugScreenEntryStatus.ALWAYS_ON);
            this.requireChunkBorders();
            this.hiddenBehindTheWall("chunk-borders");
            this.chunkBorders(DebugScreenEntryStatus.NEVER);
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
        this.showNothing();
        Pixels nothing = this.shot(mode + "-nothing");
        require(!isRed(nothing, IN_THE_OPEN), mode + ": the view must have no red of its own beside the wall");

        this.showOverFinishedWorld(() -> square(AdditiveSpriteRenderer.getPipeline(), BEHIND_THE_WALL));
        this.requireHalfHidden(mode + "-onto-the-world");
        this.showOverFinishedWorld(WorldDrawsClientTest::triangle);
        this.requireHalfHidden(mode + "-triangles");
        this.showInLevel(context -> submit(context, TestShaders.HOLOGRAM, TestShaders.HOLOGRAM.renderType(TEXTURE)));
        int shaded = this.requireHalfHidden(mode + "-submitted");
        // The text type's vertices lack what the hologram reads, so the game draws them unshaded.
        this.showInLevel(context -> submit(context, TestShaders.HOLOGRAM, RenderTypes.text(TEXTURE)));
        int unshaded = this.requireHalfHidden(mode + "-submitted-text");
        require(Pixels.distance(shaded, unshaded) > 40, mode + ": the hologram must not shade the text type, "
                + Pixels.hex(shaded) + " and " + Pixels.hex(unshaded));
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

    /** The colour of the seen half. */
    private int requireHalfHidden(String name) {
        Pixels shot = this.shot(name);
        int seen = colorAt(shot, IN_THE_OPEN);
        require(isRed(shot, IN_THE_OPEN), name + ": not drawn beside the wall, " + Pixels.hex(seen));
        require(!isRed(shot, ON_THE_WALL),
                name + ": drawn over the wall that hides it, " + Pixels.hex(colorAt(shot, ON_THE_WALL)));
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

    /** The borders draw yellow lines across the sky, beside the wall. */
    private void requireChunkBorders() {
        this.showNothing();
        Pixels shot = this.shot("chunk-borders");
        int x = shot.width() / 2 + IN_THE_OPEN;
        require(IntStream.range(0, shot.height()).anyMatch(y -> Pixels.distance(shot.at(x, y), 0xFFFF00) < 8),
                "The chunk borders must be drawn");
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
