package fr.lacaleche.glue.testmod.render;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.bloom.Bloom;
import fr.lacaleche.glue.testmod.TestmodClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

/**
 * Resolves the additive sprite pipeline: data-driven with a Java fallback.
 *
 * <p>{@link #getPipeline()} looks up {@code glue-test:additive_sprite} in the unified
 * {@link GlueClientRegistries#PIPELINES} registry, registering the Java-built twin of
 * {@code glue/pipelines/additive_sprite.json} on a miss; the JSON definition overrides
 * it whenever the loader has it. {@link #init()} performs the first resolution during
 * mod init, before resources load, so the fallback is built eagerly.</p>
 *
 * <p>{@link #glowPipeline()} is the same pipeline for {@link Bloom#capture}, whose texture has a format of its own.
 * It stays out of the registry, whose pipelines the Shader Test Block draws onto the world.</p>
 */
@Environment(EnvType.CLIENT)
public final class AdditiveSpriteRenderer {

    private static final Identifier PIPELINE_ID = TestmodClient.id("additive_sprite");
    private static final GluePipeline GLOW =
            builder(TestmodClient.id("additive_sprite_glow")).colorFormats(Bloom.FORMAT).build();

    private AdditiveSpriteRenderer() {
    }

    /** Returns the additive sprite pipeline: the JSON definition once loaded, the Java fallback before. */
    public static GluePipeline getPipeline() {
        return GlueClientRegistries.PIPELINES.getOrRegister(PIPELINE_ID, () -> builder(PIPELINE_ID).build());
    }

    /** What draws the sprites inside {@link Bloom#capture}, and nowhere else. */
    public static GluePipeline glowPipeline() {
        return GLOW;
    }

    /** Registers the fallback eagerly so the first rendered frame does not pay the pipeline build. */
    public static void init() {
        getPipeline();
    }

    /** Mirrors {@code glue/pipelines/additive_sprite.json} field for field — keep the two in sync. */
    private static GluePipeline.Builder builder(Identifier location) {
        return GluePipeline.builder(
                        location,
                        TestmodClient.id("core/additive_sprite"),
                        TestmodClient.id("core/additive_sprite"))
                .blend(BlendFunction.ADDITIVE)
                .alphaCutout(0.1f)
                .cull(false)
                .depthWrite(false)
                .samplers("Sampler0")
                .category(GluePipeline.PipelineCategory.ENTITY)
                .irisProgram("EMISSIVE_ENTITIES");
    }
}
