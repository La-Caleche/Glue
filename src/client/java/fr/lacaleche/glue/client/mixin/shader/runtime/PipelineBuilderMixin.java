package fr.lacaleche.glue.client.mixin.shader.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.frontend.shaders.PipelineBuilder;
import fr.lacaleche.glue.client.shader.internal.CompileScope;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PipelineBuilder.class)
public class PipelineBuilderMixin {

    @WrapOperation(method = {"generateBackendCreateInfo", "compilePipeline"}, at = @At(value = "INVOKE",
            target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V", remap = false))
    private void glue$keepError(Logger logger, String pattern, Object first, Object second, Operation<Void> original) {
        if (!CompileScope.record(pattern, first, second)) original.call(logger, pattern, first, second);
    }
}
