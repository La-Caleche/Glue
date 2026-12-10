package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;

/**
 * How a capture of one blend is cleared, composited onto the main target and trimmed by the depth blit. The capture
 * is drawn with the pipeline's own blend over the clear colour, so it holds premultiplied colour.
 */
@Environment(EnvType.CLIENT)
public enum CaptureClass {
    /** Light added: near-black texels are dropped. */
    ADDITIVE(0f, 1, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE),
    /** Alpha and premultiplied blends, laid over the scene; an alpha-0 texel may still add light. */
    OVER(0f, 0, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA),
    /** The scene multiplied by the capture, cleared to white so an untouched texel changes nothing. */
    MULTIPLY(1f, 0, GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE),
    /** No blend: a texel drawn replaces the scene's, and one left at the clear alpha 0 is dropped. */
    REPLACE(0f, 2, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE, GL11.GL_ZERO);

    private final float clearValue;
    private final int discardRule;
    private final int sourceColor;
    private final int destColor;
    private final int sourceAlpha;
    private final int destAlpha;

    CaptureClass(float clearValue, int discardRule, int sourceColor, int destColor, int sourceAlpha, int destAlpha) {
        this.clearValue = clearValue;
        this.discardRule = discardRule;
        this.sourceColor = sourceColor;
        this.destColor = destColor;
        this.sourceAlpha = sourceAlpha;
        this.destAlpha = destAlpha;
    }

    /** The class of a pipeline's blend; null is no blend, and a blend not known here is laid over. */
    public static CaptureClass of(@Nullable BlendFunction blend) {
        if (blend == null) return REPLACE;
        if (blend.equals(BlendFunction.LIGHTNING) || blend.equals(BlendFunction.ADDITIVE)) return ADDITIVE;
        if (blend.sourceColor() == SourceFactor.DST_COLOR && blend.destColor() == DestFactor.ZERO) return MULTIPLY;
        return OVER;
    }

    /** The value each channel of the capture is cleared to: the composite's identity. */
    public float clearValue() {
        return clearValue;
    }

    /** The depth blit's {@code DiscardRule}: 0 keeps every texel, 1 drops near-black ones, 2 those of alpha 0. */
    public int discardRule() {
        return discardRule;
    }

    public void clear(RenderTarget capture) {
        FramebufferHelper.clear(capture, clearValue, clearValue, clearValue, clearValue);
    }

    /** Enables the blend that lays the capture over the bound target. */
    public void enableCompositeBlend() {
        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendFuncSeparate(sourceColor, destColor, sourceAlpha, destAlpha);
    }
}
