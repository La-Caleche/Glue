package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.lacaleche.glue.client.mixin.shader.pipeline.CompositeRenderTypeAccessor;
import fr.lacaleche.glue.client.mixin.shader.pipeline.CompositeStateAccessor;
import fr.lacaleche.glue.client.mixin.shader.pipeline.TextureStateShardAccessor;
import fr.lacaleche.glue.client.shader.internal.CaptureClass;
import fr.lacaleche.glue.client.shader.internal.NoopVertexConsumer;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.SequencedMap;

/**
 * A per-call {@link MultiBufferSource} that re-routes vertex data through a
 * {@link GluePipeline} and, when necessary, captures the result to an FBO
 * for blend-correct compositing.
 *
 * <p>Global render state (FBO pool, composite queue, capture flags) lives in
 * {@link ShaderContext#INSTANCE} — this class holds only per-call instance state.</p>
 *
 * <p>Owns native vertex buffers, so it must be closed. Use a try-with-resources
 * block; {@link #close()} ends any pending batch before freeing the buffers, so
 * no explicit {@link #endBatch()} call is needed:</p>
 * <pre>{@code
 * try (ShadedBufferSource source = pipeline.wrap()) {
 *     // draw calls...
 * } // close() flushes the batch, then frees the buffers
 * }</pre>
 * <p>{@link #endBatch()} may still be called explicitly to flush mid-stream. It is
 * a no-op when nothing was drawn since the last flush, so an explicit call followed
 * by {@code close()} does not flush twice. {@code close()} itself is idempotent.</p>
 */
