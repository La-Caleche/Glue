package fr.lacaleche.glue.testmod.gametest;

import fr.lacaleche.glue.compat.RenderCompat;
import net.irisshaders.iris.api.v0.IrisApi;

/** The shader pack the Iris profile draws the world with. The other profiles have none. */
public final class ShaderPack {

    private ShaderPack() {
    }

    /** Whether Iris is set to draw with a pack. */
    public static boolean wanted() {
        return RenderCompat.HAS_IRIS && IrisApi.getInstance().getConfig().areShadersEnabled();
    }

    /**
     * Fails when a pack is wanted and the world is drawn without: Iris goes back to the game's own rendering when the
     * pack is missing or broken, and every scenario would then pass for nothing.
     */
    static void requireActive() {
        if (!wanted() || RenderCompat.isIrisShaderEnabled()) return;

        throw new AssertionError("Iris draws without the shader pack config/iris.properties names. Its error is in the"
                + " log; without a pack to put in shaderpacks/, set enableShaders=false there");
    }
}
