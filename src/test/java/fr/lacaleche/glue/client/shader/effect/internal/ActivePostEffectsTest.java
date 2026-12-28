package fr.lacaleche.glue.client.shader.effect.internal;

import fr.lacaleche.glue.client.shader.effect.TimedPostEffect;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ActivePostEffectsTest {

    private static final Identifier BLUR = Identifier.parse("test:blur");
    private static final Identifier TINT = Identifier.parse("test:tint");
    private static final Identifier PLAYER = Identifier.parse("test:player");

    private final ActivePostEffects effects = new ActivePostEffects();

    @Test
    void anAddedEffectStaysUntilRemoved() {
        assertTrue(effects.add(BLUR));
        assertFalse(effects.add(BLUR));
        this.tick(100);
        assertTrue(effects.contains(BLUR));
        assertEquals(List.of(BLUR), this.requestedWith());

        assertTrue(effects.remove(BLUR));
        assertFalse(effects.remove(BLUR));
        assertEquals(List.of(), this.requestedWith());
    }

    @Test
    void theyComeAfterTheGamesOwnEachOnce() {
        effects.add(BLUR);
        effects.add(PLAYER);
        effects.play(tint(5));
        effects.play(tint(8));

        assertEquals(List.of(PLAYER, BLUR, TINT), this.requestedWith(PLAYER));
    }

    @Test
    void aTimedEffectEndsByItself() {
        TimedPostEffect effect = tint(3);
        effects.play(effect);
        this.tick(2);
        assertTrue(effects.isPlaying(effect));
        assertEquals(List.of(TINT), this.requestedWith());

        this.tick(1);
        assertFalse(effects.isPlaying(effect));
        assertEquals(List.of(), this.requestedWith());
    }

    @Test
    void playedAgainItStartsOver() {
        TimedPostEffect effect = tint(3);
        effects.play(effect);
        this.tick(2);
        effects.play(effect);
        this.tick(2);

        assertTrue(effects.isPlaying(effect));
    }

    @Test
    void theLastPlayedWritesItsValuesThenTheOtherAgain() {
        TimedPostEffect longer = tint(10);
        TimedPostEffect shorter = tint(3);
        effects.play(shorter);
        effects.play(longer);
        effects.play(shorter);
        assertSame(shorter, effects.lastPlayed(TINT));

        this.tick(3);
        assertSame(longer, effects.lastPlayed(TINT));
        assertNull(effects.lastPlayed(BLUR));
    }

    @Test
    void anAddedEffectWritesNothingAndOutlivesATimedOne() {
        effects.add(TINT);
        TimedPostEffect effect = tint(3);
        effects.play(effect);
        assertSame(effect, effects.lastPlayed(TINT));

        effects.stop(effect);
        assertNull(effects.lastPlayed(TINT));
        assertEquals(List.of(TINT), this.requestedWith());
    }

    @Test
    void aReloadEndsTheTimedOnesAlone() {
        effects.add(BLUR);
        effects.play(tint(3));
        effects.stopTimed();

        assertEquals(List.of(BLUR), this.requestedWith());
    }

    private void tick(int ticks) {
        for (int i = 0; i < ticks; i++) {
            effects.tick();
        }
    }

    private List<Identifier> requestedWith(Identifier... byTheGame) {
        List<Identifier> requested = new ArrayList<>(List.of(byTheGame));
        effects.appendTo(requested);
        return requested;
    }

    private static TimedPostEffect tint(int duration) {
        return TimedPostEffect.builder(TINT).duration(duration).build();
    }
}