@Environment(EnvType.CLIENT)
public class ShadedBufferSource implements MultiBufferSource, AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/shader");
    private static final int DEFAULT_BUFFER_SIZE = GlueConstants.DEFAULT_BUFFER_SIZE;

    private final GluePipeline pipeline;
    private final CaptureClass captureClass;
    private final SequencedMap<RenderType, ByteBufferBuilder> fixedBuffers = new LinkedHashMap<>();
    private final ByteBufferBuilder sharedBuffer = new ByteBufferBuilder(DEFAULT_BUFFER_SIZE);
    private final MultiBufferSource.BufferSource ownSource;
    private final boolean useIsolatedCapture;

    private boolean pending;
    private boolean closed;
    private boolean broken;

    public ShadedBufferSource(GluePipeline pipeline) {
        this(pipeline, false);
    }

    public ShadedBufferSource(GluePipeline pipeline, boolean isolatedCapture) {
        this.pipeline = pipeline;
        this.captureClass = pipeline.captureClass();
        this.useIsolatedCapture = isolatedCapture;
        this.ownSource = MultiBufferSource.immediateWithBuffers(fixedBuffers, sharedBuffer);
    }

    private static ResourceLocation extractTexture(RenderType renderType) {
        if (!(renderType instanceof RenderType.CompositeRenderType compositeType)) {
            return null;
        }
        try {
            RenderType.CompositeState state = ((CompositeRenderTypeAccessor) (Object) compositeType).glue$getState();
            RenderStateShard.EmptyTextureStateShard textureShard = ((CompositeStateAccessor) (Object) state).glue$getTextureState();
            Optional<ResourceLocation> texture = ((TextureStateShardAccessor) textureShard).glue$getCutoutTexture();
            return texture.orElse(null);
        } catch (Exception e) {
            LOGGER.debug("[Glue] Failed to extract texture from RenderType {}: {}", renderType.getClass().getSimpleName(), e.getMessage());
            return null;
        }
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderType) {
        if (pipeline.ownsRenderType(renderType)) {
            fixedBuffers.computeIfAbsent(renderType, pipeline::ownedBuffer);
            pending = true;
            return ownSource.getBuffer(renderType);
        }

        ResourceLocation texture = extractTexture(renderType);

        if (texture != null) {
            RenderType shadedType = pipeline.renderType(texture);
            fixedBuffers.computeIfAbsent(shadedType, rt -> new ByteBufferBuilder(DEFAULT_BUFFER_SIZE));
            pending = true;
            return ownSource.getBuffer(shadedType);
        }

        String typeName = renderType.getClass().getSimpleName();
        if (ShaderContext.get().getWarnedNoopTypes().add(typeName)) {
            LOGGER.debug("[Glue] ShadedBufferSource: dropping draw for unsupported RenderType '{}' ({})", renderType, typeName);
        }
        return NoopVertexConsumer.INSTANCE;
    }

    public void endBatch() {
        RenderSystem.assertOnRenderThread();
        if (!pending) return;

        pending = false;
        // Cleared only once the flush returns: a throw leaves the owned buffers mid-batch.
        broken = true;
        flush();
        broken = false;
    }

    private void flush() {
        if (ShaderContext.get().isCapturing()) {
            // A capture is already open around this wrap, such as a bloom source's: draw into it, since
            // captures do not nest.
            endBatchWithOwnProgram();
        } else if (useIsolatedCapture) {
            endBatchIsolated();
        } else if (!pipeline.writesDepth() && (pipeline.isAdditive() || RenderCompat.isIrisShaderEnabled())) {
            // Tested against the scene's own depth: overlapping sprites add up in any draw order, and under a pack
            // a copied depth would equal the scene's where nothing writes it, so the blit would drop the batch.
            captureOverSceneDepth();
        } else if (RenderCompat.isIrisShaderEnabled()) {
            // An additive capture keeps its own depth only, so it draws over what the copy would hide.
            captureWithPooledFbo(!pipeline.isAdditive(), true, "iris");
        } else if (pipeline.isAdditive()) {
            // Vanilla additive: DO copy depth so the sprite is properly
            // occluded by terrain during capture. The deferred blit later
            // discards near-black pixels and composites additively, after
            // entities and clouds have already rendered.
            captureWithPooledFbo(true, false, "vanilla-additive");
        } else {
            ownSource.endBatch();
        }
    }

    private void captureWithPooledFbo(boolean copyDepth, boolean withIrisBypass, String pathLabel) {
        ShaderContext ctx = ShaderContext.get();
        RenderTarget targetFbo = ctx.acquirePooledFbo();
        captureClass.clear(targetFbo);
        ctx.enqueueComposite(targetFbo, captureClass, true);

        ctx.setShouldCopyDepth(copyDepth);
        ctx.setDepthAlreadyCopied(false);
        ctx.setCapturing(true, FramebufferHelper.getFramebufferId(targetFbo));
        try {
            if (withIrisBypass) {
                RenderCompat.withIrisBypass(ownSource::endBatch);
            } else {
                ownSource.endBatch();
            }
        } finally {
            ctx.setCapturing(false, 0);
        }

        if (!ctx.isBlitPathLogged()) {
            ctx.markBlitPathLogged();
            LOGGER.info("[Glue-Path] {} capture using pooled FBO ({})", pathLabel, captureClass);
        }
    }

    private void captureOverSceneDepth() {
        ShaderContext ctx = ShaderContext.get();
        RenderTarget targetFbo = ctx.acquirePooledFbo();
        captureClass.clear(targetFbo);
        ctx.enqueueComposite(targetFbo, captureClass, false);

        ctx.setShouldCopyDepth(false);
        ctx.setCapturing(true, FramebufferHelper.getFramebufferId(targetFbo));
        ctx.captureOverSceneDepth(targetFbo);
        try {
            endBatchWithOwnProgram();
        } finally {
            ctx.setCapturing(false, 0);
        }
    }

    /** Ends the batch into a capture, which the pipeline's own program draws: a shaderpack's is bypassed. */
    private void endBatchWithOwnProgram() {
        if (RenderCompat.isIrisShaderEnabled()) {
            RenderCompat.withIrisBypass(ownSource::endBatch);
        } else {
            ownSource.endBatch();
        }
    }

    /**
     * Isolated capture: renders to a private FBO regardless of Iris state.
     * The captured result is accessible via {@link ShaderContext#getIsolatedTarget()}.
     */
    private void endBatchIsolated() {
        ShaderContext ctx = ShaderContext.get();
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getWidth();
        int h = mc.getWindow().getHeight();

        ctx.setIsolatedFbo(FramebufferHelper.resizeOrCreate(ctx.getIsolatedTarget(), w, h));
        FramebufferHelper.clear(ctx.getIsolatedTarget(), 0f, 0f, 0f, 0f);

        ctx.setIsolatedCapture(true);
        try {
            endBatchWithOwnProgram();
        } finally {
            ctx.setIsolatedCapture(false);
        }
    }

    @Override
    public void close() {
        if (closed) return;

        closed = true;
        try {
            endBatch();
        } finally {
            sharedBuffer.close();
            for (Map.Entry<RenderType, ByteBufferBuilder> entry : fixedBuffers.entrySet()) {
                // The pipeline keeps the buffers of the RenderTypes it owns across wraps.
                if (!pipeline.ownsRenderType(entry.getKey())) {
                    entry.getValue().close();
                } else if (broken) {
                    pipeline.dropOwnedBuffer(entry.getKey());
                }
            }
            fixedBuffers.clear();
        }
    }
}
