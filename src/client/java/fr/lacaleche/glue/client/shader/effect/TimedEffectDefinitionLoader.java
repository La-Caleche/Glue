package fr.lacaleche.glue.client.shader.effect;

import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Map;

/**
 * Loads {@code glue/post_effects/<name>.json} and pushes parsed
 * {@link TimedEffectDefinition}s into
 * {@link GlueClientRegistries#TIMED_EFFECT_DEFINITIONS}.
 * Must run after {@link PostChainDefinitionLoader}.
 */
@Environment(EnvType.CLIENT)
public class TimedEffectDefinitionLoader extends SimpleJsonResourceReloadListener<TimedEffectDefinition> {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/shader");

    private static TimedEffectDefinitionLoader instance;

    public TimedEffectDefinitionLoader() {
        super(TimedEffectDefinition.CODEC, FileToIdConverter.json("glue/post_effects"));
        instance = this;
    }

    @Override
    protected void apply(Map<Identifier, TimedEffectDefinition> definitions,
                         ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        for (Map.Entry<Identifier, TimedEffectDefinition> entry : definitions.entrySet()) {
            if (!GlueClientRegistries.POST_CHAINS.containsKey(entry.getValue().postChain())) {
                LOGGER.warn("[Glue] Timed effect '{}' references unknown post chain '{}'",
                        entry.getKey(), entry.getValue().postChain());
            }
        }

        GlueClientRegistries.TIMED_EFFECT_DEFINITIONS.reload(definitions);

        if (!definitions.isEmpty()) {
            LOGGER.info("[Glue] Timed effect loader: {} definition(s) loaded", definitions.size());
        }
    }

    public TimedEffectDefinition get(Identifier id) {
        return GlueClientRegistries.TIMED_EFFECT_DEFINITIONS.get(id);
    }

    public Map<Identifier, TimedEffectDefinition> getAll() {
        return GlueClientRegistries.TIMED_EFFECT_DEFINITIONS.getAll();
    }

    public static TimedEffectDefinitionLoader getInstance() {
        return instance;
    }
}
