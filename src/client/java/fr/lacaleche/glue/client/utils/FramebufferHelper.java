package fr.lacaleche.glue.client.utils;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlDevice;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.frontend.FrontendGpuDevice;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.util.List;
import java.util.function.Supplier;

public class FramebufferHelper {

    public static RenderTarget resizeOrCreate(RenderTarget framebuffer, int width, int height) {
        if (framebuffer == null) {
            return new TextureTarget("SceneRenderer", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        }
        if (framebuffer.width != width || framebuffer.height != height) {
            framebuffer.resize(width, height);
        }
        return framebuffer;
    }

    /** Clears the colour, and the depth to the far plane, which is 0. */
    public static void clear(RenderTarget framebuffer, float r, float g, float b, float a) {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                framebuffer.getColorTexture(),
                new Vector4f(r, g, b, a),
                framebuffer.getDepthTexture(),
                0.0);
    }

    /**
     * Copies a rectangle of colour from one target to another. The game's own copy is right from the corner 0, 0 only:
     * elsewhere it takes the size for the far corner, and stretches.
     */
    @ApiStatus.Internal
    public static void copyColor(RenderTarget source, int sourceX, int sourceY, RenderTarget destination,
                                 int destinationX, int destinationY, int width, int height) {
        GlDevice device = glDevice();
        if (device == null) return;

        GlStateManager._disableScissorTest();
        device.directStateAccess().blitFrameBuffers(getFramebufferId(source), getFramebufferId(destination),
                sourceX, sourceY, sourceX + width, sourceY + height,
                destinationX, destinationY, destinationX + width, destinationY + height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    /** A pass that draws over what {@code target} holds, colour and depth: it clears nothing. */
    @ApiStatus.Internal
    public static RenderPassDescriptor passOver(Supplier<String> label, RenderTarget target) {
        return RenderPassDescriptor.builder(label)
                .withColorAttachment(target.getColorTextureView())
                .withDepthAttachment(target.getDepthTextureView())
                .build();
    }

    public static int getColorTextureId(RenderTarget framebuffer) {
        return glId(framebuffer.getColorTexture());
    }

    public static int getDepthTextureId(RenderTarget framebuffer) {
        return glId(framebuffer.getDepthTexture());
    }

    /** The GL framebuffer drawing into {@code target}, for a raw GL pass; -1 when there is none. */
    public static int getFramebufferId(RenderTarget target) {
        if (target == null || !(target.getColorTexture() instanceof GlTexture color)) return -1;
        GlDevice device = glDevice();
        if (device == null) return -1;
        return device.frameBufferCache().getFbo(device.directStateAccess(), List.of(color), (GlTexture) target.getDepthTexture());
    }

    private static @Nullable GlDevice glDevice() {
        return RenderSystem.getDevice() instanceof FrontendGpuDevice frontend && frontend.backend instanceof GlDevice device
                ? device : null;
    }

    private static int glId(GpuTexture texture) {
        return texture instanceof GlTexture glTexture ? glTexture.glId() : -1;
    }
}
