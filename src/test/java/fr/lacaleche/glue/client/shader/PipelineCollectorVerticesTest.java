package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import fr.lacaleche.glue.client.shader.PipelineCollector.Conditions;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MeshView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableMesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.render.submit.ExtendedBlockModelSubmit;
import net.fabricmc.fabric.api.client.renderer.v1.render.submit.ExtendedItemSubmit;
import net.fabricmc.fabric.impl.client.indigo.renderer.IndigoRenderer;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.ExtendedBlockModelFeatureRenderer;
import net.fabricmc.fabric.impl.client.indigo.renderer.render.ExtendedItemFeatureRenderer;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.feature.BlockModelFeatureRenderer;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState.FoilType;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.model.SimpleModelWrapper;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;

/** What a pipeline draws of an item, a model or a block, against what the game's own renderers write for the same. */
class PipelineCollectorVerticesTest {

    private static final int LIGHT = LightCoordsUtil.pack(3, 10);
    private static final int OVERLAY = OverlayTexture.pack(5, OverlayTexture.RED_OVERLAY_V);
    private static final int[] TINTS = {0x80FF4020, 0xFF20FF40};
    private static final int NOT_TINTED = -1;
    private static final int NO_OUTLINE = 0;

    private static final Identifier PIPELINE_ID = Identifier.fromNamespaceAndPath("glue-unit", "collector_vertices");
    private static final GluePipeline PIPELINE =
            GluePipeline.builder(PIPELINE_ID, PIPELINE_ID, PIPELINE_ID).build();
    private static final TextureAtlasSprite SPRITE = new TextureAtlasSprite(Sheets.CHEST_SHEET,
            new SpriteContents(PIPELINE_ID, new FrameSize(16, 16), new NativeImage(16, 16, true)),
            256, 128, 32, 48, 0) {
    };

    @BeforeAll
    static void useFabricsRenderer() {
        Renderer.register(IndigoRenderer.INSTANCE);
    }

