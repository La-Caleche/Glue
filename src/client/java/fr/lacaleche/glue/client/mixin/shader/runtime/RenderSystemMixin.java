package fr.lacaleche.glue.client.mixin.shader.runtime;

import com.mojang.blaze3d.pipeline.PipelineCache;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import fr.lacaleche.glue.client.shader.internal.RuntimePipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RenderSystem.class)
public class RenderSystemMixin {

    /** The game's cache would compile a runtime pipeline from resources that do not exist, at every draw. */
    @Inject(method = "getCompiledPipelineNullable", at = @At("HEAD"), cancellable = true)
    private static void glue$runtimePipeline(RenderPipeline pipeline, CallbackInfoReturnable<CompiledRenderPipeline> cir) {
        CompiledRenderPipeline compiled = RuntimePipelines.compiled(pipeline);
        if (compiled != null) cir.setReturnValue(compiled);
    }

    /** A resource reload ends here, with the new pipelines in place. */
    @Inject(method = "setCurrentPipelineCache", at = @At("TAIL"))
    private static void glue$recompileRuntimePipelines(PipelineCache pipelineCache, CallbackInfoReturnable<PipelineCache> cir) {
        RuntimePipelines.recompileAll();
    }

    @Inject(method = "shutdownRenderer", at = @At("HEAD"))
    private static void glue$closeRuntimePipelines(CallbackInfo ci) {
        RuntimePipelines.shutdown();
    }
}
