package fr.lacaleche.glue.client.render.gl;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.util.Arrays;

/**
 * A snapshot of the OpenGL state a raw GL pass may touch, restored afterwards.
 *
 * <p>Minecraft caches GL state on the CPU side and skips calls it believes redundant, so a pass that
 * calls GL directly must leave the context, and that cache, as it found them. Wrap the pass:</p>
 *
 * <pre>{@code
 * SavedGlState saved = SavedGlState.save();
 * try {
 *     // bind, draw
 * } finally {
 *     saved.restore();
 * }
 * }</pre>
 *
 * <p>The snapshot covers the program, read and draw framebuffers and draw buffers, read buffer,
 * vertex array and array buffer, blend, depth, cull, scissor, colour masks, viewport, clear colour,
 * the active texture unit, and the 2D texture and sampler object bound on units 0 to 12. A pass that
 * binds a 2D-array or 3D texture, or any texture on a higher unit, saves those units with
 * {@link SavedTextureBindings}; anything else a pass changes, it restores itself. Save and restore on
 * the render thread, around the pass only.</p>
 *
 * <p>Saving also unbinds the sampler objects of those units. The game leaves its own bound, and they
 * would replace the filter and wrap modes a raw pass set on its textures.</p>
 */
@Environment(EnvType.CLIENT)
public final class SavedGlState {

    /**
     * Number of texture units saved and restored, covering units 0..12, enough for passes that bind
     * up to unit 12. Vanilla and Sodium rebind their samplers unconditionally, so this is defence
     * for consumer mods and Iris, which may leave a high unit active across a pass.
     */
    private static final int TEXTURE_UNITS = 13;

    /**
     * How many texture units {@link GlStateManager} mirrors in its redundancy cache (indices
     * 0..11). Higher units exist at the GL level, but the manager's texture-state array has exactly
     * this many slots, so binding a higher unit <em>through</em> it indexes past the array
     * ({@link ArrayIndexOutOfBoundsException}). {@link #restore()} routes those units through raw
     * GL instead, where there is no cache to keep truthful anyway.
     */
    private static final int MANAGED_TEXTURE_UNITS = 12;

    /** How many draw buffers have a blend switch and a colour mask of their own, in {@link GlStateManager} too. */
    private static final int DRAW_BUFFERS = 8;

    /** A never-rendered scratch texture used as a throwaway bind target; one per process. */
    private static int scratchTex = -1;

    private final int program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
    private final int drawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
    private final int readFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
    private final int[] drawBuffers = readDrawBuffers();
    private final int readBuffer = GL11.glGetInteger(GL11.GL_READ_BUFFER);
    private final int vao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
    private final int arrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
    private final boolean[] blend = new boolean[DRAW_BUFFERS];
    private final int blendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
    private final int blendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
    private final int blendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
    private final int blendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
    private final int blendEquationRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
    private final int blendEquationAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
    private final boolean depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
    private final boolean depthWrite = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
    private final int depthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
    private final boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
    private final boolean scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
    /** Each draw buffer's mask, in the bits {@link GlStateManager} takes: red is 1, green 2, blue 4, alpha 8. */
    private final int[] colorMasks = new int[DRAW_BUFFERS];
    private final int[] viewport = new int[4];
    private final int[] scissorBox = new int[4];
    private final float[] clearColor = new float[4];
    private final int activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
    private final int[] textures = new int[TEXTURE_UNITS];
    private final int[] samplers = new int[TEXTURE_UNITS];

