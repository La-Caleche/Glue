package fr.lacaleche.glue.client.viewport.internal;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import fr.lacaleche.glue.client.viewport.GameViewport;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Runtime for {@link GameViewport}: gives the world a main target of the viewport's size, copies the finished world
 * into an image of the window's size, and confines the HUD and the screens to the same rectangle.
 *
 * <p>The game draws the world and the GUI into one main target, which it resizes to the size the window reports
 * as it extracts a frame. While a viewport is set the window reports the viewport's size for the world, so the game
 * sizes the main target, the projection, the frustum and the screen-size uniform by itself, and everything that reads
 * them agrees. The GUI is then drawn into {@link #windowTarget}, which stands for the main target from the end of
 * the world until the next one starts: the GUI, the window's presentation and the screenshots read it.</p>
 *
 * <p>A frame goes through {@link #beginFrame}, {@link #beginGui}, the GUI's scopes, {@link #beginWorld} and
 * {@link #endWorld}: the game extracts the GUI before it draws the world. Bounds are read once, at the top of the
 * frame, so that no stage disagrees with another although {@link GameViewport} may be set from any thread.</p>
 *
 * <p>In a GUI scope the window reports the viewport's GUI-scaled size too, so the HUD <em>lays out</em> against
 * the viewport rather than being scaled onto it after the fact; the GUI scale itself is left alone, so HUD text stays
 * pixel-aligned.</p>
 */
@Environment(EnvType.CLIENT)
public final class GameViewportStage {

    /** The viewport's rectangle for the current frame, or null without one. */
    private static GameViewport.@Nullable Bounds bounds;
    private static GameViewport.@Nullable Bounds screenLayoutBounds;
    /** The whole window's image: the world copied into its rectangle, then the GUI. */
    private static @Nullable RenderTarget windowTarget;
    /** The game's own main target, of the viewport's size: kept as the world ends for the screen blur. */
    private static @Nullable RenderTarget worldTarget;
    private static boolean worldStage;
    private static boolean narrowed;
    private static int windowWidth;
    private static int windowHeight;
    private static int guiScopes;

    private GameViewportStage() {
    }

    /** What stands for the game's main target now, or null to leave it. */
    public static @Nullable RenderTarget renderTargetOverride() {
        return worldStage ? null : windowTarget;
    }

    /**
     * Reads this frame's bounds, and drops what a frame that did not end left. Runs before the camera and the render
     * state read the window's size.
     */
    public static void beginFrame() {
        widenWindow();
        worldStage = false;
        guiScopes = 0;
        bounds = GameViewport.bounds();
        syncScreenLayout();
        if (bounds == null) {
            cleanup();
            return;
        }

        Window window = Minecraft.getInstance().getWindow();
        windowTarget = FramebufferHelper.resizeOrCreate(windowTarget, window.getWidth(), window.getHeight());
        narrowWindow();
    }

    /** The world's state is extracted and the GUI's is about to be, for the whole window. */
    public static void beginGui() {
        widenWindow();
    }

    /** The frame is about to be drawn, starting with the world. */
    public static void beginWorld() {
        if (bounds == null) return;

        narrowWindow();
        worldStage = true;
    }

    /**
     * The world, its post effects included, is drawn and the GUI is not: moves the world into the window's image. The copy
     * takes the colour as it is. The world's alpha is not coverage: the sky, the fog and the clouds leave anything in it.
     */
    public static void endWorld(GameRenderer renderer) {
        if (!worldStage || bounds == null || windowTarget == null) return;

        widenWindow();
        GameRenderState state = renderer.gameRenderState();
        restoreWindowSize(state.windowRenderState);

        worldTarget = renderer.mainRenderTarget();
        worldStage = false;
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(windowTarget.getColorTexture(),
                state.guiRenderState.clearColorOverride, windowTarget.getDepthTexture(), 0.0);
        ViewportRegion region = ViewportRegion.of(bounds, windowWidth, windowHeight);
        if (region != null) copyWorldToWindow(region);
    }

    /**
     * Runs the game's screen blur over the viewport alone. The game blurs its own main target, which the viewport fills
     * and the GUI is no longer drawn in: the viewport's part of the window's image goes there and back.
     */
    public static void processBlurEffect(GameRenderer renderer) {
        if (bounds == null || windowTarget == null || worldTarget == null) {
            renderer.processBlurEffect();
            return;
        }

        ViewportRegion region = ViewportRegion.of(bounds, windowWidth, windowHeight);
        if (region == null) return;

        copyWindowToWorld(region);
        renderer.processBlurEffect();
        copyWorldToWindow(region);
    }

    private static void copyWindowToWorld(ViewportRegion region) {
        FramebufferHelper.copyColor(windowTarget, region.windowX(), region.windowY(),
                worldTarget, region.viewportX(), region.viewportY(), region.width(), region.height());
    }

    private static void copyWorldToWindow(ViewportRegion region) {
        FramebufferHelper.copyColor(worldTarget, region.viewportX(), region.viewportY(),
                windowTarget, region.windowX(), region.windowY(), region.width(), region.height());
    }

    /**
     * Confines the part of the GUI extracted until {@link #endGuiScope} to the viewport's rectangle. The window
     * reports the viewport's size, so the HUD and the screens lay themselves out against it — the hotbar centres on it,
     * chat wraps to it — and the pose carries that layout to where the world is drawn. Scissor rectangles are captured
     * through the pose, so clipped elements such as chat follow. A scope inside another changes nothing: a screen
     * extracts the HUD's subtitles in its own.
     */
    public static void beginGuiScope(GuiGraphicsExtractor graphics) {
        graphics.pose().pushMatrix();
        if (guiScopes++ > 0 || bounds == null) return;

        narrowWindow();
        int scale = Minecraft.getInstance().getWindow().getGuiScale();
        graphics.pose().translate((float) bounds.x() / scale, (float) bounds.y() / scale);
    }

    public static void endGuiScope(GuiGraphicsExtractor graphics) {
        graphics.pose().popMatrix();
        if (--guiScopes == 0) widenWindow();
    }

    /**
     * Maps the raw cursor into the viewport's GUI space — the space the HUD and any open screen are
     * laid out in while the viewport is active. Computed directly from the raw position and the
     * full-window dimensions rather than from the window's cached GUI size, which the stages of a
     * frame narrow to the viewport for their duration: a conversion built on the narrowed size
     * would compress any pointer polled from inside those stages toward the viewport origin. Reads
     * the frame snapshot, so pointer coordinates agree with what the frame actually shows.
     */
    public static double viewportGuiX(Window window, double rawX) {
        return ViewportMouse.toViewportGui(rawX, window.getScreenWidth(), fullWidth(window),
                bounds == null ? 0 : bounds.x(), window.getGuiScale());
    }

    public static double viewportGuiY(Window window, double rawY) {
        return ViewportMouse.toViewportGui(rawY, window.getScreenHeight(), fullHeight(window),
                bounds == null ? 0 : bounds.y(), window.getGuiScale());
    }

    public static double viewportGuiDeltaX(Window window, double deltaX) {
        return ViewportMouse.deltaToViewportGui(deltaX, window.getScreenWidth(), fullWidth(window),
                window.getGuiScale());
    }

    public static double viewportGuiDeltaY(Window window, double deltaY) {
        return ViewportMouse.deltaToViewportGui(deltaY, window.getScreenHeight(), fullHeight(window),
                window.getGuiScale());
    }

    /** The GUI-scaled width screens must lay out against: the viewport's while one is active. */
    public static int effectiveGuiWidth(Window window) {
        return bounds == null ? window.getGuiScaledWidth() : Math.ceilDiv(bounds.width(), window.getGuiScale());
    }

    public static int effectiveGuiHeight(Window window) {
        return bounds == null ? window.getGuiScaledHeight() : Math.ceilDiv(bounds.height(), window.getGuiScale());
    }

    /** Whether the GUI and the pointer's coordinates are currently confined to a viewport. */
    public static boolean confinesGui() {
        return bounds != null;
    }

    /** The whole window's framebuffer width, also while the window reports the viewport's. */
    private static int fullWidth(Window window) {
        return narrowed ? windowWidth : window.getWidth();
    }

    private static int fullHeight(Window window) {
        return narrowed ? windowHeight : window.getHeight();
    }

    private static void narrowWindow() {
        Window window = Minecraft.getInstance().getWindow();
        windowWidth = window.getWidth();
        windowHeight = window.getHeight();
        narrowed = true;
        resizeWindow(window, bounds.width(), bounds.height());
    }

    private static void widenWindow() {
        if (!narrowed) return;

        narrowed = false;
        resizeWindow(Minecraft.getInstance().getWindow(), windowWidth, windowHeight);
    }

    /** The size extracted with the world is the viewport's; the GUI's renderer sizes itself from it. */
    private static void restoreWindowSize(WindowRenderState state) {
        state.width = windowWidth;
        state.height = windowHeight;
    }

    /** Changes what the window reports, not the window. Setting its GUI scale again recomputes its GUI-scaled size. */
    private static void resizeWindow(Window window, int width, int height) {
        window.setWidth(width);
        window.setHeight(height);
        window.setGuiScale(window.getGuiScale());
    }

    /**
     * Relays an open screen out whenever the rectangle it was laid out against changes — the viewport
     * moved or resized under it, appeared while it was open, or went away. A screen that opened while
     * the viewport was active is already laid out against it; this catches every change after that.
     */
    private static void syncScreenLayout() {
        GameViewport.Bounds previous = screenLayoutBounds;
        screenLayoutBounds = bounds;
        Minecraft minecraft = Minecraft.getInstance();
        Screen screen = minecraft.gui.screen();
        if (screen == null || Objects.equals(bounds, previous)) return;

        Window window = minecraft.getWindow();
        screen.resize(effectiveGuiWidth(window), effectiveGuiHeight(window));
    }

    /** Frees the window's image: a frame starts without a viewport, or the game stops. */
    public static void cleanup() {
        if (windowTarget != null) windowTarget.destroyBuffers();
        windowTarget = null;
        worldTarget = null;
    }
}
