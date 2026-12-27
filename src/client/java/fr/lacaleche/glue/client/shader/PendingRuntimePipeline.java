package fr.lacaleche.glue.client.shader;

import fr.lacaleche.glue.client.shader.internal.RuntimeCompile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * A runtime pipeline {@link GluePipeline.Builder#buildRuntimeAsync} is compiling. Its GLSL is translated in the
 * background and {@link #poll()} never waits for that; the driver then compiles on the render thread, one pipeline
 * a frame, so those started together spread over frames. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class PendingRuntimePipeline {

    private final RuntimeCompile compile;
    private final Function<RuntimeCompile, RuntimePipelineResult> complete;
    private @Nullable RuntimePipelineResult result;

    PendingRuntimePipeline(RuntimeCompile compile, Function<RuntimeCompile, RuntimePipelineResult> complete) {
        this.compile = compile;
        this.complete = complete;
    }

    /**
     * What the compile made once it is done, the same result on every later call: a pipeline the caller then
     * {@linkplain GluePipeline#release() releases}, or the compiler's log. {@code null} until then.
     */
    public @Nullable RuntimePipelineResult poll() {
        if (result == null && compile.ready()) result = complete.apply(compile);
        return result;
    }

    /** Stops a compile not done yet and frees what it made; a result already polled stays the caller's. */
    public void cancel() {
        if (result == null) compile.cancel();
    }
}
