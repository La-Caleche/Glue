package fr.lacaleche.glue.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;

/** What the game draws its block outline with, for other lines in the world. Render thread. */
public final class WorldLines {

    private WorldLines() {
    }

    /** Lines that blend. With improved transparency on, the game refuses the type that writes depth, so ask each frame. */
    public static RenderType type() {
        return Minecraft.getInstance().gameRenderer.useImprovedTransparency()
                ? RenderTypes.linesTranslucentNoDepthWrite()
                : RenderTypes.linesTranslucent();
    }

    /** The width to give each vertex of a line, which grows with the window. */
    public static float width() {
        return Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
    }
}
