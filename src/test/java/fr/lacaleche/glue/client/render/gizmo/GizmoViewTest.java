package fr.lacaleche.glue.client.render.gizmo;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A gizmo is grabbed under the pointer whatever way the projection writes its depth. */
class GizmoViewTest {

    private static final float FOV = (float) Math.toRadians(70.0);
    private static final float ASPECT = 640.0F / 360.0F;
    private static final float FAR = 2048.0F;

    enum Depth {
        /** What 26.3 draws the world with. */
        REVERSED(new Matrix4f().setPerspective(FOV, ASPECT, FAR, 0.05F, true)),
        REVERSED_FROM_MINUS_ONE(new Matrix4f().setPerspective(FOV, ASPECT, FAR, 0.05F, false)),
        /** What a scene of its own may still use. */
        FORWARD(new Matrix4f().setPerspective(FOV, ASPECT, 0.05F, FAR, false));

        private final Matrix4f projection;

        Depth(Matrix4f projection) {
            this.projection = projection;
        }
    }

    @ParameterizedTest
    @EnumSource(Depth.class)
    void theRayUnderAPointGoesThroughIt(Depth depth) {
        Matrix4f view = new Matrix4f().rotateX(0.4F).rotateY(-1.1F);
        GizmoView gizmoView = view(depth, view);
        Vector3f point = new Matrix4f(view).invert().transformPosition(new Vector3f(3.0F, -2.0F, -12.0F));
        Vector3f screen = gizmoView.project(point);

        Vector3f origin = new Vector3f();
        Vector3f direction = new Vector3f();
        gizmoView.ray(screen.x, screen.y, origin, direction);

        assertEquals(1.0F, direction.length(), 1.0E-4F);
        Vector3f reached = new Vector3f(direction).mul(new Vector3f(point).sub(origin).dot(direction)).add(origin);
        assertTrue(reached.distance(point) < 0.01F, "passes " + reached.distance(point) + " from the point");
        assertTrue(direction.dot(gizmoView.forward()) > 0.0F, "looks ahead: " + direction);
        assertTrue(Math.abs(gizmoView.depth(origin)) < 0.5F, "starts at the eye: " + gizmoView.depth(origin));
    }

    /** The world's projection carries the view bobbing, which moves the eye off the camera. */
    @ParameterizedTest
    @EnumSource(Depth.class)
    void theRayFollowsTheBobbing(Depth depth) {
        Matrix4f bobbed = new Matrix4f(depth.projection).translate(0.06F, -0.04F, 0.0F).rotateZ(0.01F);
        GizmoView gizmoView = new GizmoView(new Vector3d(), new Matrix4f(), bobbed, 0.0F, 0.0F, 640.0F, 360.0F);
        Vector3f point = new Vector3f(1.0F, 0.5F, -4.0F);
        Vector3f screen = gizmoView.project(point);

        Vector3f origin = new Vector3f();
        Vector3f direction = new Vector3f();
        gizmoView.ray(screen.x, screen.y, origin, direction);

        Vector3f reached = new Vector3f(direction).mul(new Vector3f(point).sub(origin).dot(direction)).add(origin);
        assertTrue(reached.distance(point) < 0.01F, "passes " + reached.distance(point) + " from the point");
    }

    private static GizmoView view(Depth depth, Matrix4f view) {
        return new GizmoView(new Vector3d(), view, depth.projection, 0.0F, 0.0F, 640.0F, 360.0F);
    }
}
