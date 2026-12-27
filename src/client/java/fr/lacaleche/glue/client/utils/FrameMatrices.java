package fr.lacaleche.glue.client.utils;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

/**
 * The exact view and projection matrices the level was rendered with this frame, and the camera's
 * position, captured as the game hands them to {@code LevelRenderer}.
 *
 * <p>This is not the same as rebuilding a view matrix from {@code camera.rotation()}.
 * Minecraft folds <strong>view bobbing</strong>, hurt-tilt and the nausea wobble into the
 * matrices it actually renders with (the projection, or the view under an Iris pack), so a
 * matrix derived from the camera's rotation alone disagrees with the depth buffer whenever
 * the player is moving &mdash; and any pass that unprojects that depth buffer will see the
 * world slide against its own reconstruction. Use these matrices for depth reconstruction;
 * anything else drifts.</p>
 *
 * <p>The view matrix is <em>camera-relative</em>: the level's geometry is submitted at
 * {@code worldPos - cameraPos}, so {@code inverse(proj * view) * clip} yields a
 * camera-relative world position.</p>
 *
 * <p>The projection is the game's: its depth is <strong>reversed</strong>, 1 at the near plane and 0
 * at the far one, and runs from 0 to 1 when {@code DeviceInfo.isZZeroToOne()}, else from -1 to 1. The
 * depth texture holds the same reversed depth: near is 1, the sky 0.</p>
 *
 * <p>The GUI is extracted before the world is drawn, so code that extracts it reads the previous frame,
 * while the game's camera has already moved to the next one. Take the position from here too.</p>
 */
@Environment(EnvType.CLIENT)
public final class FrameMatrices {

    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static Vec3 cameraPosition = Vec3.ZERO;
    private static boolean captured = false;
    private static long captureVersion;

    private FrameMatrices() {
    }

    /** The projection the level is about to be drawn with. Completed by {@link #captureView}. */
    @ApiStatus.Internal
    public static void captureProjection(Matrix4fc projection) {
        PROJECTION.set(projection);
    }

    /** The view the level is drawn with, read once the level's rendering starts: Iris changes it until then. */
    @ApiStatus.Internal
    public static void captureView(Matrix4fc view, Vec3 position) {
        VIEW.set(view);
        cameraPosition = position;
        captured = true;
        captureVersion++;
    }

    /** Camera-relative world -&gt; clip, exactly as the level was drawn, or {@code null}. */
    @Nullable
    public static Matrix4f getViewProjection() {
        if (!captured) return null;
        return new Matrix4f(PROJECTION).mul(VIEW);
    }

    /** The frame's view matrix, or {@code null} if none yet. */
    @Nullable
    public static Matrix4f getView() {
        return captured ? new Matrix4f(VIEW) : null;
    }

    /** The frame's projection matrix, or {@code null} if none yet. */
    @Nullable
    public static Matrix4f getProjection() {
        return captured ? new Matrix4f(PROJECTION) : null;
    }

    /** Where the frame's camera was, which its view matrix is relative to, or {@code null} if none yet. */
    @Nullable
    public static Vec3 getCameraPosition() {
        return captured ? cameraPosition : null;
    }

    /** Monotonic token identifying the most recent matrix capture. */
    public static long getCaptureVersion() {
        return captureVersion;
    }
}
