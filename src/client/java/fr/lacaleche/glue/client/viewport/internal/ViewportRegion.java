package fr.lacaleche.glue.client.viewport.internal;

import fr.lacaleche.glue.client.viewport.GameViewport;
import org.jetbrains.annotations.Nullable;

/**
 * The part of a viewport that is inside the window, in the pixels of the window's image and in those of the viewport's
 * own. Both count their rows from the bottom, as OpenGL's textures do, while the bounds count from the top.
 */
record ViewportRegion(int windowX, int windowY, int viewportX, int viewportY, int width, int height) {

    /** The region of these bounds, or null when none of them is inside the window. */
    static @Nullable ViewportRegion of(GameViewport.Bounds bounds, int windowWidth, int windowHeight) {
        long boundsRight = (long) bounds.x() + bounds.width();
        long boundsBottom = (long) bounds.y() + bounds.height();
        int left = Math.max(0, bounds.x());
        int top = Math.max(0, bounds.y());
        int right = (int) Math.min(windowWidth, boundsRight);
        int bottom = (int) Math.min(windowHeight, boundsBottom);
        if (right <= left || bottom <= top) return null;

        return new ViewportRegion(left, windowHeight - bottom, left - bounds.x(), (int) (boundsBottom - bottom),
                right - left, bottom - top);
    }
}
