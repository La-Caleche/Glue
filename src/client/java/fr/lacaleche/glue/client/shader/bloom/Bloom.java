package fr.lacaleche.glue.client.shader.bloom;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import fr.lacaleche.glue.client.debug.FboDebugHud;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.render.gl.SavedGlState;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.ShaderContext;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.ApiStatus;

/**
 * A halo around what a mod draws as glowing. The mod draws the light it wants to spread, already scaled to how
 * strongly, into a float buffer through {@link #capture}; once the world is drawn, lit and composited, that light is
 * blurred over a chain of mips and added to the image.
 *
 * <pre>{@code
 * GluePipeline glow = GluePipeline.builder(...).blend(BlendFunction.ADDITIVE).depthWrite(false)
 *         .colorFormats(Bloom.FORMAT).build();
 * // while RenderEvents.WORLD_COMPOSITED fires:
 * if (Bloom.enabled()) Bloom.capture(() -> drawMyGlow());
 * }</pre>
 *
 * The halo is emitted light: it is added after the lighting phase, so a deferred light pass never lights it. Under a
 * shaderpack the light is tested against the pack's depth and the halo is added over the pack's finished image, beside
 * whatever bloom the pack draws itself.
 */
@Environment(EnvType.CLIENT)
public final class Bloom {

    /** The format of the bloom buffer, which the pipelines drawing into it are built with. */
    public static final GpuFormat FORMAT = GpuFormat.RGBA16_FLOAT;

    private static final BloomSource SOURCE = new BloomSource();
    private static final BloomPass PASS = new BloomPass();

    private Bloom() {
    }

    /**
     * Whether {@link #capture} draws now: false only while a shaderpack renders its shadow pass, whose camera is the
     * light's.
     */
    public static boolean enabled() {
        return !RenderCompat.isRenderingShadowPass();
    }

    /**
     * Runs {@code draw} with its {@linkplain GluePipeline#wrap() wraps} sent to the bloom buffer, tested against the
     * scene's depth. Its pipelines are built with {@code colorFormats(Bloom.FORMAT)} and must write no depth, which
     * the capture does not check: the depth it tests against is the scene's own. What it draws adds up as light, 1
     * being white. Does nothing when not {@link #enabled()}.
     *
     * @throws IllegalStateException outside {@link RenderEvents#WORLD_COMPOSITED}
     */
    public static void capture(Runnable draw) {
        RenderSystem.assertOnRenderThread();
        if (!enabled()) return;

        ShaderContext context = ShaderContext.get();
        context.requireWorldComposited("Bloom.capture()");
        context.drawInto(SOURCE.open(mainTarget()), draw);
    }

    /** Registers the pass and the debug view; called once by Glue's client initialiser. */
    @ApiStatus.Internal
    public static void bootstrap() {
        RenderEvents.POST_WORLD_RENDER.register(RenderEvents.PHASE_BLOOM, Bloom::composite);
        FboDebugHud.registerTexture("Bloom source", SOURCE::glId);
    }

    /** Frees the buffers and programs; called when the client stops. */
    @ApiStatus.Internal
    public static void cleanup() {
        SOURCE.cleanup();
        PASS.cleanup();
    }

    private static void composite() {
        if (!SOURCE.captured()) return;
        SavedGlState state = SavedGlState.save();
        try {
            PASS.apply(SOURCE.glId(), SOURCE.width(), SOURCE.height(), mainTarget());
        } finally {
            state.restore();
        }
        SOURCE.endFrame();
    }

    private static RenderTarget mainTarget() {
        return Minecraft.getInstance().gameRenderer.mainRenderTarget();
    }
}
