package fr.lacaleche.glue.client.viewport;

import com.mojang.blaze3d.platform.InputConstants;
import fr.lacaleche.glue.client.camera.AbstractCameraController;
import fr.lacaleche.glue.client.ui.internal.BorrowedSceneTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Minecraft Screen-based viewport for rendering 3D scenes.
 * <p>
 * Handles camera interaction (drag, scroll, FPS capture) and renders the
 * scene texture as a fullscreen quad. Subclasses provide the scene via
 * {@link #renderSceneToTexture} and optionally overlay content via
 * {@link #onRenderOverlay}. Widgets the subclass adds are drawn above the HUD and receive the
 * pointer before the camera, except while the camera holds it.
 *
 * @param <C> the concrete camera controller passed to the constructor; {@link #cameraController}
 *            and {@link #getCameraController()} keep that type, so subclasses never downcast
 */
public abstract class AbstractViewportScreen<C extends AbstractCameraController> extends Screen {

    private static final Identifier SCENE_TEXTURE_LOC =
            Identifier.fromNamespaceAndPath("glue", "scene_viewport_tex");

    protected final C cameraController;

    private final BorrowedSceneTexture sceneTexture = new BorrowedSceneTexture(SCENE_TEXTURE_LOC);
    private boolean isCapturing = false;
    private double captureX;
    private double captureY;
    private int sceneTextureId = -1;
    private double dragDistance;

    protected AbstractViewportScreen(Component title, C cameraController) {
        super(title);
        this.cameraController = cameraController;
    }

    /**
     * Subclasses implement this to render the 3D scene into an FBO and return its texture ID. Runs as the screen is
     * extracted, before the frame's world is drawn.
     *
     * @param width     Viewport width in pixels.
     * @param height    Viewport height in pixels.
     * @param client    Minecraft client instance.
     * @param tickDelta Partial tick delta.
     * @return The OpenGL texture ID of the rendered scene, or -1 on failure.
     */
    protected abstract int renderSceneToTexture(float width, float height, Minecraft client, float tickDelta);

    /**
     * Called after the scene texture is drawn, for rendering overlays (e.g. gizmos).
     * Coordinates are in GUI-scaled screen space.
     */
    protected void onRenderOverlay(float contentX, float contentY, float width, float height) {
    }

    /**
     * Called when the viewport is clicked and the mouse did not drag.
     *
     * @param localX Local X within the viewport (0 = left edge).
     * @param localY Local Y within the viewport (0 = top edge).
     * @param button the mouse button, one of {@link InputConstants}'s: 1 is left, 2 middle and 3 right
     */
    protected void onViewportClick(float localX, float localY, float width, float height, int button) {
    }

    /**
     * Returns true when an overlay (e.g. gizmo) is handling input, blocking camera interaction.
     */
    protected boolean isOverlayCapturingInput() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
        Minecraft client = Minecraft.getInstance();

        if (isCapturing) {
            cameraController.processCapturedInput(client.getWindow().handle());
        }

        int framebufferWidth = client.getWindow().getWidth();
        int framebufferHeight = client.getWindow().getHeight();
        sceneTextureId = renderSceneToTexture(framebufferWidth, framebufferHeight, client, partialTick);

        if (sceneTextureId > 0) {
            this.sceneTexture.update(client, sceneTextureId, framebufferWidth, framebufferHeight);
            guiGraphics.blit(SCENE_TEXTURE_LOC,
                    0, 0, this.width, this.height,
                    0.0f, 1.0f, 1.0f, 0.0f);
        }

        onRenderOverlay(0, 0, this.width, this.height);
        renderHud(guiGraphics, mouseX, mouseY, partialTick);
        super.extractRenderState(guiGraphics, mouseX, mouseY, partialTick);
    }

    protected void renderHud(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTick) {
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!isCapturing && super.mouseClicked(event, doubleClick)) return true;
        if (isOverlayCapturingInput()) return true;

        if (cameraController.capturesMouseOnClick() && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            startCapture();
            return true;
        }

        dragDistance = 0;
        cameraController.startDrag((float) event.x(), (float) event.y(), event.button());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (cameraController.isDragging()) {
            dragDistance += Math.sqrt(dragX * dragX + dragY * dragY);
            cameraController.updateDrag((float) event.x(), (float) event.y(), this.height);
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (cameraController.isDragging() && cameraController.getDragButton() == event.button()) {
            cameraController.stopDrag();
            if (dragDistance < 5.0) {
                onViewportClick((float) event.x(), (float) event.y(), this.width, this.height, event.button());
            }
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (!isCapturing && super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount)) return true;

        cameraController.handleScroll((float) verticalAmount);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && isCapturing) {
            stopCapture();
            return true;
        }
        return super.keyPressed(event);
    }

    private void startCapture() {
        isCapturing = true;
        Minecraft client = Minecraft.getInstance();
        captureX = client.mouseHandler.xpos();
        captureY = client.mouseHandler.ypos();
        InputConstants.grabMouse(client.getWindow(), captureX, captureY);
    }

    private void stopCapture() {
        isCapturing = false;
        InputConstants.releaseMouse(Minecraft.getInstance().getWindow(), captureX, captureY);
        cameraController.cleanup();
    }

    @Override
    public void removed() {
        super.removed();
        if (isCapturing) stopCapture();
        this.sceneTexture.release(Minecraft.getInstance());
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public boolean isCapturing() {
        return isCapturing;
    }

    public C getCameraController() {
        return cameraController;
    }

}
