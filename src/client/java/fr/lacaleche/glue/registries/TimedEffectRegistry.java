package fr.lacaleche.glue.registries;

import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import fr.lacaleche.glue.client.shader.effect.TimedPostEffect;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

import java.util.function.Function;

@Environment(EnvType.CLIENT)
public class TimedEffectRegistry extends GlueRegistry {

    public TimedEffectRegistry(String modId) {
        super(modId);
    }

    public TimedEffectRegistry(String modId, Function<String, Identifier> idFunction) {
        super(modId, idFunction);
    }

    public TimedPostEffect register(String name, TimedPostEffect effect) {
        return GlueClientRegistries.TIMED_POST_EFFECTS.register(this.id(name), effect);
    }
}
