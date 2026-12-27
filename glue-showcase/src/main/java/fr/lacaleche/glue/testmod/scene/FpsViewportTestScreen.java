package fr.lacaleche.glue.testmod.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import fr.lacaleche.glue.client.camera.FpsCameraController;
import fr.lacaleche.glue.client.render.scene.BlockSceneRenderer;
import fr.lacaleche.glue.client.ui.UiLabel;
import fr.lacaleche.glue.client.ui.UiRowList;
import fr.lacaleche.glue.client.viewport.AbstractViewportScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;
import java.util.function.Supplier;

/** Free-flight camera in an anchored block-and-entity preview; the real player stays in place. */
public final class FpsViewportTestScreen extends AbstractViewportScreen<FpsCameraController> {

    private final Screen parent;
    private final BlockSceneRenderer renderer;
    private float partialTick;
    private UiRowList panel;

    public FpsViewportTestScreen() {
        this(Minecraft.getInstance().gui.screen());
    }

    public FpsViewportTestScreen(Screen parent) {
        super(Component.literal("FPS scene"), createCamera());
        this.parent = parent;
        this.renderer = new BlockSceneRenderer() {
            @Override
            protected void renderExtras(Minecraft client, PoseStack matrices, BlockPos center,
                                        SubmitNodeCollector collector) {
                FpsViewportTestScreen.this.renderEntities(client, matrices, center, collector);
            }
        };
        this.renderer.setCenterPos(SceneTestAnchor.aroundPlayer(Minecraft.getInstance()));
    }

    @Override
    protected void init() {
        this.panel = this.addRenderableWidget(ScenePanel.create(this.width, this.height, rows -> {
            rows.section(Component.literal("Camera"));
            this.label(rows, "Position", "Where the camera is, from the scene's centre block.", () -> {
                Vec3 position = this.cameraController.position();
                return String.format(Locale.ROOT, "%.1f, %.1f, %.1f", position.x, position.y, position.z);
            });
            this.label(rows, "Speed", "Blocks per tick. The wheel changes it; Ctrl flies faster.",
                    () -> String.format(Locale.ROOT, "%.3f", this.cameraController.getMoveSpeed()));
        }));
    }

    private void label(UiRowList rows, String label, String description, Supplier<String> value) {
        Component name = Component.literal(label);
        rows.row(name, Component.literal(description), new UiLabel(name, () -> Component.literal(value.get())));
    }

    @Override
    protected int renderSceneToTexture(float width, float height, Minecraft client, float tickDelta) {
        this.partialTick = tickDelta;
        this.renderer.setFov(this.cameraController.getFov());
        this.renderer.setViewMatrix(this.cameraController.buildViewMatrix());
        this.renderer.setScale(1.0f);
        return this.renderer.renderToTexture((int) width, (int) height, client);
    }

    private void renderEntities(Minecraft client, PoseStack matrices, BlockPos center,
                                SubmitNodeCollector collector) {
        if (client.level == null) return;
        EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
        CameraRenderState camera = client.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        int halfX = this.renderer.getHalfExtentX() + 1;
        int halfZ = this.renderer.getHalfExtentZ() + 1;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity == client.player) continue;
            double x = entity.getX() - center.getX();
            double y = entity.getY() - center.getY();
            double z = entity.getZ() - center.getZ();
            if (Math.abs(x) > halfX || Math.abs(z) > halfZ) continue;
            if (y < this.renderer.getMinY() - 1 || y > this.renderer.getMaxY() + 2) continue;
            EntityRenderState state = dispatcher.extractEntity(entity, this.partialTick);
            state.lightCoords = LightCoordsUtil.FULL_BRIGHT;
            dispatcher.submit(state, camera, x, y, z, matrices, collector);
        }
    }

    @Override
    protected void renderHud(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        String controls = this.isCapturing()
                ? "WASD: Fly | Space/Shift: Up/down | Ctrl: Fast | Esc: Release"
                : "LMB: Capture | RMB: Pan | Wheel: Speed | Esc: Back";
        ScenePanel.renderHud(graphics, this.font, this.panel, controls);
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

    private static FpsCameraController createCamera() {
        Minecraft client = Minecraft.getInstance();
        float yaw = client.player == null ? 0 : client.player.getYRot();
        float pitch = client.player == null ? 0 : client.player.getXRot();
        return new FpsCameraController(new Vec3(0.5, 1.7, 0.5), yaw, pitch);
    }
}
