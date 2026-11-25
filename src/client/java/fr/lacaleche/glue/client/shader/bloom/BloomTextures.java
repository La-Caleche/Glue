package fr.lacaleche.glue.client.shader.bloom;

import fr.lacaleche.glue.client.render.gl.SavedGlState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/** The float textures and framebuffers the bloom draws into, the game's own targets being 8-bit only. */
@Environment(EnvType.CLIENT)
final class BloomTextures {

    private BloomTextures() {
    }

    /** An RGBA16F texture, filtered linearly and clamped at its edges. */
    static int create(int width, int height) {
        SavedGlState state = SavedGlState.save();
        try {
            int texture = GL11.glGenTextures();
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, width, height, 0, GL11.GL_RGBA, GL11.GL_FLOAT,
                    (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            return texture;
        } finally {
            state.restore();
        }
    }

    /** A framebuffer with {@code texture} as its only attachment; 0, deleted, if the driver refuses it. */
    static int framebuffer(int texture) {
        SavedGlState state = SavedGlState.save();
        try {
            int framebuffer = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE) return framebuffer;
            GL30.glDeleteFramebuffers(framebuffer);
            return 0;
        } finally {
            state.restore();
        }
    }
}
