package fr.lacaleche.glue.client.ui.internal;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.FrameBufferCache;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import com.mojang.renderpearl.backend.opengl.GlTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import java.util.Objects;

/** Registers a renderer-owned OpenGL texture without taking ownership of its storage. */
public final class BorrowedSceneTexture {

    /** A borrowed texture is only read, so no framebuffer is ever cached for it. */
    private static final FrameBufferCache NO_FRAMEBUFFERS = new FrameBufferCache();

    private final Identifier location;
    private int registeredTextureId = -1;
    private int registeredWidth = -1;
    private int registeredHeight = -1;

    public BorrowedSceneTexture(Identifier location) {
        this.location = Objects.requireNonNull(location, "location");
    }

    public Identifier location() {
        return this.location;
    }

    public void update(Minecraft client, int textureId, int width, int height) {
        if (textureId == this.registeredTextureId
                && width == this.registeredWidth
                && height == this.registeredHeight) {
            return;
        }

        this.registeredTextureId = textureId;
        this.registeredWidth = width;
        this.registeredHeight = height;
        client.getTextureManager().release(this.location);
        client.getTextureManager().register(this.location, new ExternalTexture(textureId, width, height));
    }

    public void release(Minecraft client) {
        if (this.registeredTextureId == -1) return;

        client.getTextureManager().release(this.location);
        this.registeredTextureId = -1;
        this.registeredWidth = -1;
        this.registeredHeight = -1;
    }

    private static final class ExternalTexture extends AbstractTexture {

        private ExternalTexture(int id, int width, int height) {
            ExternalGlTexture texture = new ExternalGlTexture(id, width, height);
            this.texture = texture;
            this.textureView = new ExternalTextureView(texture);
            // The filter and wrap Minecraft samples its own render targets with.
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
        }
    }

    private static final class ExternalGlTexture extends GlTexture {

        private ExternalGlTexture(int id, int width, int height) {
            super(GpuTexture.USAGE_TEXTURE_BINDING, "glue borrowed texture", GpuFormat.RGBA8_UNORM,
                    width, height, 1, 1, id, NO_FRAMEBUFFERS);
        }

        @Override
        public void close() {
            this.closed = true;
        }

        @Override
        public void removeViews() {
        }
    }

    private static final class ExternalTextureView extends GlTextureView {

        private ExternalTextureView(GlTexture texture) {
            super(texture, 0, 1, NO_FRAMEBUFFERS);
        }

        @Override
        public void close() {
        }

        @Override
        public boolean isClosed() {
            return false;
        }
    }
}
