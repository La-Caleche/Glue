package fr.lacaleche.glue.client.shader.effect.internal;

import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import fr.lacaleche.glue.client.shader.effect.TimedPostEffect;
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

/** Loads {@code glue/timed_effects/<name>.json} into {@link GlueClientRegistries#TIMED_POST_EFFECTS}. */
@Environment(EnvType.CLIENT)
public final class TimedPostEffectLoader extends SimpleJsonResourceReloadListener<TimedPostEffect> {

    public static final FileToIdConverter FILES = FileToIdConverter.json("glue/timed_effects");

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/post");

    public TimedPostEffectLoader() {
        super(TimedPostEffect.CODEC, FILES);
    }

    @Override
    protected void apply(Map<Identifier, TimedPostEffect> effects, ResourceManager resourceManager,
                         ProfilerFiller profiler) {
        // One that plays may have changed or gone, and could then no longer be stopped by its id.
        ActivePostEffects.INSTANCE.stopTimed();
        GlueClientRegistries.TIMED_POST_EFFECTS.reload(effects);
        if (!effects.isEmpty()) LOGGER.info("[Glue] {} timed effect(s) loaded", effects.size());
    }
}
