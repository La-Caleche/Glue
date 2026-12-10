package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CaptureClassTest {

    @Test
    void lightningAndAdditiveBlendsCaptureAsAdditive() {
        assertEquals(CaptureClass.ADDITIVE, CaptureClass.of(BlendFunction.LIGHTNING));
        assertEquals(CaptureClass.ADDITIVE, CaptureClass.of(BlendFunction.ADDITIVE));
        assertEquals(CaptureClass.ADDITIVE, CaptureClass.of(new BlendFunction(SourceFactor.ONE, DestFactor.ONE)));
    }

    @Test
    void alphaAndPremultipliedBlendsCaptureAsOver() {
        assertEquals(CaptureClass.OVER, CaptureClass.of(BlendFunction.TRANSLUCENT));
        assertEquals(CaptureClass.OVER, CaptureClass.of(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA));
    }

    @Test
    void aBlendMultiplyingTheColourBehindCapturesAsMultiply() {
        BlendFunction keepingAlpha =
                new BlendFunction(SourceFactor.DST_COLOR, DestFactor.ZERO, SourceFactor.ZERO, DestFactor.ONE);

        assertEquals(CaptureClass.MULTIPLY, CaptureClass.of(keepingAlpha));
        assertEquals(CaptureClass.MULTIPLY, CaptureClass.of(new BlendFunction(SourceFactor.DST_COLOR, DestFactor.ZERO)));
    }

    @Test
    void noBlendCapturesAsReplace() {
        assertEquals(CaptureClass.REPLACE, CaptureClass.of(null));
    }

    @Test
    void anUnknownBlendCapturesAsOver() {
        assertEquals(CaptureClass.OVER, CaptureClass.of(BlendFunction.INVERT));
        assertEquals(CaptureClass.OVER, CaptureClass.of(BlendFunction.GLINT));
    }

    @Test
    void onlyMultiplyClearsToWhite() {
        assertEquals(1f, CaptureClass.MULTIPLY.clearValue());
        assertEquals(0f, CaptureClass.ADDITIVE.clearValue());
        assertEquals(0f, CaptureClass.OVER.clearValue());
        assertEquals(0f, CaptureClass.REPLACE.clearValue());
    }
}
