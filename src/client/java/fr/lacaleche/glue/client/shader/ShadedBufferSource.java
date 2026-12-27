package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import fr.lacaleche.glue.client.shader.internal.NoopVertexConsumer;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws geometry through a {@link GluePipeline}, in render passes of its own; see {@link GluePipeline#wrap()} for
 * where and when. Geometry of the same {@link RenderType} is drawn together, the types in the order they were first
 * asked for.
 *
 * <p>Close it, with a try-with-resources block: {@link #close()} draws what is pending, so {@link #endBatch()} is
 * only for drawing in the middle.</p>
 * <pre>{@code
 * try (ShadedBufferSource source = pipeline.wrap()) {
 *     // source.getBuffer(...).addVertex(...)
 * }
 * }</pre>
 */
@Environment(EnvType.CLIENT)
public class ShadedBufferSource implements AutoCloseable {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/shader");
    private static final Set<String> REPORTED_TYPES = new HashSet<>();

    private final ShaderContext context = ShaderContext.get();
    private final GluePipeline pipeline;
    private final boolean isolated;
    private final StagedVertexBuffer buffer;
    private final List<Batch> batches = new ArrayList<>();
    /** The batch that later geometry of its type joins. */
    private final Map<RenderType, Batch> openBatches = new HashMap<>();

    private boolean closed;
    private boolean broken;

    /** @throws IllegalStateException as {@link GluePipeline#wrap()} */
    public ShadedBufferSource(GluePipeline pipeline) {
        this(pipeline, false);
    }

    /** @throws IllegalStateException as {@link GluePipeline#wrap()} */
    public ShadedBufferSource(GluePipeline pipeline, boolean isolated) {
        RenderSystem.assertOnRenderThread();
        context.requireTarget();
        this.pipeline = pipeline;
        this.isolated = isolated;
        this.buffer = context.batchBuffers().borrow();
    }

    /**
     * Where to write geometry of {@code renderType}, until the next call. A type of another pipeline is drawn
     * through this one with its texture; one without a texture is not drawn.
     */
    public VertexConsumer getBuffer(RenderType renderType) {
        RenderType shaded = shaded(renderType);
        if (shaded == null) return NoopVertexConsumer.INSTANCE;

        return RenderCompat.withDeclaredVertexFormats(() -> {
            Batch batch = shaded.canConsolidateConsecutiveGeometry()
                    ? openBatches.computeIfAbsent(shaded, this::append)
                    : append(shaded);
            return buffer.getVertexBuilder(batch.draw());
        });
    }

    /** Draws what was written since the last call, nothing if nothing was. */
    public void endBatch() {
        RenderSystem.assertOnRenderThread();
        if (batches.isEmpty()) return;

        // Until the flush returns: a throw leaves the buffer in the middle of a batch.
        broken = true;
        try {
            flush();
        } finally {
            batches.clear();
            openBatches.clear();
        }
        broken = false;
    }

    @Override
    public void close() {
        if (closed) return;

        closed = true;
        try {
            endBatch();
        } finally {
            if (broken) buffer.close();
            else context.batchBuffers().giveBack(buffer);
        }
    }

    private @Nullable RenderType shaded(RenderType renderType) {
        if (renderType.pipeline() == pipeline.getPipeline()) return renderType;

        RenderSetup.TextureBinding texture = renderType.state.textures.get(GluePipeline.TEXTURE_SAMPLER);
        if (texture != null) return pipeline.renderType(texture.location());

        if (REPORTED_TYPES.add(renderType.toString()))
            LOGGER.debug("[Glue] Not drawn through {}, for want of a texture: {}", pipeline.getName(), renderType);
        return null;
    }

    private Batch append(RenderType type) {
        boolean sorted = type.sortOnUpload() && type.primitiveTopology() == PrimitiveTopology.QUADS;
        VertexSorting sorting = sorted ? RenderSystem.getProjectionType().vertexSorting() : null;
        Batch batch = new Batch(type, buffer.appendDraw(type.format(), type.primitiveTopology(), sorting));
        batches.add(batch);
        return batch;
    }

    /** Everything that uploads comes before the pass: the game uploads nothing while one is open. */
    private void flush() {
        List<PreparedRenderType> prepared = new ArrayList<>(batches.size());
        for (Batch batch : batches) prepared.add(batch.type().prepare());
        buffer.upload();
        RenderPassDescriptor descriptor = context.passFor(isolated);

        // A shader pack would send the pass to its own targets, and draw it with its own programs.
        RenderCompat.withIrisBypass(() -> {
            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(descriptor)) {
                for (int index = 0; index < prepared.size(); index++) draw(pass, batches.get(index), prepared.get(index));
            }
        });
        buffer.endDraw();
    }

    private void draw(RenderPass pass, Batch batch, PreparedRenderType prepared) {
        StagedVertexBuffer.ExecuteInfo info = buffer.getExecuteInfo(batch.draw());
        if (info == null) return;

        RenderPassBinder binder = pipeline.binder(batch.type());
        if (binder == null) prepared.drawFromBuffer(info, pass);
        else drawBound(pass, prepared, info, binder);
    }

    /** {@link PreparedRenderType#drawFromBuffer}, with {@code binder} binding last and choosing the draws. */
    private static void drawBound(RenderPass pass, PreparedRenderType type, StagedVertexBuffer.ExecuteInfo info,
                                  RenderPassBinder binder) {
        pass.setPipeline(RenderSystem.getCompiledPipeline(type.pipeline()));
        if (type.scissorState().enabled())
            pass.enableScissor(type.scissorState().x(), type.scissorState().y(),
                    type.scissorState().width(), type.scissorState().height());
        RenderSystem.bindDefaultUniforms(pass);
        pass.setUniform("DynamicTransforms", type.dynamicTransforms());
        for (PreparedRenderType.Texture texture : type.textures())
            pass.setUniform(texture.name(), texture.textureView(), texture.sampler());
        pass.setVertexBuffer(0, info.vertexBuffer().slice());
        pass.setIndexBuffer(info.indexBuffer(), info.indexType());
        binder.bind(pass);
        binder.draw(pass, instances ->
                pass.drawIndexed(info.indexCount(), instances, info.firstIndex(), info.baseVertex(), 0));
    }

    private record Batch(RenderType type, StagedVertexBuffer.Draw draw) {
    }
}
