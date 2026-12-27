package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.lacaleche.glue.client.shader.PipelineCollector.Conditions;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PipelineCollectorTest {

    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/entity/chest/normal.png");
    private static final Identifier OTHER_TEXTURE = Identifier.withDefaultNamespace("textures/entity/chest/ender.png");
    private static final RenderType TEXTURED = RenderTypes.entityCutout(TEXTURE);
    private static final CustomGeometryRenderer GEOMETRY = (pose, buffer) -> {
    };
    private static final int[] NO_TINT = {};

    private static final GluePipeline OPAQUE = pipeline("collector_opaque").noBlend().build();
    private static final GluePipeline BLENDING = pipeline("collector_blending").build();

    private final PoseStack pose = new PoseStack();
    private final List<Call> calls = new ArrayList<>();
    private final SubmitNodeCollector level = recorder(SubmitNodeCollector.class, 0);
    private final HeldGeometry held = new HeldGeometry();

    @Test
    void theGameDrawsTheLevelsGeometryWhenItCan() {
        for (GluePipeline pipeline : List.of(OPAQUE, BLENDING)) {
            calls.clear();
            wrap(level, pipeline, plain()).submitCustomGeometry(pose, TEXTURED, GEOMETRY);

            assertEquals(List.of(new Call("submitCustomGeometry", 0, pose, pipeline.renderType(TEXTURE), GEOMETRY)),
                    calls);
            assertEquals(List.of(), drainHeld());
        }
    }

    @Test
    void underAPackTheLevelsGeometryIsHeld() {
        wrap(level, OPAQUE, pack()).submitCustomGeometry(pose, TEXTURED, GEOMETRY);

        assertEquals(List.of(), calls);
        assertEquals(List.of(OPAQUE.renderType(TEXTURE)), drainHeld());
    }

    @Test
    void improvedTransparencyHoldsWhatBlendsOnly() {
        wrap(level, BLENDING, improvedTransparency()).submitCustomGeometry(pose, TEXTURED, GEOMETRY);
        assertEquals(List.of(), calls);
        assertEquals(List.of(BLENDING.renderType(TEXTURE)), drainHeld());

        wrap(level, OPAQUE, improvedTransparency()).submitCustomGeometry(pose, TEXTURED, GEOMETRY);
        assertEquals(1, calls.size());
        assertEquals(List.of(), drainHeld());
    }

    @Test
    void theShadowPassKeepsTheGamesOwnCollector() {
        Conditions shadowPass = new Conditions(level, true, true, false);

        assertSame(level, wrap(level, BLENDING, shadowPass));
    }

    /** A scene, the hand or the interface: held, it would be drawn into the world. */
    @Test
    void anotherStorageIsNeverHeld() {
        List<RenderType> submitted = new ArrayList<>();
        SubmitNodeStorage scene = new SubmitNodeStorage() {
            @Override
            public void submitCustomGeometry(PoseStack poseStack, RenderType type, CustomGeometryRenderer geometry) {
                submitted.add(type);
            }
        };

        for (Conditions conditions : List.of(plain(), pack(), improvedTransparency()))
            wrap(scene, BLENDING, conditions).submitCustomGeometry(pose, TEXTURED, GEOMETRY);

        assertEquals(List.of(BLENDING.renderType(TEXTURE), BLENDING.renderType(TEXTURE), BLENDING.renderType(TEXTURE)),
                submitted);
        assertEquals(List.of(), drainHeld());
    }

    /** It may stand for the level's, where the game throws on a type that blends and has no pipelines for it. */
    @Test
    void anotherModsCollectorKeepsTheGamesLookWhereTheGameWouldThrow() {
        SubmitNodeCollector foreign = recorder(SubmitNodeCollector.class, 0);

        assertSame(foreign, wrap(foreign, BLENDING, improvedTransparency()));
        assertNotSame(foreign, wrap(foreign, OPAQUE, improvedTransparency()));
        assertNotSame(foreign, wrap(foreign, BLENDING, plain()));
    }

    @Test
    void theOrderIsKeptWhenTheGameDraws() {
        wrap(level, OPAQUE, plain()).order(3).submitCustomGeometry(pose, TEXTURED, GEOMETRY);

        assertEquals(List.of(new Call("submitCustomGeometry", 3, pose, OPAQUE.renderType(TEXTURE), GEOMETRY)), calls);
    }

    @Test
    void anOrderedSubmissionIsHeldWithTheOthers() {
        wrap(level, OPAQUE, pack()).order(3).submitCustomGeometry(pose, TEXTURED, GEOMETRY);

        assertEquals(List.of(), calls);
        assertEquals(List.of(OPAQUE.renderType(TEXTURE)), drainHeld());
    }

    @Test
    void whatThePipelineCannotDrawReachesTheCollectorAsItCame() {
        Model.Simple model = model(TEXTURED);
        ModelFeatureRenderer.CrumblingOverlay cracks = new ModelFeatureRenderer.CrumblingOverlay(3, pose.last());
        List<Consumer<OrderedSubmitNodeCollector>> submissions = List.of(
                out -> out.submitNameTag(pose, null, 2, Component.literal("name"), true, 15, null),
                out -> out.submitLeash(pose, null),
                out -> out.submitFlame(pose, null, null),
                out -> out.submitShadow(pose, 0.5f, List.of()),
                out -> out.submitText(pose, 1.0f, 2.0f, null, true, null, 15, 1, 2, 3),
                out -> out.submitTextBackground(pose, 1.0f, 2.0f, 3.0f, 4.0f, 5, null, 15),
                out -> out.submitMovingBlock(pose, null, 7),
                out -> out.submitCrumblingOverlay(model, Unit.INSTANCE, pose, TEXTURED, 15, 0, -1, cracks),
                out -> out.submitBreakingBlockModel(pose, List.of(), 3, true),
                out -> out.submitBreakingBlockModel(pose, List.of(), null, 3, true),
                out -> out.submitShapeOutline(pose, null, RenderTypes.lines(), -1, 2.0f, true),
                out -> out.submitQuadParticleGroup(null),
                out -> out.submitGizmoPrimitives(null, null, true),
                out -> out.submitCustom(null, null));

        for (Consumer<OrderedSubmitNodeCollector> submission : submissions) assertUnchanged(submission);
    }

    /** Some of them have a phase of their own, as a boat's water mask: the model must stay a model. */
    @Test
    void aTypeWithoutATextureReachesTheCollectorAsItCame() {
        RenderType untextured = RenderTypes.debugQuads();
        Model.Simple model = model(untextured);
        assertUnchanged(out -> out.submitModel(model, Unit.INSTANCE, pose, untextured, 15, 0, -1, null, 9));
        assertUnchanged(out -> out.submitCustomGeometry(pose, RenderTypes.lines(), GEOMETRY));
        assertUnchanged(out -> out.submitBlockModel(pose, untextured, List.of(), NO_TINT, 15, 0, 9));
    }

    @Test
    void theGlintAndTheOutlineAreLeftOut() {
        for (Conditions conditions : List.of(plain(), pack())) {
            for (RenderType type : List.of(RenderTypes.patternedShieldGlint(), RenderTypes.trimmedArmorGlint(),
                    RenderTypes.outline(TEXTURE))) {
                SubmitNodeCollector wrapped = wrap(level, OPAQUE, conditions);
                wrapped.submitModel(model(type), Unit.INSTANCE, pose, type, 15, 0, 0);
                wrapped.submitBlockModel(pose, type, List.of(), NO_TINT, 15, 0, 0);
                wrapped.submitCustomGeometry(pose, type, GEOMETRY);
            }
        }

        assertEquals(List.of(), calls);
        assertEquals(List.of(), drainHeld());
    }

    /** An enchanted item comes in one draw with its glint, whose type has the item's own texture. */
    @Test
    void anEnchantedModelIsDrawnWithoutItsGlint() {
        RenderType enchanted = RenderTypes.entitySolidGlint(TEXTURE);
        wrap(level, OPAQUE, pack()).submitModel(model(enchanted), Unit.INSTANCE, pose, enchanted, 15, 0, 0);

        assertEquals(List.of(OPAQUE.renderType(TEXTURE)), drainHeld());
    }

    /** Fabric has the renderer ask for a type by layer, and leave out a layer that has none. */
    @Test
    void aBlockIsDrawnByLayerWithoutTheLayersThatHaveNoType() {
        BlockStateModelPart part = new Quads(List.of(quad(ChunkSectionLayer.SOLID), quad(ChunkSectionLayer.CUTOUT),
                quad(ChunkSectionLayer.SOLID), quad(ChunkSectionLayer.TRANSLUCENT)));
        Map<ChunkSectionLayer, Identifier> textures = Map.of(ChunkSectionLayer.SOLID, TEXTURE,
                ChunkSectionLayer.CUTOUT, OTHER_TEXTURE);

        wrap(level, OPAQUE, pack()).submitBlockModel(pose, layer -> textures.containsKey(layer)
                ? BLENDING.createRenderType(textures.get(layer), "a new one each time", null)
                : null, false, List.of(part), null, NO_TINT, 15, 0, 0);

        Map<RenderType, Integer> quads = new HashMap<>();
        held.drain((pipeline, submits) -> {
            for (HeldGeometry.Submit submit : submits)
                submit.geometry().render(submit.pose(), quadCounter(() -> quads.merge(submit.type(), 1, Integer::sum)));
        });
        assertEquals(Map.of(OPAQUE.renderType(TEXTURE), 2, OPAQUE.renderType(OTHER_TEXTURE), 1), quads);
    }

    @Test
    void aWrapOfAWrapDrawsOnceThroughTheOuterOne() {
        for (Conditions conditions : List.of(plain(), pack())) {
            calls.clear();
            wrap(wrap(level, BLENDING, conditions), OPAQUE, conditions).submitCustomGeometry(pose, TEXTURED, GEOMETRY);

            List<RenderType> drawn = drainHeld();
            for (Call call : calls) drawn.add((RenderType) call.arguments().get(1));
            assertEquals(List.of(OPAQUE.renderType(TEXTURE)), drawn);
        }
    }

    @Test
    void aTypeWithABinderIsRefusedAndTheErrorSaysWhatToDo() {
        RenderType bound = OPAQUE.createRenderType(TEXTURE, "bound", pass -> {
        });
        for (Conditions conditions : List.of(plain(), pack())) {
            SubmitNodeCollector wrapped = wrap(level, OPAQUE, conditions);
            IllegalArgumentException refusal = assertThrows(IllegalArgumentException.class,
                    () -> wrapped.submitCustomGeometry(pose, bound, GEOMETRY));
            assertTrue(refusal.getMessage().contains("wrap()"), refusal::getMessage);
        }
        OPAQUE.releaseRenderType(bound);
    }

    private void assertUnchanged(Consumer<OrderedSubmitNodeCollector> submission) {
        calls.clear();
        submission.accept(level);
        submission.accept(level.order(2));
        List<Call> expected = List.copyOf(calls);

        for (Conditions conditions : List.of(plain(), pack())) {
            calls.clear();
            SubmitNodeCollector wrapped = wrap(level, OPAQUE, conditions);
            submission.accept(wrapped);
            submission.accept(wrapped.order(2));

            assertEquals(expected, calls);
            assertEquals(List.of(), drainHeld());
        }
    }

    private SubmitNodeCollector wrap(SubmitNodeCollector collector, GluePipeline pipeline, Conditions conditions) {
        return PipelineCollector.over(collector, pipeline, conditions, held);
    }

    private Conditions plain() {
        return new Conditions(level, false, false, false);
    }

    private Conditions pack() {
        return new Conditions(level, true, false, false);
    }

    private Conditions improvedTransparency() {
        return new Conditions(level, false, false, true);
    }

    private List<RenderType> drainHeld() {
        List<RenderType> types = new ArrayList<>();
        held.drain((pipeline, submits) -> submits.forEach(submit -> types.add(submit.type())));
        return types;
    }

    private <T extends OrderedSubmitNodeCollector> T recorder(Class<T> type, int order) {
        Class<?>[] proxied = {type};
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), proxied, (self, method, arguments) -> {
            switch (method.getName()) {
                case "equals" -> {
                    return self == arguments[0];
                }
                case "hashCode" -> {
                    return System.identityHashCode(self);
                }
                case "toString" -> {
                    return "recorder of order " + order;
                }
                case "order" -> {
                    return recorder(OrderedSubmitNodeCollector.class, (int) arguments[0]);
                }
                default -> {
                    calls.add(new Call(method.getName(), order, arguments));
                    return null;
                }
            }
        }));
    }

    private static Model.Simple model(RenderType type) {
        return new Model.Simple(new ModelPart(List.of(), Map.of()), texture -> type);
    }

    private static VertexConsumer quadCounter(Runnable onQuad) {
        Class<?>[] proxied = {VertexConsumer.class};
        return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(), proxied,
                (self, method, arguments) -> {
                    if (method.getName().equals("putBakedQuad")) onQuad.run();
                    return self;
                });
    }

    private static BakedQuad quad(ChunkSectionLayer layer) {
        Vector3f corner = new Vector3f();
        return new BakedQuad(corner, corner, corner, corner, 0L, 0L, 0L, 0L, Direction.UP,
                new BakedQuad.MaterialInfo(null, layer, TEXTURED, TEXTURED, TEXTURED, -1, null, 0));
    }

    private static GluePipeline.Builder pipeline(String name) {
        Identifier id = Identifier.fromNamespaceAndPath("glue-unit", name);
        return GluePipeline.builder(id, id, id);
    }

    /** Quads of no face in particular. */
    private record Quads(List<BakedQuad> all) implements BlockStateModelPart {

        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return direction == null ? all : List.of();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public Material.Baked particleMaterial() {
            throw new UnsupportedOperationException();
        }

        @Override
        public int materialFlags() {
            return 0;
        }
    }

    private record Call(String method, int order, List<@Nullable Object> arguments) {

        private Call(String method, int order, @Nullable Object... arguments) {
            this(method, order, Arrays.asList(arguments));
        }
    }
}
