package fr.lacaleche.glue.client.shader.effect;

import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import fr.lacaleche.glue.client.shader.PostShaderHandle;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads {@code glue/post_chains/<name>.json} and pushes baked
 * {@link PostShaderHandle}s into {@link GlueClientRegistries#POST_CHAINS}.
 * Must run before {@link TimedEffectDefinitionLoader}.
 */
@Environment(EnvType.CLIENT)
public class PostChainDefinitionLoader extends SimpleJsonResourceReloadListener<PostChainDefinition> {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/shader");

    public PostChainDefinitionLoader() {
        super(PostChainDefinition.CODEC, FileToIdConverter.json("glue/post_chains"));
    }

    @Override
    protected void apply(Map<Identifier, PostChainDefinition> definitions,
                         ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<Identifier, PostShaderHandle> built = new LinkedHashMap<>();

        for (Map.Entry<Identifier, PostChainDefinition> entry : definitions.entrySet()) {
            Identifier id = entry.getKey();
            try {
                built.put(id, entry.getValue().bake(id));
            } catch (Exception e) {
                LOGGER.error("[Glue] Failed to bake post chain {}", id, e);
            }
        }

        GlueClientRegistries.POST_CHAINS.reload(built);

        if (!built.isEmpty()) {
            LOGGER.info("[Glue] Post chain loader: {} handle(s) loaded", built.size());
        }
    }
}
