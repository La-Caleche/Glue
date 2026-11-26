package fr.lacaleche.glue.client.shader.bloom;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.lacaleche.glue.client.debug.FboDebugHud;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.render.gl.SavedGlState;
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
 * if (Bloom.enabled()) Bloom.capture(() -> drawMyGlow());
 * }</pre>
 *
 * The halo is emitted light: it is added after the lighting phase, so a deferred light pass never lights it. Under a
 * shaderpack the light is tested against the pack's depth and the halo is added over the pack's finished image, beside
 * whatever bloom the pack draws itself.
 */
@Environment(EnvType.CLIENT)
public final class Bloom {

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
     * Runs {@code draw} with its passes sent to the bloom buffer, tested against the scene's depth. Its pipelines must
     * write no depth, which the capture does not check: the depth it tests against is the scene's own. What it draws
     * adds up as light, 1 being white. Does nothing when not {@link #enabled()}. Render thread, during
     * world rendering, outside any other capture.
     */
    public static void capture(Runnable draw) {
        RenderSystem.assertOnRenderThread();
        if (!enabled() || !SOURCE.open()) return;
        ShaderContext context = ShaderContext.get();
        context.setShouldCopyDepth(false);
        context.setCapturing(true, SOURCE.framebuffer());
        context.captureOverSceneDepth(SOURCE.texture());
        try {
            draw.run();
        } finally {
            context.setCapturing(false, 0);
        }
    }

    /** Registers the pass and the debug view; called once by Glue's client initialiser. */
    @ApiStatus.Internal
    public static void bootstrap() {
        RenderEvents.POST_WORLD_RENDER.register(RenderEvents.PHASE_BLOOM, Bloom::composite);
        FboDebugHud.registerTexture("Bloom source", SOURCE::texture);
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
            PASS.apply(SOURCE.texture(), SOURCE.width(), SOURCE.height(),
                    Minecraft.getInstance().getMainRenderTarget());
        } finally {
            state.restore();
        }
        SOURCE.endFrame();
    }
}
