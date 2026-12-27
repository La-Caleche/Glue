package fr.lacaleche.glue.client.debug.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class DepthPreviewTest {

    /** The game's depth is reversed: 1 is the near plane, 0 the far one, which the sky keeps. */
    @Test
    void theNearestIsWhiteAndTheSkyBlack() {
        assertArrayEquals(new int[]{255, 127, 0, 0}, shades(0.5F, 0.3F, 0.1F, 0.0F));
    }

    @Test
    void theSkyDoesNotNarrowTheRange() {
        assertArrayEquals(new int[]{255, 0}, shades(0.02F, 0.01F));
        assertArrayEquals(new int[]{255, 0, 0}, shades(0.02F, 0.01F, 0.0F));
    }

    @Test
    void oneDepthKeepsItsOwnShade() {
        assertArrayEquals(new int[]{51, 51}, shades(0.2F, 0.2F));
    }

    @Test
    void anEmptyFrameIsBlack() {
        assertArrayEquals(new int[]{0, 0}, shades(0.0F, 0.0F));
    }

    private static int[] shades(float... depths) {
        byte[] shades = DepthPreview.shades(depths);
        int[] unsigned = new int[shades.length];
        for (int i = 0; i < shades.length; i++) unsigned[i] = Byte.toUnsignedInt(shades[i]);
        return unsigned;
    }
}
