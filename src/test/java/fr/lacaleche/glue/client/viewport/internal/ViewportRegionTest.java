package fr.lacaleche.glue.client.viewport.internal;

import fr.lacaleche.glue.client.viewport.GameViewport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ViewportRegionTest {

    @Test
    void aViewportInsideTheWindowIsTakenWholeAndCountedFromTheBottom() {
        ViewportRegion region = ViewportRegion.of(new GameViewport.Bounds(260, 40, 1300, 700), 1920, 1080);

        assertEquals(new ViewportRegion(260, 1080 - 740, 0, 0, 1300, 700), region);
    }

    @Test
    void aViewportOfTheWindowsSizeCoversIt() {
        ViewportRegion region = ViewportRegion.of(new GameViewport.Bounds(0, 0, 1920, 1080), 1920, 1080);

        assertEquals(new ViewportRegion(0, 0, 0, 0, 1920, 1080), region);
    }

    @Test
    void whatLeavesTheWindowOnTheLeftAndTheTopIsCutFromTheViewport() {
        ViewportRegion region = ViewportRegion.of(new GameViewport.Bounds(-100, -50, 800, 600), 1920, 1080);

        // The top of the viewport is cut: its bottom row is still row 0 of its own image.
        assertEquals(new ViewportRegion(0, 1080 - 550, 100, 0, 700, 550), region);
    }

    @Test
    void whatLeavesTheWindowOnTheRightAndTheBottomIsCutFromTheViewport() {
        ViewportRegion region = ViewportRegion.of(new GameViewport.Bounds(1500, 900, 800, 600), 1920, 1080);

        // The 420 rows under the window are the first rows of the viewport's image.
        assertEquals(new ViewportRegion(1500, 0, 0, 420, 420, 180), region);
    }

    @Test
    void aViewportOutOfTheWindowHasNoRegion() {
        assertNull(ViewportRegion.of(new GameViewport.Bounds(1920, 0, 800, 600), 1920, 1080));
        assertNull(ViewportRegion.of(new GameViewport.Bounds(0, -600, 800, 600), 1920, 1080));
        assertNull(ViewportRegion.of(new GameViewport.Bounds(Integer.MAX_VALUE, 0, 800, 600), 1920, 1080));
    }
}
