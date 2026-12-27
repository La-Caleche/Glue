package fr.lacaleche.glue.client.camera;

import com.mojang.blaze3d.platform.InputConstants;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class OrbitCameraControllerTest {

    private static final Vector3f PIVOT = new Vector3f(1.0F, 2.0F, 3.0F);

    private final OrbitCameraController camera = new OrbitCameraController(PIVOT) {
        @Override
        protected void initializeFromGame() {
            // No game runs here, and the orbit sets its own pose.
        }
    };
    private final float startX = this.camera.getRotationX();
    private final float startY = this.camera.getRotationY();

    @Test
    void leftButtonOrbitsAroundThePivot() {
        this.drag(InputConstants.MOUSE_BUTTON_LEFT);

        assertEquals(this.startX + 10.0F, this.camera.getRotationX(), 1.0E-4F);
        assertEquals(this.startY + 5.0F, this.camera.getRotationY(), 1.0E-4F);
        assertEquals(PIVOT, this.camera.getPivot());
    }

    @Test
    void rightButtonPansThePivot() {
        this.drag(InputConstants.MOUSE_BUTTON_RIGHT);

        assertNotEquals(PIVOT, this.camera.getPivot());
        assertEquals(this.startX, this.camera.getRotationX());
        assertEquals(this.startY, this.camera.getRotationY());
    }

    @Test
    void middleButtonDoesNothing() {
        this.drag(InputConstants.MOUSE_BUTTON_MIDDLE);

        assertEquals(PIVOT, this.camera.getPivot());
        assertEquals(this.startX, this.camera.getRotationX());
        assertEquals(this.startY, this.camera.getRotationY());
    }

    /** Drags ten pixels right and twenty down in a viewport a hundred pixels high. */
    private void drag(int button) {
        this.camera.startDrag(50.0F, 50.0F, button);
        this.camera.updateDrag(60.0F, 70.0F, 100.0F);
        this.camera.stopDrag();
    }
}
