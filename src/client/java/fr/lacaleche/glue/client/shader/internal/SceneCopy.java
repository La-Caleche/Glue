package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.opengl.GlTextureView;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import fr.lacaleche.glue.client.render.gl.SavedGlState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/**
 * A copy of one of the scene's attachments that a shader can sample while the live one stays attached to the
 * target it draws into. It is a raw GL blit: the copy is asked for inside an open render pass, where Blaze3D's
 * texture copy refuses to run. Made at a frame's first request, and reallocated when the source changes.
 *
 * <p><strong>Internal:</strong> owned by {@link fr.lacaleche.glue.client.shader.ShaderContext}.</p>
 */
@Environment(EnvType.CLIENT)
public abstract class SceneCopy {

    private final String label;
    private final TextureFormat format;
    private final int attachment;
    private final int blitMask;
    private final int filter;
    private final int drawBuffer;
    private int textureId;
    private int width;
    private int height;
    private int internalFormat;
    private int readFbo;
    private int drawFbo;
    private @Nullable GpuTextureView view;
    private boolean copiedThisFrame;
    private boolean copied;

    /** The copy's label and format, the attachment it blits, its blit mask, filter and draw buffer. */
    protected SceneCopy(String label, TextureFormat format, int attachment, int blitMask, int filter, int drawBuffer) {
        this.label = label;
        this.format = format;
        this.attachment = attachment;
        this.blitMask = blitMask;
        this.filter = filter;
        this.drawBuffer = drawBuffer;
    }

    /** Copies {@code sourceTextureId} the first time it is asked for in a frame; null when the copy failed. */
    public @Nullable GpuTextureView copy(int sourceTextureId) {
        RenderSystem.assertOnRenderThread();
        if (copiedThisFrame) return copied ? view : null;

        copiedThisFrame = true;
        copied = false;
        SavedGlState saved = SavedGlState.save();
        try {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTextureId);
            int sourceWidth = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int sourceHeight = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            int sourceFormat = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (sourceWidth <= 0 || sourceHeight <= 0) return null;
            if (textureId == 0 || sourceWidth != width || sourceHeight != height || sourceFormat != internalFormat)
                allocate(sourceWidth, sourceHeight, sourceFormat);
            blit(sourceTextureId);
            copied = true;
        } finally {
            saved.restore();
        }
        return view;
    }

    public void endFrame() {
        copiedThisFrame = false;
    }

    public void cleanup() {
        deleteTexture();
        if (readFbo != 0) GL30.glDeleteFramebuffers(readFbo);
        if (drawFbo != 0) GL30.glDeleteFramebuffers(drawFbo);
        readFbo = 0;
        drawFbo = 0;
        copiedThisFrame = false;
    }

    /** Sets the bound copy's storage, and any parameter of its own, for a source of {@code sourceFormat}. */
    protected abstract void storage(int newWidth, int newHeight, int sourceFormat);

    /** Sets the state the blit reads and writes through, once the read and draw framebuffers are bound. */
    protected abstract void beforeBlit();

    /** Sets up the read framebuffer once it is made; nothing by default. */
    protected void readFramebufferMade(int framebuffer) {
    }

    private void blit(int sourceTextureId) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
        GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, sourceTextureId, 0);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        beforeBlit();
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, blitMask, GL11.GL_NEAREST);
        GL30.glFramebufferTexture2D(GL30.GL_READ_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, 0, 0);
    }

    private void allocate(int newWidth, int newHeight, int newFormat) {
        deleteTexture();
        width = newWidth;
        height = newHeight;
        internalFormat = newFormat;

        textureId = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, textureId);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, filter);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        storage(newWidth, newHeight, newFormat);

        if (readFbo == 0) {
            readFbo = GL30.glGenFramebuffers();
            readFramebufferMade(readFbo);
        }
        if (drawFbo == 0) {
            drawFbo = GL30.glGenFramebuffers();
        }
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        GL11.glDrawBuffer(drawBuffer);
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, attachment, GL11.GL_TEXTURE_2D, textureId, 0);

        view = new CopyView(new CopyTexture(textureId, label, format, newWidth, newHeight));
    }

    private void deleteTexture() {
        // Vanilla's view count deletes the id once, through GlStateManager so its binding cache stays right.
        if (view != null) {
            view.close();
            view.texture().close();
        } else if (textureId != 0) {
            GL11.glDeleteTextures(textureId);
        }
        textureId = 0;
        view = null;
    }

    /** Wraps the copy for {@code RenderPass.bindSampler}; its filter and wrap modes are set once, in GL. */
    private static final class CopyTexture extends GlTexture {

        private CopyTexture(int id, String label, TextureFormat format, int width, int height) {
            super(GpuTexture.USAGE_TEXTURE_BINDING, label, format, width, height, 1, 1, id);
            this.modesDirty = false;
        }
    }

    private static final class CopyView extends GlTextureView {

        private CopyView(GlTexture texture) {
            super(texture, 0, 1);
        }
    }
}
