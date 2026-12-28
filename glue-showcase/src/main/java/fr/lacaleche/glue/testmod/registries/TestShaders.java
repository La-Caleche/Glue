package fr.lacaleche.glue.testmod.registries;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.registries.CoreShaderRegistry;
import fr.lacaleche.glue.testmod.TestmodClient;

/**
 * Demonstrates {@link CoreShaderRegistry#registerPipeline}: a {@link GluePipeline} (hologram) in the unified PIPELINES
 * registry. See the data-driven counterparts under {@code resources/assets/glue-test/glue/pipelines/}.
 */
public class TestShaders {

    public static final CoreShaderRegistry CORE = new CoreShaderRegistry(TestmodClient.MOD_ID, TestmodClient::id);

    // Java GluePipeline (in Glue PIPELINES registry, alongside JSON pipelines)
    public static final GluePipeline HOLOGRAM = CORE.registerPipeline("hologram",
            TestmodClient.id("core/entity"),
            TestmodClient.id("core/hologram"),
            builder -> builder
                    .blend(BlendFunction.TRANSLUCENT)
                    .irisProgram("ENTITIES_TRANSLUCENT")
    );

    public static void registerShaders() {
        TestmodClient.LOGGER.info("Registered showcase shader pipelines");
    }
}
