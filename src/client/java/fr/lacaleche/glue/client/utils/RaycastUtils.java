package fr.lacaleche.glue.client.utils;

import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.function.Predicate;

/**
 * A set of utility functions involving raycasting.
 */
public final class RaycastUtils {
    private RaycastUtils() {
    }

    /**
     * The projection matrix used to render the last world frame, in the convention {@link FrameMatrices} describes.
     *
     * @return a fresh copy of the cached projection matrix (identity if no frame has rendered yet).
     */
    public static Matrix4f getLastProjectionMatrix() {
        Matrix4f projection = FrameMatrices.getProjection();
        return projection == null ? new Matrix4f() : projection;
    }

    /**
     * The game's camera, as it rendered the last world frame, or already moved for the next one while the GUI is
     * extracted.
     *
     * @return the game's camera, or {@code null} if no frame has been rendered yet.
     */
    @Nullable
    public static Camera getLastCamera() {
        return FrameMatrices.getProjection() == null ? null : Minecraft.getInstance().gameRenderer.mainCamera();
    }

    public static HitResult raycastViewport(float x, float y, float distance, Predicate<Entity> predicate,
                                            boolean includeFluids) {
        Window window = Minecraft.getInstance().getWindow();
        return raycastViewport(x, y, window.getScreenWidth(), window.getScreenHeight(), distance, predicate, includeFluids);
    }

    /**
     * Perform a raycast based on a specific point in screenspace.
     *
     * @param x             Screenspace X.
     * @param y             Screenspace Y.
     * @param width         Width of the viewport.
     * @param height        Height of the viewport.
     * @param distance      Max distance of the raycast.
     * @param predicate     A filter of which entities are allowed for this raycast.
     * @param includeFluids Whether to include fluids or not.
     * @return The hit result.
     */
    public static HitResult raycastViewport(float x, float y, float width, float height, float distance,
                                            Predicate<Entity> predicate, boolean includeFluids) {
        Entity cameraEntity = Minecraft.getInstance().getCameraEntity();
        if (cameraEntity == null) {
            throw new IllegalStateException("No camera entity");
        }

        Vec3 start = cameraPosition();
        Vec3 end = projectViewportGlobal(x, y, width, height, distance);

        return raycast(cameraEntity, start, end, predicate, includeFluids);
    }

    /**
     * Determine the world location of a specific point in
     * screenspace.
     *
     * @param x        Screenspace X
     * @param y        Screenspace Y
     * @param width    Width of the viewport.
     * @param height   Height of the viewport.
     * @param distance Distance from the camera to place the point.
     * @return A point in 3D space that falls under the 2D screenspace point.
     */
    public static Vec3 projectViewportGlobal(float x, float y, float width, float height, float distance) {
        Vec3 camera = cameraPosition();
        Vector3f localSpace = projectViewport(x, y, width, height, distance, new Vector3f());

        // Add components while constructing the Vec3 to avoid precision error casting
        // to float for Vector3f
        return new Vec3(localSpace.x + camera.x, localSpace.y + camera.y, localSpace.z + camera.z);
    }

    /**
     * Determine the 3d location of a specific point in screenspace.
     *
     * @param x        Screenspace X
     * @param y        Screenspace Y
     * @param width    Width of the viewport
     * @param height   Height of the viewport.
     * @param distance Distance from the camera to place the point.
     * @param dest     Vector3f to store result in.
     * @return <code>dest</code>: The 3D point <em>relative to the camera's
     *         location</em>
     */
    public static Vector3f projectViewport(float x, float y, float width, float height, float distance, Vector3f dest) {
        Matrix4f view = FrameMatrices.getView();
        if (view == null) throw noFrame();
        return projectViewport(getLastProjectionMatrix(), view, x, y, width, height, distance, dest);
    }

    static Vector3f projectViewport(Matrix4fc projection, Matrix4fc view, float x, float y, float width, float height,
                                    float distance, Vector3f dest) {
        // The near plane, which a reversed depth puts at 1. Before the division by w, the point's z is -1, so
        // multiplying by the distance sets its depth.
        Vector4f point = new Vector4f(2 * x / width - 1, 1 - 2 * y / height, 1, 1);
        projection.invert(new Matrix4f()).transform(point);
        dest.set(point.x, point.y, point.z).mul(distance);
        return view.invert(new Matrix4f()).transformPosition(dest);
    }

    private static Vec3 cameraPosition() {
        Vec3 position = FrameMatrices.getCameraPosition();
        if (position == null) throw noFrame();
        return position;
    }

    private static IllegalStateException noFrame() {
        return new IllegalStateException("No frame has been rendered yet.");
    }

    /**
     * Perform a simple raycast on the block world and its entities.
     *
     * @param sourceEntity  Source entity to pass to Minecraft's raycasting
     *                      functions.
     * @param start         Raycast start point.
     * @param end           Raycast end point.
     * @param predicate     A filter of which entities are allowed for this raycast.
     * @param includeFluids Whether to include fluids or not.
     * @return The hit result.
     */
    private static HitResult raycast(Entity sourceEntity, Vec3 start, Vec3 end, Predicate<Entity> predicate,
                                     boolean includeFluids) {
        double distance = start.distanceTo(end);
        AABB box = AABB.ofSize(start, 1, 1, 1)
                .expandTowards(sourceEntity.getLookAngle().scale(distance))
                .inflate(1, 1, 1);

        BlockHitResult worldHit = sourceEntity.level().clip(new ClipContext(
                start,
                end,
                ClipContext.Block.OUTLINE,
                includeFluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE,
                sourceEntity));

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(sourceEntity, start, end, box, predicate,
                distance);

        if (entityHit != null) {
            double entityDist = start.distanceToSqr(entityHit.getLocation());
            double worldDist = start.distanceToSqr(worldHit.getLocation());

            if (entityDist < worldDist) {
                return entityHit;
            }
        }

        return worldHit;
    }
}
