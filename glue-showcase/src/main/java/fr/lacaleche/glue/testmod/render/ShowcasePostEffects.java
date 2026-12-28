package fr.lacaleche.glue.testmod.render;

import fr.lacaleche.glue.client.shader.effect.PostEffects;
import fr.lacaleche.glue.client.shader.effect.TimedPostEffect;
import fr.lacaleche.glue.registries.TimedEffectRegistry;
import fr.lacaleche.glue.testmod.TestmodClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;

/** The showcase's full-screen effects. The commands, the menu and the tests show them through {@link PostEffects}. */
@Environment(EnvType.CLIENT)
public final class ShowcasePostEffects {

    /** Post effects of the game, switched on and off. */
    public static final Identifier BLUR = TestmodClient.id("blur");
    public static final Identifier GRAYSCALE = TestmodClient.id("grayscale");

    /** Timed effects that are files, in {@code glue/timed_effects/}. */
    public static final Identifier DEPARTURE_VORTEX = TestmodClient.id("departure_vortex");
    public static final Identifier DENIAL_PULSE = TestmodClient.id("denial_pulse");

    /** Writes its progress alone, as a file does. */
    public static final TimedPostEffect CHROMATIC = TimedPostEffect.builder(TestmodClient.id("chromatic_aberration"))
            .duration(15)
            .reversed()
            .uniforms("ChromaticConfig")
            .build();

    /** In ticks: the cracks stay, then fade. The flash is over while they stay. */
    private static final int SHATTERED_STAY = 19;
    private static final int SHATTERED_FADE = 40;
    private static final int SHATTERED_FLASH = 4;
    private static final int SHATTERED_DURATION = SHATTERED_STAY + SHATTERED_FADE;

    /** Writes values of its own, which only Java can. */
    public static final TimedPostEffect SHATTERED = TimedPostEffect.builder(TestmodClient.id("shattered_screen"))
            .duration(SHATTERED_DURATION)
            .uniforms("ShatteredConfig", (values, progress) -> {
                float ticks = progress * SHATTERED_DURATION;
                values.putFloat(shatterIntensity(ticks)).putFloat(0.05f).putFloat(0.8f).putFloat(flashIntensity(ticks));
            })
            .build();

    /** Writes nothing: the values of the post effect's JSON, for a few ticks. */
    public static final TimedPostEffect IMPACT = TimedPostEffect.builder(TestmodClient.id("impact_frame"))
            .duration(10)
            .build();

    private ShowcasePostEffects() {
    }

    /** Gives the effects built in Java an id, as the files have. */
    public static void register() {
        TimedEffectRegistry registry = new TimedEffectRegistry(TestmodClient.MOD_ID, TestmodClient::id);
        registry.register("chromatic", CHROMATIC);
        registry.register("shattered", SHATTERED);
        registry.register("impact", IMPACT);
    }

    private static float shatterIntensity(float ticks) {
        if (ticks < SHATTERED_STAY) return Math.min(ticks / 2.0f, 1.0f);

        float left = 1.0f - (ticks - SHATTERED_STAY) / SHATTERED_FADE;
        return left * left;
    }

    private static float flashIntensity(float ticks) {
        if (ticks >= SHATTERED_FLASH) return 0.0f;

        float left = 1.0f - ticks / SHATTERED_FLASH;
        return left * left * left;
    }
}
