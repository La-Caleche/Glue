package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.renderer.v1.Renderer;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.Mesh;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MeshView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadView;
import net.fabricmc.fabric.api.client.rendering.v1.SubmitRenderPhase;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.UvMapping;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Turns the items, models and blocks submitted to it into geometry of a pipeline's types, for the game's collector or
 * for {@link HeldGeometry}; see {@link GluePipeline#wrap(SubmitNodeCollector)}. The rest goes to the collector as it
 * came.
 */
@Environment(EnvType.CLIENT)
final class PipelineCollector implements SubmitNodeCollector {

    private static final Direction[] FACES = Direction.values();

    private final GluePipeline pipeline;
    private final SubmitNodeCollector collector;
    /** {@link #collector}, at the order this one submits in when the game draws. */
    private final OrderedSubmitNodeCollector ordered;
    /** Where the geometry waits, in no order but that of its submission; null when the game draws it. */
    private final @Nullable HeldGeometry held;

    private PipelineCollector(GluePipeline pipeline, SubmitNodeCollector collector, OrderedSubmitNodeCollector ordered,
                              @Nullable HeldGeometry held) {
        this.pipeline = pipeline;
        this.collector = collector;
        this.ordered = ordered;
        this.held = held;
    }

    @Override
    public OrderedSubmitNodeCollector order(int order) {
        return new PipelineCollector(pipeline, collector, collector.order(order), held);
    }

    @Override
    public <S> void submitModel(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType,
                                int lightCoords, int overlayCoords, int tintedColor, @Nullable UvMapping uvMapping,
                                int outlineColor) {
        if (isLeftOut(renderType)) return;

        RenderType shaded = shaded(renderType);
        if (shaded == null) {
            ordered.submitModel(model, state, poseStack, renderType, lightCoords, overlayCoords, tintedColor, uvMapping,
                    outlineColor);
            return;
        }
        draw(poseStack, shaded, (pose, buffer) -> {
            PoseStack parts = new PoseStack();
            parts.last().set(pose);
            model.setupAnim(state);
            model.renderToBuffer(parts, uvMapping == null ? buffer : uvMapping.wrap(buffer), lightCoords, overlayCoords,
                    tintedColor);
        });
    }

    @Override
    public void submitItem(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords,
                           int outlineColor, int[] tintLayers, ItemQuads quads,
                           ItemStackRenderState.FoilType foilType) {
        submitQuads(poseStack, quads.all(), quad -> quad.materialInfo().itemRenderType(), tintLayers, lightCoords,
                overlayCoords);
    }

    @Override
    public void submitItem(PoseStack poseStack, ItemDisplayContext displayContext, int lightCoords, int overlayCoords,
                           int outlineColor, int[] tintLayers, ItemQuads quads, MeshView mesh,
                           ItemStackRenderState.FoilType foilType) {
        // As Fabric's renderer does: beside a mesh, the baked quads take the normal of their corners too.
        Consumer<QuadEmitter> all = emitter -> {
            for (BakedQuad quad : quads.all()) emitter.fromBakedQuad(quad).emit();
            mesh.outputTo(emitter);
        };
        submitEmitted(poseStack, all, QuadView::itemRenderType, tintLayers, lightCoords, overlayCoords);
    }

    @Override
    public void submitBlockModel(PoseStack poseStack, RenderType renderType, List<BlockStateModelPart> parts,
                                 int[] tintLayers, int lightCoords, int overlayCoords, int outlineColor) {
        if (isLeftOut(renderType)) return;

        RenderType shaded = shaded(renderType);
        if (shaded == null) {
            ordered.submitBlockModel(poseStack, renderType, parts, tintLayers, lightCoords, overlayCoords,
                    outlineColor);
            return;
        }
        submitQuads(poseStack, quads(parts), quad -> shaded, tintLayers, lightCoords, overlayCoords);
    }

    @Override
    public void submitBlockModel(PoseStack poseStack, Function<ChunkSectionLayer, @Nullable RenderType> renderTypes,
                                 boolean translucent, List<BlockStateModelPart> parts, @Nullable Mesh mesh,
                                 int[] tintLayers, int lightCoords, int overlayCoords, int outlineColor) {
        // Asked once a layer: the quads are told apart by the identity of their type.
        Function<ChunkSectionLayer, @Nullable RenderType> typeOf = Util.memoize(renderTypes);
        submitQuads(poseStack, quads(parts), quad -> typeOf.apply(quad.materialInfo().layer()), tintLayers, lightCoords,
                overlayCoords);
        if (mesh == null) return;

        submitEmitted(poseStack, mesh::outputTo, quad -> typeOf.apply(quad.chunkLayer()), tintLayers, lightCoords,
                overlayCoords);
    }

    @Override
    public void submitCustomGeometry(PoseStack poseStack, RenderType renderType, CustomGeometryRenderer geometry) {
        if (isLeftOut(renderType)) return;

        if (lacksAnElement(renderType)) ordered.submitCustomGeometry(poseStack, renderType, geometry);
        else submitWhole(poseStack, renderType, geometry);
    }

    @Override
    public void submitShadow(PoseStack poseStack, float radius, List<EntityRenderState.ShadowPiece> pieces) {
        ordered.submitShadow(poseStack, radius, pieces);
    }

    @Override
    public void submitNameTag(PoseStack poseStack, @Nullable Vec3 nameTagAttachment, int offset, Component name,
                              boolean seeThrough, int lightCoords, CameraRenderState camera) {
        ordered.submitNameTag(poseStack, nameTagAttachment, offset, name, seeThrough, lightCoords, camera);
    }

    @Override
    public void submitText(PoseStack poseStack, float x, float y, FormattedCharSequence string, boolean dropShadow,
                           Font.DisplayMode displayMode, int lightCoords, int color, int backgroundColor,
                           int outlineColor) {
        ordered.submitText(poseStack, x, y, string, dropShadow, displayMode, lightCoords, color, backgroundColor,
                outlineColor);
    }

    @Override
    public void submitTextBackground(PoseStack poseStack, float x0, float y0, float x1, float y1, int color,
                                     Font.DisplayMode displayMode, int lightCoords) {
        ordered.submitTextBackground(poseStack, x0, y0, x1, y1, color, displayMode, lightCoords);
    }

    @Override
    public void submitFlame(PoseStack poseStack, EntityRenderState renderState, Quaternionf rotation) {
        ordered.submitFlame(poseStack, renderState, rotation);
    }

    @Override
    public void submitLeash(PoseStack poseStack, EntityRenderState.LeashState leashState) {
        ordered.submitLeash(poseStack, leashState);
    }

    @Override
    public <S> void submitCrumblingOverlay(Model<? super S> model, S state, PoseStack poseStack, RenderType renderType,
                                           int lightCoords, int overlayCoords, int tintedColor,
                                           ModelFeatureRenderer.CrumblingOverlay crumblingOverlay) {
        ordered.submitCrumblingOverlay(model, state, poseStack, renderType, lightCoords, overlayCoords, tintedColor,
                crumblingOverlay);
    }

    @Override
    public void submitMovingBlock(PoseStack poseStack, MovingBlockRenderState movingBlockRenderState,
                                  int outlineColor) {
        ordered.submitMovingBlock(poseStack, movingBlockRenderState, outlineColor);
    }

    @Override
    public void submitBreakingBlockModel(PoseStack poseStack, List<BlockStateModelPart> parts, int progress,
                                         boolean isBlockTranslucent) {
        ordered.submitBreakingBlockModel(poseStack, parts, progress, isBlockTranslucent);
    }

    @Override
    public void submitBreakingBlockModel(PoseStack poseStack, List<BlockStateModelPart> parts, Mesh mesh, int progress,
                                         boolean isBlockTranslucent) {
        ordered.submitBreakingBlockModel(poseStack, parts, mesh, progress, isBlockTranslucent);
    }

    @Override
    public void submitShapeOutline(PoseStack poseStack, VoxelShape shape, RenderType renderType, int color, float width,
                                   boolean afterTerrain) {
        ordered.submitShapeOutline(poseStack, shape, renderType, color, width, afterTerrain);
    }

    @Override
    public void submitQuadParticleGroup(QuadParticleRenderState particles) {
        ordered.submitQuadParticleGroup(particles);
    }

    @Override
    public void submitGizmoPrimitives(DrawableGizmoPrimitives.Group group, CameraRenderState camera, boolean onTop) {
        ordered.submitGizmoPrimitives(group, camera, onTop);
    }

    @Override
    public <T extends SubmitNode> void submitCustom(SubmitRenderPhase<T> phase, T submit) {
        ordered.submitCustom(phase, submit);
    }

    /** The outline, and the glint drawn on its own: its texture is the glint's, not the object's. */
    private static boolean isLeftOut(RenderType type) {
        return type.isOutline() || type.pipeline() == RenderPipelines.GLINT;
    }

    /** Whether geometry written for {@code type} may leave out what a vertex of the pipeline holds. */
    private boolean lacksAnElement(RenderType type) {
        RenderPipeline drawn = pipeline.getPipeline();
        if (type.pipeline() == drawn) return false;

        // While the level is drawn under a shader pack, Iris adds a normal to the block format the game writes in, and
        // the geometry may have none to give.
        VertexFormat written = RenderCompat.withDeclaredVertexFormats(type::format);
        VertexFormat needed = held == null
                ? drawn.getVertexFormatBinding(0)
                : RenderCompat.withDeclaredVertexFormats(() -> drawn.getVertexFormatBinding(0));
        return lacksAnElement(written, needed);
    }

    /** Of the elements {@link BufferBuilder} throws without. It does not look for one of a mod's own. */
    static boolean lacksAnElement(VertexFormat written, VertexFormat needed) {
        for (String element : BufferBuilder.elementNames)
            if (needed.contains(element) && !written.contains(element)) return true;
        return false;
    }

    /** The pipeline's type for {@code type}, null for one without a texture. */
    private @Nullable RenderType shaded(RenderType type) {
        if (pipeline.binder(type) != null)
            throw new IllegalArgumentException(type + " has a binder, which only GluePipeline.wrap() calls: draw it"
                    + " through wrap() while RenderEvents.WORLD_COMPOSITED fires");
        return pipeline.shaded(type);
    }

    /**
     * Submits geometry known to write what a vertex of the pipeline holds, whatever the format of {@code type}. Quads
     * do, but for the {@code UV3} and {@code LineWidth} of a format that has them.
     */
    private void submitWhole(PoseStack poseStack, RenderType type, CustomGeometryRenderer geometry) {
        RenderType shaded = shaded(type);
        if (shaded == null) ordered.submitCustomGeometry(poseStack, type, geometry);
        else draw(poseStack, shaded, geometry);
    }

    private void draw(PoseStack poseStack, RenderType shaded, CustomGeometryRenderer geometry) {
        if (held == null) ordered.submitCustomGeometry(poseStack, shaded, geometry);
        else held.hold(pipeline, poseStack.last(), shaded, geometry);
    }

    /**
     * Quads whose type has no texture keep it and the look the game gives them, but not their outline.
     *
     * @param typeOf null for a quad that is not drawn
     */
    private void submitQuads(PoseStack poseStack, List<BakedQuad> quads,
                             Function<BakedQuad, @Nullable RenderType> typeOf, int[] tintLayers, int lightCoords,
                             int overlayCoords) {
        Set<RenderType> types = new LinkedHashSet<>();
        for (BakedQuad quad : quads) types.add(typeOf.apply(quad));
        types.removeIf(type -> type == null || isLeftOut(type));
        for (RenderType type : types) {
            submitWhole(poseStack, type, (pose, buffer) -> {
                QuadInstance instance = new QuadInstance();
                instance.setLightCoords(lightCoords);
                instance.setOverlayCoords(overlayCoords);
                for (BakedQuad quad : quads) {
                    if (typeOf.apply(quad) != type) continue;

                    instance.setColor(tint(tintLayers, quad.materialInfo().tintIndex()));
                    buffer.putBakedQuad(pose, quad, instance);
                }
            });
        }
    }

    /**
     * Quads a mod gives a model through Fabric, lit and tinted as its renderer does when it draws them.
     *
     * @param quads  emits them all each time it is called
     * @param typeOf null for a quad that is not drawn
     */
    private void submitEmitted(PoseStack poseStack, Consumer<QuadEmitter> quads,
                               Function<QuadView, @Nullable RenderType> typeOf, int[] tintLayers, int lightCoords,
                               int overlayCoords) {
        Set<RenderType> types = new LinkedHashSet<>();
        quads.accept(Renderer.get().quadEmitter(quad -> types.add(typeOf.apply(quad))));
        types.removeIf(type -> type == null || isLeftOut(type));
        for (RenderType type : types) {
            submitWhole(poseStack, type, (pose, buffer) ->
                    quads.accept(Renderer.get().quadEmitter(quad -> {
                        if (typeOf.apply(quad) != type) return;

                        quad.minLightmap(quad.emissive() ? LightCoordsUtil.FULL_BRIGHT : lightCoords);
                        quad.multiplyColor(tint(tintLayers, quad.tintIndex()));
                        quad.buffer(overlayCoords, pose, buffer);
                    })));
        }
    }

    private static List<BakedQuad> quads(List<BlockStateModelPart> parts) {
        List<BakedQuad> quads = new ArrayList<>();
        for (BlockStateModelPart part : parts) {
            for (Direction face : FACES) quads.addAll(part.getQuads(face));
            quads.addAll(part.getQuads(null));
        }
        return quads;
    }

    private static int tint(int[] tintLayers, int index) {
        return index >= 0 && index < tintLayers.length ? tintLayers[index] : -1;
    }

    /** {@code collector} with its geometry drawn through {@code pipeline}, or itself where that cannot be. */
    static SubmitNodeCollector over(SubmitNodeCollector collector, GluePipeline pipeline, Conditions conditions,
                                    HeldGeometry held) {
        // The innermost: what another pipeline wrapped is drawn once, through this one.
        SubmitNodeCollector target = collector instanceof PipelineCollector wrapped ? wrapped.collector : collector;
        if (conditions.shadowPass()) return target;

        // The level asks a type that blends for pipelines a Glue type does not have.
        boolean levelWouldThrow = conditions.improvedTransparency() && pipeline.blends();
        if (target == conditions.levelCollector()) {
            boolean waits = conditions.shaderPack() || levelWouldThrow;
            return new PipelineCollector(pipeline, target, target, waits ? held : null);
        }

        boolean mayReachTheLevel = !(target instanceof SubmitNodeStorage);
        if (levelWouldThrow && mayReachTheLevel) return target;
        return new PipelineCollector(pipeline, target, target, null);
    }

    /**
     * What decides where the geometry goes.
     *
     * @param levelCollector the level's own, null before the first level is drawn
     */
    record Conditions(@Nullable SubmitNodeCollector levelCollector, boolean shaderPack, boolean shadowPass,
                 boolean improvedTransparency) {
    }
}
