package fr.lacaleche.glue.client.shader.internal;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.StagedVertexBuffer;

import java.util.ArrayList;
import java.util.List;

/**
 * The vertex buffers wraps write into. Each open wrap borrows one of its own, and a returned one serves the next
 * wrap, in the same frame too: the game's buffer uploads each batch to GPU memory the frame has not used yet.
 * Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class BatchBuffers {

    /** Holds a typical small batch; a buffer keeps the size its largest batch gave it. */
    private static final int INITIAL_CAPACITY = 1536;

    private final List<StagedVertexBuffer> returned = new ArrayList<>();

    public StagedVertexBuffer borrow() {
        return returned.isEmpty() ? new StagedVertexBuffer(() -> "Glue wrap", INITIAL_CAPACITY) : returned.removeLast();
    }

    /** Takes back a buffer whose last batch was drawn. One left in the middle of a batch is closed instead. */
    public void giveBack(StagedVertexBuffer buffer) {
        returned.add(buffer);
    }

    /** Lets the GPU memory of this frame's batches be used again once the GPU has drawn them. */
    public void endFrame() {
        returned.forEach(StagedVertexBuffer::endFrame);
    }

    public void cleanup() {
        returned.forEach(StagedVertexBuffer::close);
        returned.clear();
    }
}
