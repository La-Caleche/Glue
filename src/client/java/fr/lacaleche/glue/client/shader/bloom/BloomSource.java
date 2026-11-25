package fr.lacaleche.glue.client.shader.bloom;

import fr.lacaleche.glue.client.render.gl.SavedGlState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The frame's glowing light: a window-sized RGBA16F texture with a framebuffer of its own. It is cleared on the
 * frame's first capture, so a frame with none neither clears nor reads it.
 */
@Environment(EnvType.CLIENT)
final class BloomSource {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/shader");

    private int texture;
    private int framebuffer;
    private int width;
    private int height;
    private boolean captured;
    private boolean refusalReported;

    /** Readies the buffer for a capture, sized to the window and cleared if it is the frame's first; false if none. */
    boolean open() {
        if (captured) return framebuffer != 0;
        Minecraft minecraft = Minecraft.getInstance();
        resize(minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight());
        if (framebuffer == 0) return false;
        SavedGlState state = SavedGlState.save();
        try {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL11.glColorMask(true, true, true, true);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glClearColor(0f, 0f, 0f, 0f);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
        } finally {
            state.restore();
        }
        captured = true;
        return true;
    }

    boolean captured() {
        return captured;
    }

    void endFrame() {
        captured = false;
    }

    int texture() {
        return texture;
    }

    int framebuffer() {
        return framebuffer;
    }

    int width() {
        return width;
    }

    int height() {
        return height;
    }

    private void resize(int newWidth, int newHeight) {
        if (framebuffer != 0 && newWidth == width && newHeight == height) return;
        cleanup();
        if (refusalReported) return;
        width = newWidth;
        height = newHeight;
        texture = BloomTextures.create(width, height);
        framebuffer = BloomTextures.framebuffer(texture);
        if (framebuffer == 0) {
            refusalReported = true;
            LOGGER.warn("[Glue] The driver refuses a float colour framebuffer: no bloom this session");
            cleanup();
        }
    }

    void cleanup() {
        if (framebuffer != 0) GL30.glDeleteFramebuffers(framebuffer);
        if (texture != 0) GL11.glDeleteTextures(texture);
        framebuffer = 0;
        texture = 0;
        width = 0;
        height = 0;
        captured = false;
    }
}
