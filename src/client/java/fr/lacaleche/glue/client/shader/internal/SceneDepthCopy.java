package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.textures.TextureFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/**
 * A copy of the scene depth. The copy takes the source's internal format, since a depth blit refuses
 * mismatched ones.
 *
 * <p><strong>Internal:</strong> owned by {@link fr.lacaleche.glue.client.shader.ShaderContext}.</p>
 */
@Environment(EnvType.CLIENT)
public final class SceneDepthCopy extends SceneCopy {

    public SceneDepthCopy() {
        super("glue scene depth copy", TextureFormat.DEPTH32, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_DEPTH_BUFFER_BIT,
                GL11.GL_NEAREST, GL11.GL_NONE);
    }

    @Override
    protected void storage(int newWidth, int newHeight, int sourceFormat) {
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, GL11.GL_NONE);
        boolean stencil = sourceFormat == GL30.GL_DEPTH24_STENCIL8 || sourceFormat == GL30.GL_DEPTH32F_STENCIL8;
        int type = sourceFormat == GL30.GL_DEPTH24_STENCIL8 ? GL30.GL_UNSIGNED_INT_24_8
                : sourceFormat == GL30.GL_DEPTH32F_STENCIL8 ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV
                : GL11.GL_FLOAT;
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, sourceFormat, newWidth, newHeight, 0,
                stencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT, type, (ByteBuffer) null);
    }

    @Override
    protected void beforeBlit() {
        GL11.glDepthMask(true);
    }

    @Override
    protected void readFramebufferMade(int framebuffer) {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        GL11.glReadBuffer(GL11.GL_NONE);
    }
}