    private SavedGlState() {
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, scissorBox);
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, clearColor);

        int[] mask = new int[4];
        for (int buffer = 0; buffer < DRAW_BUFFERS; buffer++) {
            blend[buffer] = GL30.glIsEnabledi(GL11.GL_BLEND, buffer);
            GL30.glGetIntegeri_v(GL11.GL_COLOR_WRITEMASK, buffer, mask);
            for (int channel = 0; channel < mask.length; channel++) {
                if (mask[channel] != 0) colorMasks[buffer] |= 1 << channel;
            }
        }

        for (int unit = 0; unit < TEXTURE_UNITS; unit++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            textures[unit] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            samplers[unit] = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
            if (samplers[unit] != 0) GL33.glBindSampler(unit, 0);
        }
        GL13.glActiveTexture(activeTexture);
    }

    /** The draw framebuffer bound when the snapshot was taken. */
    public int drawFramebuffer() {
        return this.drawFbo;
    }

    /** Captures the current state. Call on the render thread, right before the pass. */
    public static SavedGlState save() {
        return new SavedGlState();
    }

    /**
     * Restores the snapshot <em>and</em> keeps Blaze3D's CPU-side state cache truthful.
     *
     * <p>Draws issued through vanilla pipelines between {@link #save()} and here (re-renders from
     * another point of view, shadow bakes) update {@link GlStateManager}'s redundancy cache.
     * Restoring the cached states with raw GL would leave that cache describing the pass's final
     * state while the context holds the saved one; the next pipeline application then skips
     * "already set" state and renders with the wrong one. Symptom of exactly that: the GUI's cached
     * item-icon pre-renders coming out black for every icon first drawn after such a pass.</p>
     *
     * <p>So every state {@code GlStateManager} caches (depth, blend, cull, scissor enable, colour
     * masks, active texture, per-unit 2D bindings) is restored through it, forced past the redundancy
     * check by setting a throwaway value first. The read and draw framebuffers are bound with raw GL and
     * then through it, which keeps its record without a throwaway bind. Uncached state (program, VAO,
     * draw/read buffers, viewport, scissor box, sampler objects, clear colour) stays raw.</p>
     */
    public void restore() {
        GL20.glUseProgram(program);
        bindFramebufferSynced(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
        bindFramebufferSynced(GL30.GL_READ_FRAMEBUFFER, readFbo);
        // The game leaves the window's framebuffer bound between passes, whose GL_BACK only glDrawBuffer takes.
        if (drawBuffers.length == 1) GL11.glDrawBuffer(drawBuffers[0]);
        else GL20.glDrawBuffers(drawBuffers);
        GL11.glReadBuffer(readBuffer);
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, arrayBuffer);

        if (depth) {
            GlStateManager._disableDepthTest();
            GlStateManager._enableDepthTest();
        } else {
            GlStateManager._enableDepthTest();
            GlStateManager._disableDepthTest();
        }
        GlStateManager._depthFunc(depthFunc == GL11.GL_ALWAYS ? GL11.GL_LEQUAL : GL11.GL_ALWAYS);
        GlStateManager._depthFunc(depthFunc);
        GlStateManager._depthMask(!depthWrite);
        GlStateManager._depthMask(depthWrite);

        boolean savedIsOnes = blendSrcRgb == GL11.GL_ONE && blendDstRgb == GL11.GL_ONE
                && blendSrcAlpha == GL11.GL_ONE && blendDstAlpha == GL11.GL_ONE;
        if (savedIsOnes) {
            GlStateManager._blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA,
                    GL11.GL_ONE, GL11.GL_ZERO);
        } else {
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ONE);
        }
        GlStateManager._blendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
        int otherEquation = blendEquationRgb == GL14.GL_MAX ? GL14.GL_MIN : GL14.GL_MAX;
        GlStateManager._blendEquationSeparate(otherEquation, otherEquation);
        GlStateManager._blendEquationSeparate(blendEquationRgb, blendEquationAlpha);
        for (int buffer = 0; buffer < DRAW_BUFFERS; buffer++) {
            if (blend[buffer]) {
                GlStateManager._disableBlend(buffer);
                GlStateManager._enableBlend(buffer);
            } else {
                GlStateManager._enableBlend(buffer);
                GlStateManager._disableBlend(buffer);
            }
            GlStateManager._colorMask(buffer, colorMasks[buffer] ^ 1);
            GlStateManager._colorMask(buffer, colorMasks[buffer]);
        }

        if (cull) {
            GlStateManager._disableCull();
            GlStateManager._enableCull();
        } else {
            GlStateManager._enableCull();
            GlStateManager._disableCull();
        }
        if (scissor) {
            GlStateManager._disableScissorTest();
            GlStateManager._enableScissorTest();
        } else {
            GlStateManager._enableScissorTest();
            GlStateManager._disableScissorTest();
        }
        GL11.glScissor(scissorBox[0], scissorBox[1], scissorBox[2], scissorBox[3]);
        GL11.glClearColor(clearColor[0], clearColor[1], clearColor[2], clearColor[3]);

        for (int unit = 0; unit < TEXTURE_UNITS; unit++) {
            GL33.glBindSampler(unit, samplers[unit]);
        }

        // Units beyond GlStateManager's cache: restore with raw GL. Routing them through the
        // manager would index past its texture-state array. Done first so the managed loop below
        // runs last and leaves the manager's active-unit cache and the context in agreement.
        for (int unit = MANAGED_TEXTURE_UNITS; unit < textures.length; unit++) {
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, textures[unit]);
        }

        // The manager skips a switch to the unit it believes active, which the context may have left. Switching
        // the context first makes them agree, so each _bindTexture lands on the unit the cache records it against.
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        for (int unit = 0; unit < MANAGED_TEXTURE_UNITS; unit++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
            GlStateManager._bindTexture(textures[unit] == 0 ? scratchTexture() : 0);
            GlStateManager._bindTexture(textures[unit]);
        }
        GlStateManager._activeTexture(activeTexture);
        GL11.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
    }

    /**
     * Binds {@code fbo} with raw GL, so the context holds it whatever the cache believes, then through
     * {@link GlStateManager}, which records it and binds again only when its record was stale.
     */
    private static void bindFramebufferSynced(int target, int fbo) {
        GL30.glBindFramebuffer(target, fbo);
        GlStateManager._glBindFramebuffer(target, fbo);
    }

    private static int scratchTexture() {
        if (scratchTex == -1) scratchTex = GlStateManager._genTexture();
        return scratchTex;
    }

    private static int[] readDrawBuffers() {
        int count = Math.min(GL11.glGetInteger(GL20.GL_MAX_DRAW_BUFFERS), DRAW_BUFFERS);
        int[] buffers = new int[count];
        for (int index = 0; index < count; index++) {
            buffers[index] = GL11.glGetInteger(GL20.GL_DRAW_BUFFER0 + index);
        }
        int used = count;
        while (used > 1 && buffers[used - 1] == GL11.GL_NONE) used--;
        return Arrays.copyOf(buffers, used);
    }
}
