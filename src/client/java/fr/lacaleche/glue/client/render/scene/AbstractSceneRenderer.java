package fr.lacaleche.glue.client.render.scene;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import fr.lacaleche.glue.Glue;
import fr.lacaleche.glue.client.shader.ShaderContext;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A scene drawn into a texture of its own, seen by its own camera. {@link #renderScene} draws it with
 * {@link #drawSubmits}, with wraps of a {@link fr.lacaleche.glue.client.shader.GluePipeline}, which land in
 * {@link #scenePass()}, or in render passes it opens itself.
 *
 * <p>The depth is the game's, reversed: 1 at the near plane, 0 at the far one, and cleared to 0. A pipeline
 * keeps what is nearer with {@code GREATER_THAN_OR_EQUAL}. Render thread only, with no render pass open.</p>
 */
public abstract class AbstractSceneRenderer {

    protected static final float NEAR_PLANE = 0.1f;
    protected static final float FAR_PLANE = 1000.0f;

    protected float[] clearColor = {0.1f, 0.1f, 0.15f, 1.0f};
    protected float fov = 60.0f;

    protected RenderTarget framebuffer = null;
    protected GpuBuffer projectionBuffer;
    /** What {@link #projectionBuffer} holds, or {@code null} once it holds nothing yet. */
    private Matrix4f uploadedProjection;
    /** Set only while {@link #renderScene} and {@link #renderGrid} run. */
    private RenderPassDescriptor scenePass;

    public float[] getClearColor() {
        return clearColor;
    }

    public void setClearColor(float[] clearColor) {
        if (clearColor.length < 3) {
            throw new IllegalArgumentException("clearColor must have at least 3 components (R, G, B)");
        }
        this.clearColor = clearColor;
    }

    public float getFov() {
        return fov;
    }

    public void setFov(float fov) {
        this.fov = fov;
    }

    public RenderTarget getFramebuffer() {
        return framebuffer;
    }

    /**
     * Draws the scene into its framebuffer, sized as asked, and returns the GL id of its colour texture, or -1 after
     * logging what failed.
     */
    public int renderToTexture(int width, int height, Minecraft client) {
        try {
            framebuffer = FramebufferHelper.resizeOrCreate(framebuffer, width, height);
            uploadProjection(createProjectionMatrix(width, height));

            if (!clearsInRenderPass()) {
                RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                        framebuffer.getColorTexture(), clearColorValue(), framebuffer.getDepthTexture(), 0.0);
            }
            draw(FramebufferHelper.passOver(() -> "Glue scene", framebuffer), client, () -> {
                renderScene(client, new PoseStack());
                renderGrid(new PoseStack());
            });

            return FramebufferHelper.getColorTextureId(framebuffer);

        } catch (Exception e) {
            Glue.LOGGER.error("Error rendering 3D scene", e);
            return -1;
        }
    }

    /**
     * Runs {@link #renderScene} with the scene's projection and model-view, drawing into {@code pass}, over targets
     * another owner keeps, such as a shared G-buffer, instead of a framebuffer of its own. A failure is logged.
     *
     * @param pass carries no clear value: {@link #drawSubmits} and each wrap open it again, and would erase what the
     *             one before drew
     */
    public void renderRedirected(RenderPassDescriptor pass, int width, int height, Minecraft client) {
        Objects.requireNonNull(pass, "pass");
        try {
            uploadProjection(createProjectionMatrix(width, height));
            draw(pass, client, () -> renderScene(client, new PoseStack()));
        } catch (Exception e) {
            Glue.LOGGER.error("Error rendering redirected scene", e);
        }
    }

    /** Runs {@code scene} with the scene's matrices and light, its submits and wraps landing in {@code pass}. */
    private void draw(RenderPassDescriptor pass, Minecraft client, Runnable scene) {
        PoseStack matrices = buildModelViewMatrix(buildViewMatrix(), getScale());
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(projectionBuffer.slice(), ProjectionType.PERSPECTIVE);
        RenderSystem.getModelViewStack().pushMatrix().mul(matrices.last().pose());
        client.gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
        scenePass = pass;
        try {
            ShaderContext.get().drawInto(pass, scene);
        } finally {
            scenePass = null;
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.restoreProjectionMatrix();
        }
    }

    /**
     * Where {@link #drawSubmits} and the scene's wraps draw: over {@link #framebuffer}, or the pass given to
     * {@link #renderRedirected}. For {@link #renderScene} and {@link #renderGrid}, and {@code null} outside them.
     */
    protected final RenderPassDescriptor scenePass() {
        return scenePass;
    }

    /**
     * Draws what {@code submits} submits, in one pass into {@link #scenePass()}: opaque geometry first, then
     * what blends, as in the world. For {@link #renderScene} and {@link #renderGrid}, which may call it several times.
     *
     * @throws IllegalStateException while the level is drawn, {@code RenderEvents.WORLD_COMPOSITED} included:
     *                               it borrows the game's feature renderer, which prepares one frame at a time
     */
    protected final void drawSubmits(Consumer<SubmitNodeCollector> submits) {
        SubmitNodeStorage storage = new SubmitNodeStorage();
        submits.accept(storage);
        try (FeatureRenderDispatcher.PreparedFrame frame = prepare(storage)) {
            if (frame.isEmpty()) return;

            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(scenePass)) {
                RenderSystem.bindDefaultUniforms(pass);
                FeatureRenderDispatcher.renderAllFeatures(pass, frame);
            }
        }
    }

    private static FeatureRenderDispatcher.PreparedFrame prepare(SubmitNodeStorage storage) {
        try {
            return Minecraft.getInstance().gameRenderer.featureRenderDispatcher().prepareFrame(storage);
        } catch (IllegalStateException e) {
            throw new IllegalStateException("The game could not prepare the scene. It prepares one frame at a time, so"
                    + " drawSubmits cannot run while the level is drawn, RenderEvents.WORLD_COMPOSITED included", e);
        }
    }

    /**
     * Writes {@code projection} into {@link #projectionBuffer} through the command encoder, as vanilla's
     * projection buffers do. A mapped buffer is mapped persistently and written unsynchronized, so a
     * renderer run several times a frame (one light's shadow faces after another) would overwrite the
     * projection the draws of its previous run are still reading on the GPU. A projection equal to the
     * one the buffer already holds is not written again, so a renderer run many times a frame with one
     * projection uploads it once.
     */
    private void uploadProjection(Matrix4f projection) {
        if (projectionBuffer == null || projectionBuffer.isClosed()) {
            projectionBuffer = RenderSystem.getDevice().createBuffer(() -> "SceneRenderer Projection",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, RenderSystem.PROJECTION_MATRIX_UBO_SIZE);
            uploadedProjection = null;
        }
        if (projection.equals(uploadedProjection)) return;
        uploadedProjection = new Matrix4f(projection);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, RenderSystem.PROJECTION_MATRIX_UBO_SIZE)
                    .putMat4f(projection).get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(projectionBuffer.slice(), data);
        }
    }

    protected abstract void renderScene(Minecraft client, PoseStack matrices);

    /**
     * Whether {@link #renderScene} clears {@link #framebuffer} itself, in the first render pass it opens,
     * to {@link #clearColorValue()} and depth 0, the far plane. {@link #renderToTexture} then skips its own clear, which
     * binds the framebuffer once more: a renderer run many times a frame, such as one shadow map per light
     * face, saves a render target switch per run. Such a {@code renderScene} opens that pass on every run,
     * even with nothing to draw, or the target keeps its last run's contents.
     */
    protected boolean clearsInRenderPass() {
        return false;
    }

    /** {@link #clearColor}, opaque: what the target clears to. */
    protected Vector4fc clearColorValue() {
        return new Vector4f(clearColor[0], clearColor[1], clearColor[2], 1.0f);
    }

    protected abstract Matrix4f buildViewMatrix();

    protected abstract float getScale();

    protected PoseStack buildModelViewMatrix(Matrix4f viewMatrix, float scale) {
        PoseStack matrices = new PoseStack();
        matrices.mulPose(viewMatrix);
        matrices.scale(scale, scale, scale);
        matrices.translate(-0.5f, -0.5f, -0.5f);
        return matrices;
    }

    /**
     * The scene's projection, its depth reversed as the game's: the planes are given to it the other way round.
     * An override does the same, or nothing of the scene passes the depth test.
     */
    protected Matrix4f createProjectionMatrix(int width, int height) {
        return new Matrix4f().setPerspective(
                (float) Math.toRadians(this.fov),
                (float) width / (float) height,
                FAR_PLANE,
                NEAR_PLANE,
                RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
    }

    protected void renderGrid(PoseStack matrices) {
        // no-op by default
    }

    public void cleanup() {
        if (framebuffer != null) {
            framebuffer.destroyBuffers();
            framebuffer = null;
        }
        if (projectionBuffer != null) {
            projectionBuffer.close();
            projectionBuffer = null;
        }
        uploadedProjection = null;
    }
}
