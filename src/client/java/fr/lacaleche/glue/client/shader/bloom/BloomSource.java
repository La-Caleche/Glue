package fr.lacaleche.glue.client.shader.bloom;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;

/**
 * The frame's glowing light: a float texture of the world's size. It is cleared on the frame's first capture, so a
 * frame with none neither clears nor reads it.
 */
@Environment(EnvType.CLIENT)
final class BloomSource {

    private @Nullable RenderTarget light;
    private boolean captured;

    /** Where a capture draws: this light, tested against the depth of {@code world}. */
    RenderPassDescriptor open(RenderTarget world) {
        if (!captured) {
            resize(world.width, world.height);
            RenderSystem.getDevice().createCommandEncoder().clearColorTexture(light.getColorTexture(), new Vector4f());
            captured = true;
        }
        return RenderPassDescriptor.builder(() -> "Glue bloom")
                .withColorAttachment(light.getColorTextureView())
                .withDepthAttachment(world.getDepthTextureView())
                .build();
    }

    boolean captured() {
        return captured;
    }

    void endFrame() {
        captured = false;
    }

    /** The texture's GL id, 0 before the first capture. */
    int glId() {
        return light == null ? 0 : FramebufferHelper.getColorTextureId(light);
    }

    int width() {
        return light.width;
    }

    int height() {
        return light.height;
    }

    private void resize(int width, int height) {
        if (light == null) light = new TextureTarget("Glue bloom source", width, height, Bloom.FORMAT, null);
        else if (light.width != width || light.height != height) light.resize(width, height);
    }

    void cleanup() {
        if (light != null) light.destroyBuffers();
        light = null;
        captured = false;
    }
}
