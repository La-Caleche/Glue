package fr.lacaleche.glue.client.shader.effect;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;
import net.minecraft.util.EasingType;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

/**
 * One of the game's post effects, shown for a number of ticks while its uniforms change. Played through
 * {@link PostEffects}, which compares effects by value. Keep one that has a {@code uniforms} lambda in a constant: two
 * lambdas are never equal, so one built again is another effect, that {@code stop} does not find.
 *
 * <pre>{@code
 * static final TimedPostEffect FADE = TimedPostEffect.builder(Identifier.parse("mymod:fade"))
 *         .duration(10)
 *         .curve(EasingType.OUT_QUAD)
 *         .uniforms("FadeConfig", (values, progress) -> values.putFloat(progress).putFloat(0.05f))
 *         .build();
 *
 * PostEffects.play(FADE);
 * }</pre>
 *
 * <p>One that only writes its progress can be a file, {@code assets/<namespace>/glue/timed_effects/<name>.json}. Only
 * {@code post_effect} is required, and a curve needs a block to act on:</p>
 *
 * <pre>{@code
 * {
 *   "post_effect": "mymod:fade",
 *   "duration": 10,
 *   "curve": "out_quad",
 *   "reversed": true,
 *   "uniform_block": "FadeConfig"
 * }
 * }</pre>
 *
 * @param postEffect   the game's effect, {@code assets/<namespace>/post_effect/<name>.json}
 * @param duration     in ticks
 * @param curve        turns the time elapsed, from 0 to 1, into the progress, which some curves take past 0 or 1
 * @param reversed     whether the curve is played backwards: {@code curve(1 - t)}, not {@code 1 - curve(t)}
 * @param uniformBlock the block to write in each pass that has it, one at least, or null to keep the values of the
 *                     effect's JSON
 * @param uniforms     fills that block, each frame
 */
@Environment(EnvType.CLIENT)
public record TimedPostEffect(Identifier postEffect, int duration, EasingType curve, boolean reversed,
                              @Nullable String uniformBlock, Uniforms uniforms) {

    private static final int DEFAULT_DURATION = 20;
    private static final Uniforms PROGRESS_ALONE = Std140Builder::putFloat;

    /** Reads the files. A file only has a block with the progress alone: other {@link #uniforms} are lost in one. */
    public static final Codec<TimedPostEffect> CODEC = RecordCodecBuilder.<TimedPostEffect>create(i -> i.group(
            Identifier.CODEC.fieldOf("post_effect").forGetter(TimedPostEffect::postEffect),
            ExtraCodecs.POSITIVE_INT.optionalFieldOf("duration", DEFAULT_DURATION).forGetter(TimedPostEffect::duration),
            EasingType.CODEC.optionalFieldOf("curve", EasingType.LINEAR).forGetter(TimedPostEffect::curve),
            Codec.BOOL.optionalFieldOf("reversed", false).forGetter(TimedPostEffect::reversed),
            Codec.STRING.optionalFieldOf("uniform_block").forGetter(effect -> Optional.ofNullable(effect.uniformBlock))
    ).apply(i, (postEffect, duration, curve, reversed, uniformBlock) -> new TimedPostEffect(postEffect, duration, curve,
            reversed, uniformBlock.orElse(null), PROGRESS_ALONE)));

    public TimedPostEffect {
        Objects.requireNonNull(postEffect, "postEffect");
        Objects.requireNonNull(curve, "curve");
        Objects.requireNonNull(uniforms, "uniforms");
        if (duration <= 0) throw new IllegalArgumentException("A timed effect lasts at least a tick, not " + duration);
        if (uniformBlock == null && (reversed || curve != EasingType.LINEAR)) {
            throw new IllegalArgumentException("A curve, or reversed, has nothing to act on without uniform_block, which"
                    + " is uniforms(...) in Java");
        }
    }

    public static Builder builder(Identifier postEffect) {
        return new Builder(postEffect);
    }

    /** What the curve gives this many ticks after the start. */
    public float progress(float ticks) {
        float elapsed = Mth.clamp(ticks / duration, 0, 1);
        return curve.apply(reversed ? 1 - elapsed : elapsed);
    }

    /** Fills a uniform block. */
    @FunctionalInterface
    public interface Uniforms {

        /**
         * Writes every value of the block, in the order of the effect's JSON. A block filled in part, or past its end,
         * is an error: the game logs it and leaves the effect out until the next resource reload.
         *
         * @param progress from the effect's curve. {@code in_back} or {@code out_elastic} take it under 0 or over 1: clamp
         *                 it if the shader cannot
         */
        void write(Std140Builder values, float progress);
    }

    public static final class Builder {

        private final Identifier postEffect;
        private int duration = DEFAULT_DURATION;
        private EasingType curve = EasingType.LINEAR;
        private boolean reversed;
        private @Nullable String uniformBlock;
        private Uniforms uniforms = PROGRESS_ALONE;

        private Builder(Identifier postEffect) {
            this.postEffect = postEffect;
        }

        /** In ticks, 20 by default. */
        public Builder duration(int ticks) {
            this.duration = ticks;
            return this;
        }

        /** Linear by default. */
        public Builder curve(EasingType curve) {
            this.curve = curve;
            return this;
        }

        /** Plays the curve backwards, {@code curve(1 - t)}: the linear one goes from 1 to 0. */
        public Builder reversed() {
            this.reversed = true;
            return this;
        }

        /** Writes the progress, alone in this block. */
        public Builder uniforms(String block) {
            return this.uniforms(block, PROGRESS_ALONE);
        }

        public Builder uniforms(String block, Uniforms uniforms) {
            this.uniformBlock = Objects.requireNonNull(block, "block");
            this.uniforms = uniforms;
            return this;
        }

        public TimedPostEffect build() {
            return new TimedPostEffect(postEffect, duration, curve, reversed, uniformBlock, uniforms);
        }
    }
}
