package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;

/**
 * A copy of one of the scene's textures, which a shader can sample while it draws into the scene. Made the first
 * time a frame asks for it, in the source's size and format. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class SceneCopy {

    private final String label;
    private @Nullable GpuTexture texture;
    private @Nullable GpuTextureView view;
    private boolean current;

    public SceneCopy(String label) {
        this.label = label;
    }

    /**
     * This frame's copy, made from {@code source} if it is not yet.
     *
     * @throws IllegalStateException when the copy is still to be made and a render pass is open, since the game
     *                               copies no texture then
     */
    public GpuTextureView of(GpuTexture source) {
        if (current) return view;

        int width = source.getWidth(0);
        int height = source.getHeight(0);
        if (texture == null || texture.getWidth(0) != width || texture.getHeight(0) != height
                || texture.getFormat() != source.getFormat())
            allocate(source, width, height);
        RenderSystem.getDevice().createCommandEncoder()
                .copyTextureToTexture(source, texture, 0, 0, 0, 0, 0, width, height);
        current = true;
        return view;
    }

    /** Has the next request make a new copy. */
    public void expire() {
        current = false;
    }

    public void cleanup() {
        if (view != null) view.close();
        if (texture != null) texture.close();
        view = null;
        texture = null;
        current = false;
    }

    private void allocate(GpuTexture source, int width, int height) {
        cleanup();
        GpuDevice device = RenderSystem.getDevice();
        texture = device.createTexture(label, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                source.getFormat(), width, height, 1, 1);
        view = device.createTextureView(texture);
    }
}
