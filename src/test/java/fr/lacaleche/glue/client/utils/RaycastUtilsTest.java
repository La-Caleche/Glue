package fr.lacaleche.glue.client.utils;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Points of the screen placed in the world through the projection the game draws with. */
class RaycastUtilsTest {

    private static final float HALF_HEIGHT = (float) Math.tan(Math.toRadians(35.0));
    /** 26.3's: near and far swapped, depths from 0 to 1, as its {@code Projection} builds it. */
    private static final Matrix4f REVERSED = new Matrix4f()
            .setPerspective((float) Math.toRadians(70.0), 16.0f / 9.0f, 512.0f, 0.05f, true);

    @Test
    void theMiddleOfTheScreenIsStraightAhead() {
        assertNear(new Vector3f(0.0f, 0.0f, -5.0f), place(REVERSED, new Matrix4f(), 800.0f, 450.0f));
    }

    @Test
    void aCornerOfTheScreenIsAtTheSameDepth() {
        assertNear(new Vector3f(-5.0f * HALF_HEIGHT * 16.0f / 9.0f, 5.0f * HALF_HEIGHT, -5.0f),
                place(REVERSED, new Matrix4f(), 0.0f, 0.0f));
    }

    @Test
    void theCameraTurnsThePoint() {
        // A view turns the world the other way round from its camera.
        Matrix4f left = new Matrix4f().rotationY((float) Math.toRadians(-90.0));

        assertNear(new Vector3f(-5.0f, 0.0f, 0.0f), place(REVERSED, left, 800.0f, 450.0f));
    }

    /** View bobbing moves the eye in the projection: the ray leaves from the near plane, not from the far one. */
    @Test
    void aBobbedPointIsTheNearPlanes() {
        Matrix4f bobbed = new Matrix4f(REVERSED).translate(0.001f, 0.0f, 0.0f);

        // One thousandth of a block against a near plane of five hundredths, carried to five blocks.
        assertNear(new Vector3f(-0.001f / 0.05f * 5.0f, 0.0f, -5.0f),
                place(bobbed, new Matrix4f(), 800.0f, 450.0f));
    }

    /** Under a shader pack, the bobbing is in the view instead. */
    @Test
    void aPointComesBackUnderItsPixelThroughABobbedView() {
        Matrix4f view = new Matrix4f().translation(0.05f, -0.1f, 0.0f).rotateX(0.4f).rotateY(1.1f);

        Vector3f point = place(REVERSED, view, 300.0f, 700.0f);

        Vector4f clip = new Matrix4f(REVERSED).mul(view).transform(new Vector4f(point, 1.0f));
        assertNear(new Vector3f(300.0f, 700.0f, 5.0f),
                new Vector3f((clip.x / clip.w + 1.0f) * 800.0f, (1.0f - clip.y / clip.w) * 450.0f, clip.w));
    }

    private static Vector3f place(Matrix4f projection, Matrix4f view, float x, float y) {
        return RaycastUtils.projectViewport(projection, view, x, y, 1600.0f, 900.0f, 5.0f, new Vector3f());
    }

    private static void assertNear(Vector3f expected, Vector3f actual) {
        assertTrue(expected.distance(actual) < 1e-3f, () -> "expected " + expected + " but was " + actual);
    }
}
