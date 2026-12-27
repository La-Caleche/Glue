package fr.lacaleche.glue.client.shader;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * What {@link GluePipeline.Builder#buildRuntime} or a {@link PendingRuntimePipeline} produced: a pipeline ready
 * to draw, or the compiler's log when the sources did not make one.
 */
@Environment(EnvType.CLIENT)
public sealed interface RuntimePipelineResult {

    record Compiled(GluePipeline pipeline) implements RuntimePipelineResult {
    }

    /**
     * @param log what the game's shader compiler, then the driver, said of the stages that failed
     */
    record Failed(String log) implements RuntimePipelineResult {
    }
}
