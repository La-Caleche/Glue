package fr.lacaleche.glue.client.shader.effect;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import net.minecraft.util.EasingType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimedPostEffectTest {

    private static final Identifier TINT = Identifier.parse("test:tint");

    @Test
    void progressRunsFromZeroToOneAndStaysThere() {
        TimedPostEffect effect = TimedPostEffect.builder(TINT).duration(10).build();

        assertEquals(0, effect.progress(0));
        assertEquals(0.25f, effect.progress(2.5f));
        assertEquals(1, effect.progress(10.5f));
    }

    @Test
    void reversedPlaysTheCurveBackwardsAndDoesNotFlipIt() {
        TimedPostEffect effect = TimedPostEffect.builder(TINT).duration(10).curve(EasingType.IN_QUAD).reversed()
                .uniforms("TintConfig").build();

        assertEquals(1, effect.progress(0));
        assertEquals(0.0625f, effect.progress(7.5f));
        assertEquals(0, effect.progress(10));
    }

    @Test
    void aCurveMayOvershoot() {
        TimedPostEffect effect = TimedPostEffect.builder(TINT).duration(10).curve(EasingType.IN_BACK)
                .uniforms("TintConfig").build();

        assertTrue(effect.progress(3) < 0);
    }

    @Test
    void anEffectLastsAtLeastATick() {
        TimedPostEffect.Builder builder = TimedPostEffect.builder(TINT).duration(0);

        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void aFileNeedsOnlyThePostEffect() {
        TimedPostEffect effect = parse("{'post_effect': 'test:tint'}").getOrThrow();

        assertEquals(TINT, effect.postEffect());
        assertEquals(20, effect.duration());
        assertSame(EasingType.LINEAR, effect.curve());
        assertNull(effect.uniformBlock());
    }

    @Test
    void aFileSetsTheDurationTheCurveAndTheBlock() {
        TimedPostEffect effect = parse("{'post_effect': 'test:tint', 'duration': 8, 'curve': 'out_quad',"
                + " 'reversed': true, 'uniform_block': 'TintConfig'}").getOrThrow();

        assertEquals(8, effect.duration());
        assertSame(EasingType.OUT_QUAD, effect.curve());
        assertTrue(effect.reversed());
        assertEquals("TintConfig", effect.uniformBlock());
    }

    @Test
    void aFileWithoutPostEffectOrWithAZeroDurationIsRefused() {
        assertTrue(parse("{'duration': 8}").isError());
        assertTrue(parse("{'post_effect': 'test:tint', 'duration': 0}").isError());
    }

    @Test
    void aCurveWithoutBlockIsRefusedWithTheReason() {
        for (String shape : new String[] {"'curve': 'out_quad'", "'reversed': true"}) {
            // The game logs this exception with the file, and goes on with the others.
            String reason = assertThrows(IllegalArgumentException.class,
                    () -> parse("{'post_effect': 'test:tint', " + shape + "}")).getMessage();
            assertTrue(reason.contains("uniform_block"), reason);
        }
        TimedPostEffect.Builder builder = TimedPostEffect.builder(TINT).reversed();
        assertThrows(IllegalArgumentException.class, builder::build);
    }

    @Test
    void whatIsRequiredIsCheckedBeforeItPlays() {
        TimedPostEffect.Builder withoutPostEffect = TimedPostEffect.builder(null);
        TimedPostEffect.Builder withoutUniforms = TimedPostEffect.builder(TINT).uniforms("TintConfig", null);

        assertThrows(NullPointerException.class, withoutPostEffect::build);
        assertThrows(NullPointerException.class, withoutUniforms::build);
    }

    private static DataResult<TimedPostEffect> parse(String json) {
        return TimedPostEffect.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json));
    }
}
