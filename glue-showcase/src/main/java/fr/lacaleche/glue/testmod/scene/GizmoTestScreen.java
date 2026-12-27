package fr.lacaleche.glue.testmod.scene;

import com.mojang.blaze3d.platform.InputConstants;
import fr.lacaleche.glue.client.camera.OrbitCameraController;
import fr.lacaleche.glue.client.render.gizmo.Gizmo;
import fr.lacaleche.glue.client.render.gizmo.GizmoOperation;
import fr.lacaleche.glue.client.render.gizmo.GizmoSpace;
import fr.lacaleche.glue.client.render.gizmo.GizmoView;
import fr.lacaleche.glue.client.render.scene.BlockSceneRenderer;
import fr.lacaleche.glue.client.ui.UiButton;
import fr.lacaleche.glue.client.ui.UiCycle;
import fr.lacaleche.glue.client.ui.UiLabel;
import fr.lacaleche.glue.client.ui.UiRowList;
import fr.lacaleche.glue.client.ui.UiToggle;
import fr.lacaleche.glue.client.viewport.AbstractViewportScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.List;
import java.util.Locale;

/** Block picking, a translate, rotate and scale gizmo, snap and undo/redo in an isolated scene preview. */
public final class GizmoTestScreen extends AbstractViewportScreen<OrbitCameraController> {

    private final Screen parent;
    private final SceneTestPreviewRenderer renderer;
    private final SceneTestController controller;
    private final Gizmo gizmo = new Gizmo();
    private UiRowList panel;

    public GizmoTestScreen() {
        this(Minecraft.getInstance().gui.screen());
    }

    public GizmoTestScreen(Screen parent) {
        super(Component.literal("Gizmo scene"), new OrbitCameraController(new Vector3f()));
        this.parent = parent;
        Minecraft client = Minecraft.getInstance();
        BlockPos center = SceneTestAnchor.aroundPlayer(client);
        this.controller = new SceneTestController(center, this.gizmo);
        this.renderer = new SceneTestPreviewRenderer(this.controller);
        this.renderer.setCenterPos(center);
    }

    @Override
    protected void init() {
        this.panel = this.addRenderableWidget(ScenePanel.create(this.width, this.height, rows -> {
            rows.section(Component.literal("Gizmo"));
            Component operation = Component.literal("Operation");
            rows.row(operation, Component.literal("What dragging the gizmo does. T, R and S pick one."),
                    new UiCycle<>(operation, List.of(GizmoOperation.values()), GizmoTestScreen::title,
                            this.gizmo::operation, this.gizmo::setOperation));
            Component space = Component.literal("Space");
            rows.row(space, Component.literal("Axes along the block or along the world. Tab switches."),
                    new UiCycle<>(space, List.of(GizmoSpace.values()), GizmoTestScreen::title,
                            this.gizmo::space, this.gizmo::setSpace));
            Component snap = Component.literal("Snap");
            rows.row(snap, Component.literal("Moves by whole steps. G switches it, Ctrl inverts it while dragging."),
                    new UiToggle(snap, this.gizmo::isSnapping, this.gizmo::setSnapping));

            rows.section(Component.literal("Selection"));
            Component block = Component.literal("Block");
            rows.row(block, Component.literal("A left click in the preview picks a block."), new UiLabel(block,
                    () -> this.controller.getSelectedBlockPos() == null ? Component.literal("None")
                            : Component.literal(this.controller.getSelectedBlockPos().toShortString())));
            this.button(rows, "Selection", "Drops the selection. Delete does the same.", "Clear",
                    this.controller::clearSelectedBlock);

            rows.section(Component.literal("History"));
            this.button(rows, "Undo", "Steps back one drag. Ctrl+Z does the same.", "Undo", this.controller::undo);
            this.button(rows, "Redo", "Replays an undone drag. Ctrl+Y does the same.", "Redo", this.controller::redo);

            rows.section(Component.literal("Camera"));
            this.button(rows, "View", "Back to the default orbit. Home does the same.", "Reset",
                    this.cameraController::reset);
        }));
    }

    private void button(UiRowList rows, String label, String description, String text, Runnable action) {
        rows.row(Component.literal(label), Component.literal(description),
                new UiButton(Component.literal(text), action));
    }

