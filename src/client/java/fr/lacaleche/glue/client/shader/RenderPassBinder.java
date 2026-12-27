package fr.lacaleche.glue.client.shader;

import com.mojang.renderpearl.api.commands.RenderPass;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.function.IntConsumer;

/**
 * What one {@link net.minecraft.client.renderer.rendertype.RenderType} from {@link GluePipeline#createRenderType} adds
 * to the draw of its batch in a {@link GluePipeline#wrap() wrap}: uniform blocks and textures, or instances. The caller
 * owns the buffers and textures it binds, and has filled them before the batch ends: the pass is open here, and the
 * game uploads, copies and clears nothing then.
 */
@Environment(EnvType.CLIENT)
@FunctionalInterface
public interface RenderPassBinder {

    /** Binds on {@code pass}, after the pipeline, the game's uniforms and the type's textures, which it may replace. */
    void bind(RenderPass pass);

    /**
     * Draws the bound batch: once, unless overridden to draw it as instances or in several calls.
     *
     * @param instances draws the whole batch, as many times over as it is given
     */
    default void draw(RenderPass pass, IntConsumer instances) {
        instances.accept(1);
    }
}
