package fr.lacaleche.glue.client.events;

import fr.lacaleche.glue.consumer.QuadConsumer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;

public class RenderEvents {

    /** Material-capture teardown: closes the G-buffer window and restores blend state Lumos then reads. */
    public static final Identifier PHASE_CAPTURE =
            Identifier.fromNamespaceAndPath("glue", "capture");
    /** Deferred lighting: composites Lumos into the frame before any consumer post-processing sees it. */
    public static final Identifier PHASE_LIGHTING =
            Identifier.fromNamespaceAndPath("glue", "lighting");
    /** Bloom: adds the frame's glow halo, emitted light that the lighting phase never lights. */
    public static final Identifier PHASE_BLOOM =
            Identifier.fromNamespaceAndPath("glue", "bloom");

    /**
     * The HUD is being extracted, after its hotbar and boss bars and before its chat and titles; not fired while the HUD
     * is hidden. The world is not drawn yet: {@link fr.lacaleche.glue.client.utils.FrameMatrices} still holds
     * the last frame's matrices.
     */
    public static final Event<Consumer<GuiGraphicsExtractor>> RENDER_HUD = EventFactory.createArrayBacked(
            Consumer.class,
            listeners -> guiContext -> {
                for (Consumer<GuiGraphicsExtractor> listener : listeners) {
                    listener.accept(guiContext);
                }
            }
    );

    /**
     * The HUD has been extracted, or skipped when it is hidden: what a listener adds shows over it and under any
     * screen, in the whole window's GUI space. As early in the frame as {@link #RENDER_HUD}.
     */
    public static final Event<QuadConsumer<GuiGraphicsExtractor, Float, Integer, Integer>> MAIN_RENDER = EventFactory.createArrayBacked(
            QuadConsumer.class,
            listeners -> (guiContext, tickDelta, screenWidth, screenHeight) -> {
                for (QuadConsumer<GuiGraphicsExtractor, Float, Integer, Integer> listener : listeners) {
                    listener.accept(guiContext, tickDelta, screenWidth, screenHeight);
                }
            }
    );

    /**
     * The world is drawn, {@link #WORLD_COMPOSITED} included; the hand and the screen effects are not yet, and the main
     * target still holds the world's depth. For what processes the finished image, in raw GL or in passes of its own:
     * the camera's model-view is gone, and a {@link fr.lacaleche.glue.client.shader.GluePipeline} can no longer wrap.
     * Render thread, once per level frame.
     */
    public static final Event<Runnable> POST_WORLD_RENDER = EventFactory.createArrayBacked(
            Runnable.class,
            listeners -> () -> {
                for (Runnable listener : listeners) {
                    listener.run();
                }
            }
    );

    /**
     * The world's image is whole: the level's frame graph has run, improved transparency included, and an Iris shader
     * pack has written its final pass into the main target. The camera's model-view is still set and the main target
     * holds the world's depth, so what a listener draws, through a
     * {@link fr.lacaleche.glue.client.shader.GluePipeline} wrap or in passes of its own, lands in the world over
     * everything the world drew. The game's feature dispatcher still holds the level's frame: nothing can be submitted
     * from here. Render thread, once per level frame.
     */
    public static final Event<Runnable> WORLD_COMPOSITED = EventFactory.createArrayBacked(
            Runnable.class,
            listeners -> () -> {
                for (Runnable listener : listeners) {
                    listener.run();
                }
            }
    );

    static {
        // Registration order of this event is mod-init order, which is not guaranteed: a consumer that
        // depends on glue can still initialize before it. What registers on the default phase MUST see the
        // final lit frame, so pin the ordering explicitly rather than to luck: capture teardown, then
        // lighting, then bloom, then everyone else. Post effects are not here: the game draws them later.
        POST_WORLD_RENDER.addPhaseOrdering(PHASE_CAPTURE, PHASE_LIGHTING);
        POST_WORLD_RENDER.addPhaseOrdering(PHASE_LIGHTING, PHASE_BLOOM);
        POST_WORLD_RENDER.addPhaseOrdering(PHASE_BLOOM, Event.DEFAULT_PHASE);
    }
}