    @AfterAll
    static void freeTheSprite() {
        SPRITE.close();
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void anItemIsWrittenAsTheGameWritesIt(Route route) {
        assertWrittenAsTheGameDoes(route, item(FoilType.NONE, NO_OUTLINE));
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void aModelIsWrittenAsTheGameWritesIt(Route route) {
        assertWrittenAsTheGameDoes(route, models(NO_OUTLINE));
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void aBlockModelIsWrittenAsTheGameWritesIt(Route route) {
        assertWrittenAsTheGameDoes(route, blockModel(NO_OUTLINE));
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void aMeshOnAnItemIsWrittenAsFabricWritesIt(Route route) {
        Mesh mesh = mesh();
        assertWrittenAsTheGameDoes(route, (pose, collector) -> collector.submitItem(pose, ItemDisplayContext.FIXED,
                LIGHT, OVERLAY, NO_OUTLINE, TINTS, ItemQuads.split(quads()), mesh, FoilType.NONE));
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void aMeshOnABlockModelIsWrittenAsFabricWritesIt(Route route) {
        assertWrittenAsTheGameDoes(route, blockModelByLayer(PipelineCollectorVerticesTest::typeOfLayer, mesh()));
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void theQuadsOfALayerWithoutATypeAreLeftOutAsFabricDoes(Route route) {
        assertWrittenAsTheGameDoes(route, blockModelByLayer(typesBut(ChunkSectionLayer.SOLID, null), mesh()));
    }

    /** Their format has neither overlay nor normal, which an entity's has; a quad writes both all the same. */
    @ParameterizedTest
    @EnumSource(Route.class)
    void aBlockOfTheTerrainsTypesIsDrawnThroughAnEntityPipeline(Route route) {
        for (Mesh mesh : new Mesh[]{null, mesh()})
            assertWrittenAsTheGameDoes(route, blockModelByLayer(layer -> RenderTypes.cutoutMovingBlock(), mesh));
        assertWrittenAsTheGameDoes(route, (pose, collector) -> collector.submitBlockModel(pose,
                RenderTypes.cutoutMovingBlock(), List.of(part()), TINTS, LIGHT, OVERLAY, NO_OUTLINE));
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void aBlockModelByLayerNeedsNoMesh(Route route) {
        assertWrittenAsTheGameDoes(route, blockModelByLayer(PipelineCollectorVerticesTest::typeOfLayer, null));
    }

    @ParameterizedTest
    @EnumSource(Route.class)
    void theGlintAndTheOutlineAreNotWritten(Route route) {
        int glowing = 0xFF00FF00;
        for (FoilType foil : FoilType.values())
            assertWritten(item(FoilType.NONE, NO_OUTLINE), route, item(foil, glowing));
        assertWritten(models(NO_OUTLINE), route, models(glowing));
        assertWritten(blockModel(NO_OUTLINE), route, blockModel(glowing));

        Scene withoutTheLayer = blockModelByLayer(typesBut(ChunkSectionLayer.SOLID, null), mesh());
        for (RenderType leftOut : List.of(RenderTypes.patternedShieldGlint(), RenderTypes.outline(PIPELINE_ID)))
            assertWritten(withoutTheLayer, route,
                    blockModelByLayer(typesBut(ChunkSectionLayer.SOLID, leftOut), mesh()));
    }

    private static Scene item(FoilType foil, int outline) {
        return (pose, collector) -> {
            ItemStackRenderState item = new ItemStackRenderState();
            ItemStackRenderState.LayerRenderState layer = item.newLayer();
            layer.setQuads(ItemQuads.split(quads()));
            for (int tint : TINTS) layer.tintLayers().add(tint);
            layer.setFoilType(foil);
            layer.setItemTransform(new ItemTransform(new Vector3f(10.0F, 20.0F, 30.0F),
                    new Vector3f(0.1F, 0.2F, 0.3F), new Vector3f(0.5F, 0.5F, 0.5F)));
            item.submit(pose, collector, LIGHT, OVERLAY, outline);
        };
    }

    /** One model twice, as two chests are: each keeps its own state, texture, tint and mapping until it is drawn. */
    private static Scene models(int outline) {
        Chest chest = new Chest();
        return (pose, collector) -> {
            collector.submitModel(chest, 0.4F, pose, RenderTypes.entityCutout(Sheets.CHEST_SHEET), LIGHT, OVERLAY,
                    TINTS[0], SPRITE, outline);
            pose.translate(2.0F, 0.0F, 0.0F);
            collector.submitModel(chest, 1.2F, pose, RenderTypes.entityTranslucent(Sheets.SHULKER_SHEET), LIGHT,
                    OVERLAY, -1, null, outline);
        };
    }

    private static Scene blockModel(int outline) {
        return (pose, collector) -> collector.submitBlockModel(pose, Sheets.cutoutBlockItemSheet(),
                List.of(part(), part()), TINTS, LIGHT, OVERLAY, outline);
    }

    /** The method Fabric adds to the collector, which gives each layer a type of its own. */
    private static Scene blockModelByLayer(Function<ChunkSectionLayer, @Nullable RenderType> types,
                                           @Nullable Mesh mesh) {
        return (pose, collector) -> collector.submitBlockModel(pose, types, true, List.of(part()), mesh, TINTS, LIGHT,
                OVERLAY, NO_OUTLINE);
    }

    private static RenderType typeOfLayer(ChunkSectionLayer layer) {
        return layer.translucent() ? Sheets.translucentItemSheet() : Sheets.cutoutBlockItemSheet();
    }

    private static Function<ChunkSectionLayer, @Nullable RenderType> typesBut(ChunkSectionLayer layer,
                                                                              @Nullable RenderType type) {
        return asked -> asked == layer ? type : typeOfLayer(asked);
    }

    private static BlockStateModelPart part() {
        QuadCollection.Builder quads = new QuadCollection.Builder();
        for (BakedQuad quad : quads()) quads.addCulledFace(quad.direction(), quad).addUnculledFace(quad);
        return new SimpleModelWrapper(quads.build(), true, null);
    }

    /**
     * Solid and blending, of two textures, tinted and not, in the three layers, one with a light of its own, and one
     * slanted as a flower's.
     */
    private static List<BakedQuad> quads() {
        List<BakedQuad> quads = new ArrayList<>();
        QuadEmitter out = Renderer.get().quadEmitter(quad -> quads.add(quad.toBakedQuad(SPRITE)));
        square(out, Direction.NORTH, Sheets.cutoutItemSheet(), NOT_TINTED).emit();
        square(out, Direction.UP, Sheets.cutoutItemSheet(), 1).chunkLayer(ChunkSectionLayer.SOLID).emit();
        square(out, Direction.EAST, Sheets.translucentItemSheet(), 0).emit();
        square(out, Direction.SOUTH, Sheets.cutoutBlockItemSheet(), 0).minLightmap(LightCoordsUtil.pack(7, 7)).emit();
        square(out, Direction.WEST, Sheets.translucentBlockItemSheet(), TINTS.length).emit();
        out.pos(0, 0.1F, 1.0F, 0.1F).pos(1, 0.1F, 0.0F, 0.1F).pos(2, 0.9F, 0.0F, 0.9F).pos(3, 0.9F, 1.0F, 0.9F);
        textured(out, Sheets.cutoutItemSheet(), NOT_TINTED).emit();
        return quads;
    }

    /** As {@link #quads}, with what only a mesh has: a light, a colour and a normal for each vertex. */
    private static Mesh mesh() {
        MutableMesh mesh = Renderer.get().mutableMesh();
        QuadEmitter out = mesh.emitter();
        square(out, Direction.DOWN, Sheets.cutoutItemSheet(), NOT_TINTED).chunkLayer(ChunkSectionLayer.SOLID).emit();
        square(out, Direction.NORTH, Sheets.cutoutBlockItemSheet(), 1)
                .color(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0x80808080)
                .lightmap(LightCoordsUtil.pack(0, 15), LightCoordsUtil.pack(7, 0), LightCoordsUtil.pack(15, 15), 0)
                .emit();
        square(out, Direction.EAST, Sheets.translucentItemSheet(), 0).emissive(true).emit();
        square(out, Direction.WEST, Sheets.translucentBlockItemSheet(), TINTS.length)
                .normal(2, 0.0F, 0.6F, 0.8F)
                .emit();
        return mesh.immutableCopy();
    }

    private static QuadEmitter square(QuadEmitter out, Direction face, RenderType type, int tint) {
        return textured(out.square(face, 0.0F, 0.25F, 1.0F, 1.0F, 0.125F), type, tint);
    }

    private static QuadEmitter textured(QuadEmitter out, RenderType type, int tint) {
        out.uvUnitSquare();
        return out.itemRenderType(type).tintIndex(tint)
                .chunkLayer(type.hasBlending() ? ChunkSectionLayer.TRANSLUCENT : ChunkSectionLayer.CUTOUT);
    }

    private static void assertWrittenAsTheGameDoes(Route route, Scene scene) {
        assertWritten(scene, route, scene);
    }

    private static void assertWritten(Scene byTheGame, Route route, Scene throughThePipeline) {
        SubmitNodeStorage collector = new GameCollector();
        submit(byTheGame, collector);
        WrittenQuads expected = drawnByTheGame(collector);
        assertFalse(expected.byTexture.isEmpty(), "the game writes nothing");

        WrittenQuads actual = route.draw(throughThePipeline);
        assertEquals(Set.of(PIPELINE.getPipeline()), actual.pipelines, "drawn through");
        assertEquals(expected.byTexture.keySet(), actual.byTexture.keySet(), "textures");
        for (Identifier texture : expected.byTexture.keySet())
            assertIterableEquals(expected.quads(texture), actual.quads(texture), texture::toString);
    }

    /** By the time the geometry is drawn, the caller's stack has moved on. */
    private static void submit(Scene scene, SubmitNodeCollector collector) {
        PoseStack pose = new PoseStack();
        pose.translate(5.0F, 6.0F, 7.0F);
        pose.rotateDegrees(Axis.YP, 40.0F);
        pose.scale(0.5F, 2.0F, 1.0F);
        scene.submit(pose, collector);
        pose.last().setIdentity();
    }

    private static WrittenQuads drawnByTheGame(SubmitNodeStorage collector) {
        WrittenQuads written = new WrittenQuads();
        collector.drainPhases(phase -> phase.sortInto((submit, ordered) -> draw(submit, written::buffer)));
        return written;
    }

    private static void draw(SubmitNode submit, Function<RenderType, VertexConsumer> buffers) {
        switch (submit) {
            case ItemFeatureRenderer.Submit item -> new ItemFeatureRenderer().write(List.of(item), buffers);
            case ModelFeatureRenderer.Submit<?> model -> new ModelFeatureRenderer().write(List.of(model), buffers);
            case BlockModelFeatureRenderer.Submit block ->
                    new BlockModelFeatureRenderer().write(List.of(block), buffers);
            case CustomFeatureRenderer.Submit custom -> new CustomFeatureRenderer().write(List.of(custom), buffers);
            case ExtendedItemSubmit item -> new ExtendedItemFeatureRenderer().write(List.of(item), buffers);
            case ExtendedBlockModelSubmit block ->
                    new ExtendedBlockModelFeatureRenderer().write(List.of(block), buffers);
            default -> throw new IllegalStateException("No renderer here for " + submit);
        }
    }

    private interface Scene {

        void submit(PoseStack pose, SubmitNodeCollector collector);
    }

    /** How the geometry of a wrapped collector reaches a buffer. */
    private enum Route {

        /** The collector is not the level's: it is given custom geometry, which the game draws. */
        GIVEN {
            @Override
            WrittenQuads draw(Scene scene) {
                SubmitNodeStorage collector = new GameCollector();
                Conditions conditions = new Conditions(null, false, false, false);
                submit(scene, PipelineCollector.over(collector, PIPELINE, conditions, new HeldGeometry()));
                return drawnByTheGame(collector);
            }
        },
        /** The collector is the level's, under a shader pack. */
        HELD {
            @Override
            WrittenQuads draw(Scene scene) {
                SubmitNodeStorage level = new GameCollector();
                HeldGeometry held = new HeldGeometry();
                Conditions conditions = new Conditions(level, true, false, false);
                submit(scene, PipelineCollector.over(level, PIPELINE, conditions, held));

                WrittenQuads written = new WrittenQuads();
                held.drain((pipeline, submits) -> submits.forEach(submit ->
                        submit.geometry().render(submit.pose(), written.buffer(submit.type()))));
                return written;
            }
        };

        abstract WrittenQuads draw(Scene scene);
    }

    /**
     * The game's collector, where a unit test cannot run it as it is: a model's submission asks the running game about
     * the water mask, and a mesh's is in a mixin of Fabric's.
     */
    private static final class GameCollector extends SubmitNodeStorage {

        @Override
        public <S> void submitModel(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType,
                                    int lightCoords, int overlayCoords, int tintedColor, @Nullable UvMapping uvMapping,
                                    int outlineColor) {
            order(0).solid.submit(new ModelFeatureRenderer.Submit<>(renderType, poseStack.last().copy(), model, state,
                    lightCoords, overlayCoords, tintedColor, uvMapping, null));
        }

        @Override
        public void submitItem(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords,
                               int overlayCoords, int outlineColor, int[] tintLayers, ItemQuads quads, MeshView mesh,
                               FoilType foilType) {
            order(0).solid.submit(new ExtendedItemSubmit(poseStack.last().copy(), displayContext, lightCoords,
                    overlayCoords, NO_OUTLINE, tintLayers, quads.all(), mesh, foilType));
        }

        @Override
        public void submitBlockModel(PoseStack poseStack, Function<ChunkSectionLayer, @Nullable RenderType> renderTypes,
                                     boolean translucent, List<BlockStateModelPart> parts, @Nullable Mesh mesh,
                                     int[] tintLayers, int lightCoords, int overlayCoords, int outlineColor) {
            order(0).solid.submit(new ExtendedBlockModelSubmit(poseStack.last().copy(), renderTypes, parts, mesh,
                    tintLayers, lightCoords, overlayCoords, -1, null));
        }
    }

    /** A lid on a box, open by the angle it is submitted with. */
    private static final class Chest extends Model<Float> {

        private final ModelPart lid;

        private Chest() {
            super(new ModelPart(List.of(cube(0, 10)), Map.of("lid", new ModelPart(List.of(cube(10, 4)), Map.of()))),
                    RenderTypes::entityCutout);
            this.lid = root().getChild("lid");
        }

        @Override
        public void setupAnim(Float angle) {
            super.setupAnim(angle);
            lid.xRot = angle;
        }

        private static ModelPart.Cube cube(int y, int height) {
            return new ModelPart.Cube(0, 0, -7.0F, y, -7.0F, 14.0F, height, 14.0F, 0.0F, 0.0F, 0.0F, false,
                    64.0F, 64.0F, EnumSet.allOf(Direction.class));
        }
    }

    /**
     * What is written for each texture. The render types are not compared, a pipeline has its own; nor is the order of
     * the quads, since the game draws what blends after the rest.
     */
    private static final class WrittenQuads {

        private final Map<Identifier, VertexText> byTexture = new TreeMap<>();
        private final Set<RenderPipeline> pipelines = new HashSet<>();

        private VertexConsumer buffer(RenderType type) {
            pipelines.add(type.pipeline());
            return byTexture.computeIfAbsent(type.state.textures.get("Sampler0").location(),
                    texture -> new VertexText());
        }

        private List<String> quads(Identifier texture) {
            List<String> vertices = byTexture.get(texture).vertices;
            List<String> quads = new ArrayList<>();
            for (int vertex = 0; vertex < vertices.size(); vertex += 4)
                quads.add(String.join("\n", vertices.subList(vertex, vertex + 4)));
            quads.sort(null);
            return quads;
        }
    }

    /** Every vertex as a line of text, for a failure that can be read. */
    private static final class VertexText implements VertexConsumer {

        private final List<String> vertices = new ArrayList<>();

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            vertices.add("at " + x + " " + y + " " + z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return setColor(ARGB.color(alpha, red, green, blue));
        }

        @Override
        public VertexConsumer setColor(int color) {
            return add("argb " + Integer.toHexString(color));
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return add("uv " + u + " " + v);
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return add("overlay " + u + " " + v);
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return add("light " + u + " " + v);
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return add("glint " + u + " " + v);
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return add("normal " + x + " " + y + " " + z);
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return add("width " + width);
        }

        private VertexConsumer add(String element) {
            vertices.add(vertices.removeLast() + ", " + element);
            return this;
        }
    }
}
