package fr.lacaleche.glue.client.shader.effect.internal;

import fr.lacaleche.glue.client.shader.effect.TimedPostEffect;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.SequencedMap;
import java.util.Set;

/** What {@link fr.lacaleche.glue.client.shader.effect.PostEffects} shows now. Glue draws none of it: the game does. */
@Environment(EnvType.CLIENT)
public final class ActivePostEffects {

    public static final ActivePostEffects INSTANCE = new ActivePostEffects();

    private final Set<Identifier> added = new LinkedHashSet<>();
    /** The timed effects that play, the last started at the end. */
    private final SequencedMap<TimedPostEffect, Integer> ticksPlayed = new LinkedHashMap<>();

    ActivePostEffects() {
    }

    public boolean add(Identifier postEffect) {
        return added.add(postEffect);
    }

    public boolean remove(Identifier postEffect) {
        return added.remove(postEffect);
    }

    public boolean contains(Identifier postEffect) {
        return added.contains(postEffect);
    }

    public void play(TimedPostEffect effect) {
        ticksPlayed.putLast(effect, 0);
    }

    public void stop(TimedPostEffect effect) {
        ticksPlayed.remove(effect);
    }

    public void stopTimed() {
        ticksPlayed.clear();
    }

    public boolean isPlaying(TimedPostEffect effect) {
        return ticksPlayed.containsKey(effect);
    }

    public void tick() {
        ticksPlayed.replaceAll((effect, ticks) -> ticks + 1);
        ticksPlayed.entrySet().removeIf(playing -> playing.getValue() >= playing.getKey().duration());
    }

    /** Adds what Glue shows to the post effects the game draws this frame, without repeating one. */
    public void appendTo(List<Identifier> requested) {
        for (Identifier postEffect : added) {
            if (!requested.contains(postEffect)) requested.add(postEffect);
        }
        for (TimedPostEffect effect : ticksPlayed.keySet()) {
            if (!requested.contains(effect.postEffect())) requested.add(effect.postEffect());
        }
    }

    /** Runs the game's drawing of a post effect with the uniforms of the last timed effect started on it, if any. */
    public void withTimedUniforms(PostChain chain, Runnable drawing) {
        TimedPostEffect effect = this.lastPlayed(chain.id());
        if (effect == null || effect.uniformBlock() == null) {
            drawing.run();
            return;
        }

        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float progress = effect.progress(ticksPlayed.get(effect) + partialTick);
        UniformOverride.during(chain, effect.uniformBlock(), values -> effect.uniforms().write(values, progress),
                drawing);
    }

    @Nullable TimedPostEffect lastPlayed(Identifier postEffect) {
        for (TimedPostEffect effect : ticksPlayed.sequencedKeySet().reversed()) {
            if (effect.postEffect().equals(postEffect)) return effect;
        }
        return null;
    }
}
