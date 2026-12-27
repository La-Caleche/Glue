package fr.lacaleche.glue.client.mixin.shader.runtime;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.backend.api.BackendRenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlPipelineRecompiler;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import fr.lacaleche.glue.client.shader.internal.CompileScope;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;

@Mixin(GlPipelineRecompiler.class)
public class GlPipelineRecompilerMixin {

    @WrapOperation(method = {"decompileShaders", "compileProgram"}, at = @At(value = "INVOKE",
            target = "Lorg/slf4j/Logger;error(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V", remap = false))
    private void glue$keepError(Logger logger, String pattern, Object first, Object second, Operation<Void> original) {
        if (!CompileScope.record(pattern, first, second)) original.call(logger, pattern, first, second);
    }

    @WrapOperation(method = "compileShader", at = @At(value = "INVOKE",
            target = "Lorg/slf4j/Logger;error(Ljava/lang/String;[Ljava/lang/Object;)V", remap = false))
    private void glue$keepDriverLog(Logger logger, String pattern, Object[] arguments, Operation<Void> original) {
        if (!CompileScope.record(pattern, arguments)) original.call(logger, pattern, arguments);
    }

    /** A cancelled compile still has to finish for the game to free it; the driver need not compile it for that. */
    @Inject(method = "compileProgram", at = @At("HEAD"), cancellable = true)
    private void glue$skipAbandoned(BackendRenderPipeline.CreateInfo createInfo,
                                    Map<BackendRenderPipeline.CreateInfo.Shader, String> decompiledShaders,
                                    CallbackInfoReturnable<GlProgram> cir) {
        if (CompileScope.isAbandoned()) cir.setReturnValue(null);
    }
}
