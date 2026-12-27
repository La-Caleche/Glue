package fr.lacaleche.glue.client.debug;

import com.google.common.collect.Maps;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.lacaleche.glue.client.render.WorldLines;
import fr.lacaleche.glue.math.Color;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Util;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public abstract class GlueDebugRenderer {

    protected static final int LEFT_PADDING = 5;
    private static final float TEXT_SCALE = 0.01F;
    private final Map<ElementType, Map<BlockPos, Drawable>> drawables = Maps.newHashMap();
    public boolean enabled = false;

    public void clear() {
        this.drawables.clear();
    }

    protected Map<BlockPos, Drawable> getDrawables(ElementType type) {
        return this.drawables.computeIfAbsent(type, (type_) -> Maps.newHashMap());
    }

    public void addDebugElement(BlockPos pos, ElementType type, int color, String message, int duration,
                                Consumer<Drawable> consumer, boolean force) {
        final Drawable drawable = this.createDrawable(color, message, duration);
        this.getDrawables(type).put(pos, drawable);
        if (consumer != null) {
            consumer.accept(drawable);
        }
    }

    public void addDebugElement(BlockPos pos, Consumer<ElementBuilder> consumer) {
        final ElementBuilder builder = new ElementBuilder(this::handleDebugRequest);
        consumer.accept(builder);
        builder.create(pos);
    }

    private void handleDebugRequest(OccaDebugRequest request) {
        addDebugElement(request.pos(), request.type(), request.color(), request.message(), request.duration(),
                request.consumer(), request.force());
    }

    /**
     * Submits what this renderer shows in the world. {@code matrices} is relative to the camera, whose rotation the
     * model-view already carries. Called once per level frame by {@link DebugManager}.
     */
    public abstract void render(PoseStack matrices, SubmitNodeCollector collector, double cameraX, double cameraY,
                                double cameraZ);

    public void renderElements(PoseStack matrices, SubmitNodeCollector collector, double cameraX, double cameraY,
                               double cameraZ) {
        if (!this.enabled)
            return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null)
            return;
        long l = Util.getMillis();

        this.drawables.computeIfPresent(ElementType.MARKER, (type, map) -> {
            map.entrySet().removeIf((entry) -> l > entry.getValue().removalTime);
            map.forEach((pos, drawable) -> this.renderMarker(matrices, collector, pos, drawable));
            return map;
        });

        this.drawables.computeIfPresent(ElementType.OUTLINE, (type, map) -> {
            map.entrySet().removeIf((entry) -> l > entry.getValue().removalTime);
            map.forEach((pos, drawable) -> this.renderOutline(client, matrices, collector, pos, drawable, cameraX,
                    cameraY, cameraZ));
            return map;
        });

        this.drawables.computeIfPresent(ElementType.BOX, (type, map) -> {
            map.entrySet().removeIf((entry) -> l > entry.getValue().removalTime);
            map.forEach((pos, drawable) -> this.renderBox(matrices, collector, pos, drawable, cameraX, cameraY,
                    cameraZ));
            return map;
        });
    }

    public void renderHud(GuiGraphicsExtractor context) {
    }

    protected void renderMarker(PoseStack matrices, SubmitNodeCollector collector, BlockPos pos,
                                Drawable drawable) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        int color = ARGB.colorFromFloat(drawable.getAlpha() * 0.75F, drawable.getRed(), drawable.getGreen(),
                drawable.getBlue());
        matrices.pushPose();
        matrices.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
        collector.submitCustomGeometry(matrices, RenderTypes.debugFilledBox(),
                (pose, consumer) -> unitCube(pose, consumer, color));
        matrices.popPose();
        this.renderDrawableText(matrices, collector, pos, drawable);
    }

    protected void renderBox(PoseStack matrices, SubmitNodeCollector collector, BlockPos pos, Drawable drawable,
                             double cameraX, double cameraY, double cameraZ) {
        AABB box = new AABB(BlockPos.ZERO).inflate(0.002).deflate(0.0025 * drawable.size);
        matrices.pushPose();
        matrices.translate(pos.getX() - cameraX, pos.getY() - cameraY, pos.getZ() - cameraZ);
        collector.submitShapeOutline(matrices, Shapes.create(box), WorldLines.type(), drawable.color,
                WorldLines.width(), false);
        matrices.popPose();
        this.renderDrawableText(matrices, collector, pos, drawable);
    }

    protected void renderOutline(Minecraft client, PoseStack matrices, SubmitNodeCollector collector, BlockPos pos,
                                 Drawable drawable, double cameraX, double cameraY, double cameraZ) {
        if (client.level == null)
            return;
        VoxelShape voxelShape = client.level.getBlockState(pos).getOcclusionShape();
        matrices.pushPose();
        matrices.translate(-cameraX, -cameraY, -cameraZ);
        for (AABB box : voxelShape.toAabbs()) {
            collector.submitShapeOutline(matrices, Shapes.create(box), WorldLines.type(), 0xFFFFFFFF,
                    WorldLines.width(), false);
        }
        matrices.popPose();
        this.renderDrawableText(matrices, collector, pos, drawable);
    }

    protected void renderDrawableText(PoseStack matrices, SubmitNodeCollector collector, BlockPos pos,
                                      Drawable drawable) {
        if (drawable.message.isEmpty())
            return;
        Minecraft client = Minecraft.getInstance();
        Camera camera = client.gameRenderer.mainCamera();
        Vec3 cameraPos = camera.position();
        matrices.pushPose();
        matrices.translate(pos.getX() + 0.5 - cameraPos.x, pos.getY() + 1.27 - cameraPos.y,
                pos.getZ() + 0.5 - cameraPos.z);
        matrices.rotate(camera.rotation());
        matrices.scale(TEXT_SCALE, -TEXT_SCALE, TEXT_SCALE);
        collector.submitText(matrices, -client.font.width(drawable.message) / 2.0F, 0.0F,
                Component.literal(drawable.message).getVisualOrderText(), false, Font.DisplayMode.SEE_THROUGH,
                LightCoordsUtil.FULL_BRIGHT, 0xFFFFFFFF, 0, 0);
        matrices.popPose();
    }

    private static void unitCube(PoseStack.Pose pose, VertexConsumer consumer, int color) {
        for (int x = 0; x <= 1; x++) {
            quad(pose, consumer, color, x, 0, 0, x, 1, 0, x, 1, 1, x, 0, 1);
        }
        for (int y = 0; y <= 1; y++) {
            quad(pose, consumer, color, 0, y, 0, 1, y, 0, 1, y, 1, 0, y, 1);
        }
        for (int z = 0; z <= 1; z++) {
            quad(pose, consumer, color, 0, 0, z, 1, 0, z, 1, 1, z, 0, 1, z);
        }
    }

    /** One quad from the coordinates of its four corners, in order around it. */
    private static void quad(PoseStack.Pose pose, VertexConsumer consumer, int color, float... corners) {
        for (int i = 0; i < corners.length; i += 3) {
            consumer.addVertex(pose, corners[i], corners[i + 1], corners[i + 2]).setColor(color);
        }
    }

    protected void drawRight(GuiGraphicsExtractor context, List<String> strings, Minecraft client) {
        for (int i = 0; i < strings.size(); i++) {
            String text = strings.get(i);
            if (text == null || text.isEmpty()) {
                continue;
            }
            context.pose().pushMatrix();
            int width = client.font.width(text);

            context.pose().translate(client.getWindow().getGuiScaledWidth() - width - LEFT_PADDING,
                    25 + i * (client.font.lineHeight + 1));
            context.fill(-1, -1, width, client.font.lineHeight, -1873784752);
            context.text(client.font, text, 0, 0, -2039584, false);

            context.pose().popMatrix();
        }
    }

    protected Drawable createDrawable(int color, String message, int duration) {
        return new Drawable(color, message, Util.getMillis() + (long) duration);
    }

    @Environment(EnvType.CLIENT)
    public enum ElementType {
        MARKER,
        OUTLINE,
        BOX
    }

    @Environment(EnvType.CLIENT)
    public static class Drawable {
        public int color;
        public String message;
        public long removalTime;
        public double size;

        public Drawable(int color, String message, long removalTime) {
            this.color = color;
            this.message = message;
            this.removalTime = removalTime;
        }

        public float getRed() {
            return (float) (this.color >> 16 & 255) / 255.0F;
        }

        public float getGreen() {
            return (float) (this.color >> 8 & 255) / 255.0F;
        }

        public float getBlue() {
            return (float) (this.color & 255) / 255.0F;
        }

        public float getAlpha() {
            return (float) (this.color >> 24 & 255) / 255.0F;
        }
    }

    @Environment(EnvType.CLIENT)
    public static class ElementBuilder {

        private final Consumer<OccaDebugRequest> requestConsumer;

        private ElementType type;
        private int color;
        private String message;
        private int duration;
        private Consumer<Drawable> consumer;
        private boolean force;

        public ElementBuilder(Consumer<OccaDebugRequest> requestConsumer) {
            this.requestConsumer = requestConsumer;

            this.type = ElementType.MARKER;
            this.color = 0xFFFFFF;
            this.message = "";
            this.duration = 100;
            this.consumer = null;
            this.force = false;
        }

        public ElementBuilder type(ElementType type) {
            this.type = type;
            return this;
        }

        public ElementBuilder color(int color) {
            this.color = color;
            return this;
        }

        public ElementBuilder color(int r, int g, int b) {
            this.color = Color.ofRGBA(r, g, b, 100).getColor();
            return this;
        }

        public ElementBuilder color(Color color) {
            this.color = color.getColor();
            return this;
        }

        public ElementBuilder message(String message) {
            this.message = message;
            return this;
        }

        public ElementBuilder duration(int duration) {
            this.duration = duration;
            return this;
        }

        public ElementBuilder consumer(Consumer<Drawable> consumer) {
            this.consumer = consumer;
            return this;
        }

        public ElementBuilder force(boolean force) {
            this.force = force;
            return this;
        }

        public void create(BlockPos pos) {
            this.requestConsumer.accept(
                    new OccaDebugRequest(pos, this.type, this.color, this.message, this.duration, this.consumer,
                            this.force));
        }

    }

    public record OccaDebugRequest(BlockPos pos, ElementType type, int color, String message, int duration,
                                   Consumer<Drawable> consumer, boolean force) {
    }

}
