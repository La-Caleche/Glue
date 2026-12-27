package fr.lacaleche.glue.client.shader.bloom;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.backend.opengl.GlSampler;
import fr.lacaleche.glue.client.shader.internal.FullscreenPass;
import fr.lacaleche.glue.client.utils.FramebufferHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

/**
 * Spreads the bloom source over a chain of mips and adds it to the image. Each level is half the one above, from half
 * the window down. A 13-tap filter carries the light down the chain; a tent filter then carries each level back up,
 * added onto the one above, so the narrow levels give the halo its core and the wide ones its reach. The last tent
 * draws onto the main target, scaled by one over the level count so the halo keeps the source's energy.
 */
@Environment(EnvType.CLIENT)
final class BloomPass {

    private static final int MAX_LEVELS = 6;
    private static final int MIN_LEVEL_SIZE = 8;
    private static final String DOWN = "glue_bloom_down.fsh";
    private static final String UP = "glue_bloom_up.fsh";

    private final FullscreenPass fullscreen = new FullscreenPass();
    private final int[] textures = new int[MAX_LEVELS];
    private final int[] framebuffers = new int[MAX_LEVELS];
    private final int[] widths = new int[MAX_LEVELS];
    private final int[] heights = new int[MAX_LEVELS];
    private int levels;
    private int sourceWidth;
    private int sourceHeight;

    /** Blurs {@code source} and adds it onto {@code target}. Leaves the GL state it sets: call it saved. */
    void apply(int source, int width, int height, RenderTarget target) {
        int down = fullscreen.program(DOWN);
        int up = fullscreen.program(UP);
        if (down == 0 || up == 0 || source <= 0) return;
        resize(width, height);
        if (levels == 0) return;

        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GpuSampler smooth = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        GL33.glBindSampler(0, ((GlSampler) smooth).getId());

        GL11.glDisable(GL11.GL_BLEND);
        GL20.glUseProgram(down);
        GL20.glUniform1i(fullscreen.uniform(down, "Source"), 0);
        for (int level = 0; level < levels; level++) {
            int fromWidth = level == 0 ? width : widths[level - 1];
            int fromHeight = level == 0 ? height : heights[level - 1];
            GL20.glUniform2f(fullscreen.uniform(down, "SrcTexel"), 1f / fromWidth, 1f / fromHeight);
            drawLevel(level == 0 ? source : textures[level - 1], framebuffers[level], widths[level], heights[level]);
        }

        GL11.glEnable(GL11.GL_BLEND);
        GL14.glBlendEquation(GL14.GL_FUNC_ADD);
        GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
        GL20.glUseProgram(up);
        GL20.glUniform1i(fullscreen.uniform(up, "Source"), 0);
        GL20.glUniform1f(fullscreen.uniform(up, "Scale"), 1f);
        for (int level = levels - 1; level > 0; level--) {
            GL20.glUniform2f(fullscreen.uniform(up, "SrcTexel"), 1f / widths[level], 1f / heights[level]);
            drawLevel(textures[level], framebuffers[level - 1], widths[level - 1], heights[level - 1]);
        }
        GL20.glUniform2f(fullscreen.uniform(up, "SrcTexel"), 1f / widths[0], 1f / heights[0]);
        GL20.glUniform1f(fullscreen.uniform(up, "Scale"), 1f / levels);
        drawLevel(textures[0], FramebufferHelper.getFramebufferId(target), target.width, target.height);
    }

    private void drawLevel(int from, int framebuffer, int width, int height) {
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GL20.glDrawBuffers(GL30.GL_COLOR_ATTACHMENT0);
        GL11.glViewport(0, 0, width, height);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, from);
        fullscreen.draw();
    }

    private void resize(int width, int height) {
        if (width == sourceWidth && height == sourceHeight) return;
        freeLevels();
        sourceWidth = width;
        sourceHeight = height;
        int levelWidth = width / 2;
        int levelHeight = height / 2;
        while (levels < MAX_LEVELS && Math.min(levelWidth, levelHeight) >= MIN_LEVEL_SIZE) {
            int texture = BloomTextures.create(levelWidth, levelHeight);
            int framebuffer = BloomTextures.framebuffer(texture);
            if (framebuffer == 0) {
                GL11.glDeleteTextures(texture);
                break;
            }
            textures[levels] = texture;
            framebuffers[levels] = framebuffer;
            widths[levels] = levelWidth;
            heights[levels] = levelHeight;
            levels++;
            levelWidth /= 2;
            levelHeight /= 2;
        }
    }

    private void freeLevels() {
        for (int level = 0; level < levels; level++) {
            GL30.glDeleteFramebuffers(framebuffers[level]);
            GL11.glDeleteTextures(textures[level]);
            textures[level] = 0;
            framebuffers[level] = 0;
        }
        levels = 0;
        sourceWidth = 0;
        sourceHeight = 0;
    }

    void cleanup() {
        freeLevels();
        fullscreen.cleanup();
    }
}
