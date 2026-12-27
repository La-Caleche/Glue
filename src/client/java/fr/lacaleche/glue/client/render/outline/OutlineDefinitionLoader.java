package fr.lacaleche.glue.client.render.outline;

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

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Loads {@code glue/outlines/<name>.json}, bakes each via
 * {@link OutlineDefinition#bake()} and pushes them into
 * {@link GlueClientRegistries#OUTLINE_RENDERERS}.
 */
@Environment(EnvType.CLIENT)
public class OutlineDefinitionLoader extends SimpleJsonResourceReloadListener<OutlineDefinition> {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/outline");

    private static OutlineDefinitionLoader instance;

    public OutlineDefinitionLoader() {
        super(OutlineDefinition.CODEC, FileToIdConverter.json("glue/outlines"));
        instance = this;
    }

    @Override
    protected void apply(Map<Identifier, OutlineDefinition> definitions,
                         ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        Map<Identifier, GlueOutlineRenderer> built = new LinkedHashMap<>();

        for (Map.Entry<Identifier, OutlineDefinition> entry : definitions.entrySet()) {
            Identifier id = entry.getKey();
            try {
                built.put(id, entry.getValue().bake());
            } catch (Exception e) {
                LOGGER.error("[Glue] Failed to bake outline renderer {}", id, e);
            }
        }

        GlueClientRegistries.OUTLINE_RENDERERS.reload(built);

        if (!built.isEmpty()) {
            LOGGER.info("[Glue] Outline loader: {} renderer(s) baked", built.size());
        }
    }

    public GlueOutlineRenderer get(Identifier id) {
        return GlueClientRegistries.OUTLINE_RENDERERS.get(id);
    }

    public Map<Identifier, GlueOutlineRenderer> getAll() {
        return GlueClientRegistries.OUTLINE_RENDERERS.getAll();
    }

    public static OutlineDefinitionLoader getInstance() {
        return instance;
    }
}
