package fr.lacaleche.glue.compat;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.backend.opengl.GlTexture;
import fr.lacaleche.glue.Glue;
import net.fabricmc.loader.api.FabricLoader;
import net.irisshaders.iris.api.v0.IrisApi;
import net.irisshaders.iris.api.v0.IrisProgram;
import net.irisshaders.iris.vertices.ImmediateState;
import org.jetbrains.annotations.ApiStatus;

import java.util.function.Supplier;

public class RenderCompat {

    public static final boolean HAS_IRIS = FabricLoader.getInstance().isModLoaded("iris")
            || FabricLoader.getInstance().isModLoaded("oculus");

    private static final String IRIS_CLASS = "net.irisshaders.iris.Iris";

    // Per-frame cache for Iris depth IDs. -2 = not yet resolved this frame, -1 = unavailable.
    private static int cachedIrisMainDepthId = -2;
    private static int cachedIrisSceneDepthId = -2;
    private static int cachedIrisOpaqueDepthId = -2;

    /** Forgets the ids of the last frame; called as each level frame begins. */
    public static void resetFrameCache() {
        cachedIrisMainDepthId = -2;
        cachedIrisSceneDepthId = -2;
        cachedIrisOpaqueDepthId = -2;
    }

    public static void assignIrisProgram(RenderPipeline pipeline, String programName) {
        if (!HAS_IRIS) return;
        try {
            IrisApi.getInstance().assignPipeline(pipeline, IrisProgram.valueOf(programName));
        } catch (Exception e) {
            Glue.LOGGER.warn("[Glue] Failed to register pipeline with Iris: {}", e.getMessage());
        }
    }

    public static boolean isIrisShaderEnabled() {
        return HAS_IRIS && IrisApi.getInstance().isShaderPackInUse();
    }

    public static boolean isRenderingShadowPass() {
        return HAS_IRIS && IrisApi.getInstance().isRenderingShadowPass();
    }

    public static boolean isIrisBypassing() {
        return HAS_IRIS && ImmediateState.bypass;
    }

    public static void withIrisBypass(Runnable action) {
        if (!HAS_IRIS) {
            action.run();
            return;
        }
        boolean wasBypassed = ImmediateState.bypass;
        ImmediateState.bypass = true;
        try {
            action.run();
        } finally {
            ImmediateState.bypass = wasBypassed;
        }
    }

    /**
     * Runs {@code action}, in which render types and buffers keep the vertex format their pipeline declares. While the
     * level is drawn under a shader pack, Iris lengthens the vertices of blocks and entities for the pack's programs,
     * and a draw that bypasses Iris would read them at the wrong places. Render thread.
     */
    @ApiStatus.Internal
    public static <T> T withDeclaredVertexFormats(Supplier<T> action) {
        if (!HAS_IRIS) return action.get();

        boolean wasRenderingLevel = ImmediateState.isRenderingLevel;
        ImmediateState.isRenderingLevel = false;
        try {
            return action.get();
        } finally {
            ImmediateState.isRenderingLevel = wasRenderingLevel;
        }
    }

    public static void withIrisFullBypass(Runnable action) {
        if (!HAS_IRIS) {
            action.run();
            return;
        }
        boolean wasBypassed = ImmediateState.bypass;
        boolean wasSafe = ImmediateState.safeToMultiply;
        ImmediateState.bypass = true;
        ImmediateState.safeToMultiply = true;
        try {
            action.run();
        } finally {
            ImmediateState.bypass = wasBypassed;
            ImmediateState.safeToMultiply = wasSafe;
        }
    }

    private static Object getIrisPipeline() {
        Object mgr = ModCompatManager.getSingleton("iris", IRIS_CLASS, "getPipelineManager", false);
        if (mgr == null) return null;
        return ModCompatManager.invokeRuntime(mgr, "getPipelineNullable", false, new Class[0], new Object[0], Object.class, null);
    }

    private static Object getRenderTargets() {
        Object pipeline = getIrisPipeline();
        if (pipeline == null) return null;
        return ModCompatManager.getFieldValue(pipeline, pipeline.getClass().getName(), "renderTargets", true, Object.class, null);
    }

    private static int readDepthGlId(String getter) {
        Object rts = getRenderTargets();
        if (rts == null) return -1;
        Object texture = ModCompatManager.invokeRuntime(rts, getter, false, new Class[0], new Object[0], Object.class, null);
        return texture instanceof GlTexture glTexture ? glTexture.glId() : -1;
    }

    /** The GL id of the depth the pack draws the world with, the hand included. -1 when no pack is active. */
    public static int getIrisMainDepthGlId() {
        if (!HAS_IRIS) return -1;
        if (cachedIrisMainDepthId == -2) cachedIrisMainDepthId = readDepthGlId("getDepthTexture");
        return cachedIrisMainDepthId;
    }

    /** The GL id of the pack's depth copied before the hand was drawn. -1 when no pack is active. */
    public static int getIrisSceneDepthGlId() {
        if (!HAS_IRIS) return -1;
        if (cachedIrisSceneDepthId == -2) cachedIrisSceneDepthId = readDepthGlId("getDepthTextureNoHand");
        return cachedIrisSceneDepthId;
    }

    /**
     * The GL id of the pack's depth copied before translucent geometry was drawn ({@code depthtex1}):
     * the opaque scene, with every pane and water surface left out. -1 when no pack is active.
     */
    public static int getIrisOpaqueDepthGlId() {
        if (!HAS_IRIS) return -1;
        if (cachedIrisOpaqueDepthId == -2) cachedIrisOpaqueDepthId = readDepthGlId("getDepthTextureNoTranslucents");
        return cachedIrisOpaqueDepthId;
    }

    public static Object[] getIrisRenderTargetArray() {
        if (!HAS_IRIS) return null;
        Object rts = getRenderTargets();
        if (rts == null) return null;
        return ModCompatManager.getFieldValue(rts, rts.getClass().getName(), "targets", true, Object[].class, null);
    }

    private static Integer readInt(Object target, String getter) {
        return ModCompatManager.invokeRuntime(target, getter, false, new Class[0], new Object[0], Integer.class, null);
    }

    public static int[] getIrisTargetTextures(Object target, String name) {
        if (!HAS_IRIS || target == null) return null;
        try {
            Integer mainId = readInt(target, "getMainTexture");
            Integer altId = readInt(target, "getAltTexture");
            Integer width = readInt(target, "getWidth");
            Integer height = readInt(target, "getHeight");

            if (mainId == null || altId == null || width == null || height == null) return null;
            return new int[]{mainId, altId, width, height};
        } catch (Exception e) {
            Glue.LOGGER.warn("[Glue] Failed to read Iris target: {}", name, e);
            return null;
        }
    }
}
