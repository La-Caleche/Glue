package fr.lacaleche.glue.client.camera;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;

public class FpsCameraController extends AbstractCameraController {

    private static final float ROTATION_SENSITIVITY = 0.3f;
    private static final float FAST_MULTIPLIER = 3.0f;

    private float moveSpeed = 0.1f;

    private float camYaw;
    private float camPitch;
    private Vec3 camPos;

    private boolean firstCapturedFrame = true;
    private long previousInputTime;

    public float getMoveSpeed() {
        return moveSpeed;
    }

    public FpsCameraController(Entity entity) {
        this.camYaw = entity.getYRot();
        this.camPitch = Mth.clamp(entity.getXRot(), -90f, 90f);
        this.camPos = entity.getEyePosition(1.0f);
        initializeFromGame();
        applyState();
    }

    public FpsCameraController(Vec3 position, float yaw, float pitch) {
        this.camYaw = yaw;
        this.camPitch = Mth.clamp(pitch, -90f, 90f);
        this.camPos = position;
        initializeFromGame();
        applyState();
    }

    private void applyState() {
        super.setPosition(camPos);
        super.setRotation(camYaw, camPitch);
    }

    @Override
    public void tick() {
        applyState();
    }

    @Override
    public void updateDrag(float mouseX, float mouseY) {
        if (!isDragging) return;

        float deltaX = mouseX - lastMouseX;
        float deltaY = mouseY - lastMouseY;

        if (dragButton == InputConstants.MOUSE_BUTTON_LEFT) {
            mouseLook(deltaX, deltaY);
        } else if (dragButton == InputConstants.MOUSE_BUTTON_RIGHT || dragButton == InputConstants.MOUSE_BUTTON_MIDDLE) {
            float panScale = 0.02f;
            Vector3f right = new Vector3f(this.leftVector()).negate();
            Vector3f up = new Vector3f(this.upVector());

            camPos = camPos.add(
                    right.x * (-deltaX * panScale) + up.x * (deltaY * panScale),
                    right.y * (-deltaX * panScale) + up.y * (deltaY * panScale),
                    right.z * (-deltaX * panScale) + up.z * (deltaY * panScale)
            );
            applyState();
        }

        lastMouseX = mouseX;
        lastMouseY = mouseY;
    }

    public void mouseLook(float deltaX, float deltaY) {
        camYaw += deltaX * ROTATION_SENSITIVITY;
        camPitch = Mth.clamp(camPitch + deltaY * ROTATION_SENSITIVITY, -90.0f, 90.0f);
        applyState();
    }

    public void move(float forward, float up, float right, boolean fast) {
        move(forward, up, right, fast, 1.0f);
    }

    private void move(float forward, float up, float right, boolean fast, float frameScale) {
        float speed = moveSpeed * (fast ? FAST_MULTIPLIER : 1.0f) * frameScale;

        Vector3f lookDir = new Vector3f(this.forwardVector());
        lookDir.y = 0;
        if (lookDir.lengthSquared() > 0.0001f) lookDir.normalize();

        Vector3f rightDir = new Vector3f(this.leftVector()).negate();
        rightDir.y = 0;
        if (rightDir.lengthSquared() > 0.0001f) rightDir.normalize();

        Vector3f movement = new Vector3f(
                lookDir.x * forward + rightDir.x * right,
                up,
                lookDir.z * forward + rightDir.z * right);
        if (movement.lengthSquared() > 1.0f) movement.normalize();

        camPos = camPos.add(movement.x * speed, movement.y * speed, movement.z * speed);
        applyState();
    }

    public void adjustSpeed(float scrollDelta) {
        float factor = (float) Math.pow(1.2, scrollDelta);
        moveSpeed = Mth.clamp(moveSpeed * factor, 0.01f, 10.0f);
    }

    @Override
    public void handleScroll(float scrollDelta) {
        adjustSpeed(scrollDelta);
    }

    @Override
    public boolean capturesMouseOnClick() {
        return true;
    }

    @Override
    public void processCapturedInput(long windowHandle) {
        long inputTime = System.nanoTime();
        float frameScale = previousInputTime == 0
                ? 0.0f
                : Mth.clamp((inputTime - previousInputTime) / 1_000_000_000.0f * 60.0f, 0.0f, 6.0f);
        previousInputTime = inputTime;

        lookWithCapturedMouse();

        float forward = 0, strafe = 0, vertical = 0;
        boolean sprint = false;

        if (InputConstants.isKeyDown(InputConstants.KEY_W)) forward += 1;
        if (InputConstants.isKeyDown(InputConstants.KEY_S)) forward -= 1;
        if (InputConstants.isKeyDown(InputConstants.KEY_A)) strafe -= 1;
        if (InputConstants.isKeyDown(InputConstants.KEY_D)) strafe += 1;
        if (InputConstants.isKeyDown(InputConstants.KEY_SPACE)) vertical += 1;
        if (InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)) vertical -= 1;
        if (InputConstants.isKeyDown(InputConstants.KEY_LCONTROL)) sprint = true;

        if (forward != 0 || strafe != 0 || vertical != 0) {
            move(forward, vertical, strafe, sprint, frameScale);
        }
    }

    /**
     * Turns by the mouse's motion since the last call, which the edges of the window do not stop. The
     * motion from before the capture is dropped.
     */
    private void lookWithCapturedMouse() {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            FloatBuffer deltaX = stack.mallocFloat(1);
            FloatBuffer deltaY = stack.mallocFloat(1);
            SDLMouse.SDL_GetRelativeMouseState(deltaX, deltaY);
            if (!firstCapturedFrame) mouseLook(deltaX.get(0), deltaY.get(0));
            firstCapturedFrame = false;
        }
    }

    @Override
    public void cleanup() {
        firstCapturedFrame = true;
        previousInputTime = 0;
    }

    @Override
    public Matrix4f buildViewMatrix() {
        Quaternionf rotation = this.rotation().conjugate(new Quaternionf());
        Matrix4f viewMatrix = new Matrix4f().rotation(rotation);
        viewMatrix.translate(-(float) camPos.x, -(float) camPos.y, -(float) camPos.z);
        return viewMatrix;
    }
}
