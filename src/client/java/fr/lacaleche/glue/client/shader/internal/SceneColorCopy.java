package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.textures.TextureFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/**
 * A copy of the scene colour, in RGBA8 and filtered linearly, for a shader that samples what lies behind it.
 *
 * <p><strong>Internal:</strong> owned by {@link fr.lacaleche.glue.client.shader.ShaderContext}.</p>
 */
@Environment(EnvType.CLIENT)
public final class SceneColorCopy extends SceneCopy {

    public SceneColorCopy() {
        super("glue scene colour copy", TextureFormat.RGBA8, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_COLOR_BUFFER_BIT,
                GL11.GL_LINEAR, GL30.GL_COLOR_ATTACHMENT0);
    }

    @Override
    protected void storage(int newWidth, int newHeight, int sourceFormat) {
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, newWidth, newHeight, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
    }

    @Override
    protected void beforeBlit() {
        GL11.glReadBuffer(GL30.GL_COLOR_ATTACHMENT0);
        GL11.glColorMask(true, true, true, true);
    }
}