    private static Component title(Enum<?> value) {
        String name = value.name();
        return Component.literal(name.charAt(0) + name.substring(1).toLowerCase(Locale.ROOT));
    }

    @Override
    protected int renderSceneToTexture(float width, float height, Minecraft client, float tickDelta) {
        this.renderer.setFov(this.cameraController.getFov());
        this.renderer.setViewMatrix(this.cameraController.buildViewMatrix());
        this.renderer.setScale(1.0f);
        return this.renderer.renderToTexture((int) width, (int) height, client);
    }

    /** The preview's camera; a block's translation is its centre, half a block off the renderer's corner. */
    public GizmoView getGizmoView() {
        Matrix4f view = this.cameraController.buildViewMatrix().translate(-0.5f, -0.5f, -0.5f);
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(this.cameraController.getFov()),
                (float) this.width / this.height, 0.1f, 1000f);
        return new GizmoView(new Vector3d(), view, projection, 0, 0, this.width, this.height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        if (this.cameraController.isDragging() || this.panel.isMouseOver(mouseX, mouseY)) {
            this.gizmo.clearHover();
        } else {
            this.gizmo.hover(this.getGizmoView(), mouseX, mouseY);
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (this.gizmo.isDragging()) {
            if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) this.gizmo.cancel();
            return true;
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && !this.panel.isMouseOver(event.x(), event.y())
                && this.gizmo.press(this.getGizmoView(), event.x(), event.y())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (!this.gizmo.isDragging()) return super.mouseDragged(event, dragX, dragY);

        this.gizmo.drag(this.getGizmoView(), event.x(), event.y(), this.minecraft.hasControlDown());
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (!this.gizmo.isDragging() || event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            return super.mouseReleased(event);
        }
        this.gizmo.release();
        return true;
    }

    @Override
    protected void onViewportClick(float x, float y, float width, float height, int button) {
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            this.controller.handleClick(x, y, width, height, this.cameraController, 1.0f);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        boolean control = event.hasControlDownWithQuirk();
        if (event.isEscape() && this.gizmo.isDragging()) {
            this.gizmo.cancel();
        } else if (key == InputConstants.KEY_T) {
            this.gizmo.setOperation(GizmoOperation.TRANSLATE);
        } else if (key == InputConstants.KEY_R) {
            this.gizmo.setOperation(GizmoOperation.ROTATE);
        } else if (key == InputConstants.KEY_S && !control) {
            this.gizmo.setOperation(GizmoOperation.SCALE);
        } else if (key == InputConstants.KEY_TAB) {
            this.gizmo.setSpace(this.gizmo.space() == GizmoSpace.LOCAL ? GizmoSpace.WORLD : GizmoSpace.LOCAL);
        } else if (key == InputConstants.KEY_G) {
            this.gizmo.setSnapping(!this.gizmo.isSnapping());
        } else if (key == InputConstants.KEY_HOME) {
            this.cameraController.reset();
        } else if (key == InputConstants.KEY_Z && control) {
            if (event.hasShiftDown()) this.controller.redo();
            else this.controller.undo();
        } else if (key == InputConstants.KEY_Y && control) {
            this.controller.redo();
        } else if (key == InputConstants.KEY_DELETE || key == InputConstants.KEY_BACKSPACE) {
            this.controller.clearSelectedBlock();
        } else {
            return super.keyPressed(event);
        }
        return true;
    }

    @Override
    protected void renderHud(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        this.gizmo.render(graphics, this.getGizmoView());
        ScenePanel.renderHud(graphics, this.font, this.panel, "LMB: Pick/orbit | RMB: Pan | Wheel: Zoom | Esc: Back");
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.parent);
    }

    @Override
    public void removed() {
        try {
            super.removed();
        } finally {
            this.renderer.cleanup();
        }
    }

    /** Borrowed renderer, owned and cleaned up by this screen. */
    public BlockSceneRenderer getSceneRenderer() {
        return this.renderer;
    }

    public SceneTestController getSceneController() {
        return this.controller;
    }

    public Gizmo getGizmo() {
        return this.gizmo;
    }
}
