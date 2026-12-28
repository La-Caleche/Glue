package fr.lacaleche.glue.client.shader.effect;

import fr.lacaleche.glue.client.registries.GlueClientRegistries;
import fr.lacaleche.glue.client.shader.effect.internal.ActivePostEffects;
import fr.lacaleche.glue.client.shader.effect.internal.TimedPostEffectLoader;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;

/**
 * The full-screen effects this client shows by itself, beside those the server gives the player with
 * {@code /posteffect}. They join the game's list after the player's: the game draws each once, over everything but the
 * interface.
 *
 * <p>Two kinds of id come here:</p>
 * <ul>
 *   <li>a <b>post effect</b> is the game's, {@code assets/<namespace>/post_effect/<name>.json}. {@link #add} keeps it
 *       on until {@link #remove};</li>
 *   <li>a <b>timed effect</b> is Glue's, {@code assets/<namespace>/glue/timed_effects/<name>.json} or
 *       {@link fr.lacaleche.glue.registries.TimedEffectRegistry}, the file first when both have the id. It names a
 *       post effect, that {@link #play} shows for a number of ticks.</li>
 * </ul>
 *
 * <p>There is one list, shared by every mod: an effect two mods added goes for both with one {@code remove}.</p>
 *
 * <p>An effect that does not exist, that reads another target than {@code minecraft:main} and its own, or that throws
 * as it is drawn, is logged once and left out until the next resource reload. One whose shader does not compile is
 * graver: the game takes it for a broken resource pack, and removes the player's packs or goes back to the title
 * screen.</p>
 *
 * <p>Client thread.</p>
 */
@Environment(EnvType.CLIENT)
public final class PostEffects {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/post");
    private static final ActivePostEffects ACTIVE = ActivePostEffects.INSTANCE;

    private PostEffects() {
    }

    /**
     * Shows a post effect until {@link #remove}, through resource reloads and from one world to the next.
     *
     * @param postEffect the id of a post effect of the game, not of a timed effect
     * @return false if it was already added
     */
    public static boolean add(Identifier postEffect) {
        return ACTIVE.add(Objects.requireNonNull(postEffect, "postEffect"));
    }

    /**
     * Takes back an {@link #add}. The effect still shows while a timed one plays it, or while the server gives it to
     * the player.
     *
     * @return false if it was not added
     */
    public static boolean remove(Identifier postEffect) {
        return ACTIVE.remove(postEffect);
    }

    /** Whether {@link #add} keeps this post effect on. */
    public static boolean contains(Identifier postEffect) {
        return ACTIVE.contains(postEffect);
    }

    /**
     * Starts a timed effect, or starts it over if it plays. When several play on one post effect, the last started
     * sets the uniforms, then the one before it once that one ends. A resource reload ends every timed effect.
     */
    public static void play(TimedPostEffect effect) {
        ACTIVE.play(Objects.requireNonNull(effect, "effect"));
    }

    /**
     * Ends a timed effect now. Nothing happens if it does not play. Called from an event of the frame, it leaves the
     * post effect on until the end of that frame, with the values of its JSON: a tick is the place for it.
     */
    public static void stop(TimedPostEffect effect) {
        ACTIVE.stop(effect);
    }

    public static boolean isPlaying(TimedPostEffect effect) {
        return ACTIVE.isPlaying(effect);
    }

    /**
     * Starts a timed effect by its id, or starts it over. An unknown one is logged, and nothing plays.
     *
     * @param timedEffect the id of a timed effect, not of the post effect it names
     */
    public static void play(Identifier timedEffect) {
        TimedPostEffect effect = GlueClientRegistries.TIMED_POST_EFFECTS.get(timedEffect);
        if (effect == null) {
            LOGGER.warn("[Glue] Unknown timed effect {}: no file {}, and none registered from Java", timedEffect,
                    TimedPostEffectLoader.FILES.idToFile(timedEffect));
            return;
        }

        play(effect);
    }

    /** Ends a timed effect now, by its id. Nothing happens if it does not play. */
    public static void stop(Identifier timedEffect) {
        TimedPostEffect effect = GlueClientRegistries.TIMED_POST_EFFECTS.get(timedEffect);
        if (effect != null) stop(effect);
    }

    /** Whether the timed effect with this id plays. */
    public static boolean isPlaying(Identifier timedEffect) {
        TimedPostEffect effect = GlueClientRegistries.TIMED_POST_EFFECTS.get(timedEffect);
        return effect != null && isPlaying(effect);
    }
}
