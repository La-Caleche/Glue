package fr.lacaleche.glue.client.render.gizmo;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The gizmos drawn in the world, after everything else, at the targets' positions. Where blocks hide a
 * gizmo, it shows dimmed through them; under an Iris shader pack it is drawn over everything instead. Client
 * thread only.
 */
public final class WorldGizmos {

    /** Last of {@link RenderEvents#WORLD_COMPOSITED}, over what other listeners draw into the world. */
    private static final Identifier PHASE = Identifier.fromNamespaceAndPath("glue", "gizmos");
    private static final float HIDDEN_ALPHA = 0.3F;
    static final RenderPipeline HIDDEN_PIPELINE = pipeline("hidden", CompareOp.ALWAYS_PASS);
    /** The depth is reversed: what is nearer has the greater one. */
    static final RenderPipeline VISIBLE_PIPELINE = pipeline("visible", CompareOp.GREATER_THAN_OR_EQUAL);
    private static final RenderType HIDDEN = type("hidden", HIDDEN_PIPELINE);
    private static final RenderType VISIBLE = type("visible", VISIBLE_PIPELINE);
    private static final List<Gizmo> SHOWN = new ArrayList<>();
    private static boolean registered;
    private static @Nullable StagedVertexBuffer vertices;

    private WorldGizmos() {
    }

    /** Draws a gizmo in the world until it is hidden. Showing it twice draws it once. */
    public static void show(Gizmo gizmo) {
        if (!registered) {
            RenderEvents.WORLD_COMPOSITED.addPhaseOrdering(Event.DEFAULT_PHASE, PHASE);
            RenderEvents.WORLD_COMPOSITED.register(PHASE, WorldGizmos::render);
            registered = true;
        }
        if (!SHOWN.contains(gizmo)) SHOWN.add(gizmo);
    }

    public static void hide(Gizmo gizmo) {
        SHOWN.remove(gizmo);
    }

    public static boolean isShown(Gizmo gizmo) {
        return SHOWN.contains(gizmo);
    }

    /** Frees the GPU buffers. Called by Glue as the game stops. */
    @ApiStatus.Internal
    public static void cleanup() {
        if (vertices != null) vertices.close();
        vertices = null;
    }

    /** Draws with the model-view and the projection of the level, which are still set. */
    private static void render() {
        if (SHOWN.isEmpty()) return;

        GizmoView view = GizmoView.world();
        if (view == null) return;

        List<GizmoMesh> meshes = new ArrayList<>();
        for (Gizmo gizmo : SHOWN) {
            GizmoMesh mesh = gizmo.mesh(view);
            if (mesh != null && mesh.size() > 0) meshes.add(mesh);
        }
        if (!meshes.isEmpty()) RenderCompat.withIrisBypass(() -> draw(meshes));
    }

    private static void draw(List<GizmoMesh> meshes) {
        if (vertices == null) vertices = new StagedVertexBuffer(() -> "Glue gizmos", 262144);

        PreparedRenderType hidden = HIDDEN.prepare();
        PreparedRenderType visible = VISIBLE.prepare();
        boolean overEverything = RenderCompat.isIrisShaderEnabled();
        List<Layer> layers = new ArrayList<>();
        for (GizmoMesh mesh : meshes) {
            int[] order = mesh.backToFront();
            layers.add(layer(hidden, mesh, order, overEverything ? 1.0F : HIDDEN_ALPHA));
            if (!overEverything) layers.add(layer(visible, mesh, order, 1.0F));
        }
        vertices.upload();

        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(FramebufferHelper.passOver(() -> "Glue gizmos", main))) {
            for (Layer layer : layers) {
                StagedVertexBuffer.ExecuteInfo info = vertices.getExecuteInfo(layer.draw());
                if (info != null) layer.type().drawFromBuffer(info, pass);
            }
        }
        vertices.endFrame();
    }

    private static Layer layer(PreparedRenderType type, GizmoMesh mesh, int[] order, float alpha) {
        StagedVertexBuffer.Draw draw = vertices.appendDraw(DefaultVertexFormat.POSITION_COLOR, PrimitiveTopology.TRIANGLES);
        mesh.emit(vertices.getVertexBuilder(draw), order, alpha);
        return new Layer(type, draw);
    }

    private static RenderPipeline pipeline(String name, CompareOp depthTest) {
        RenderPipeline pipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                .withLocation(Identifier.fromNamespaceAndPath("glue", "pipeline/gizmo_world_" + name))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withCull(false)
                .withDepthStencilState(new DepthStencilState(depthTest, false))
                .build());
        RenderCompat.assignIrisProgram(pipeline, "BASIC");
        return pipeline;
    }

    private static RenderType type(String name, RenderPipeline pipeline) {
        return RenderType.create("glue_gizmo_" + name, RenderSetup.builder(pipeline).createRenderSetup());
    }

    /** One gizmo's triangles drawn one way. */
    private record Layer(PreparedRenderType type, StagedVertexBuffer.Draw draw) {
    }
}
