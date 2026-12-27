package fr.lacaleche.glue.testmod.render.block.entity;

import fr.lacaleche.glue.client.events.RenderEvents;

import java.util.ArrayList;
import java.util.List;

/**
 * What block entity renderers draw over the finished world, where
 * {@link fr.lacaleche.glue.client.shader.GluePipeline#wrap()} and
 * {@link fr.lacaleche.glue.client.shader.bloom.Bloom#capture} work. A renderer adds it as it submits; it is drawn,
 * once, as the same frame fires {@link RenderEvents#WORLD_COMPOSITED}.
 *
 * <p>The camera's model-view is the same at both times, so a copy of the submitted pose places the geometry.</p>
 */
public final class WorldEffects {

    private static final List<Runnable> PENDING = new ArrayList<>();

    private WorldEffects() {
    }

    public static void register() {
        RenderEvents.WORLD_COMPOSITED.register(WorldEffects::draw);
    }

    static void add(Runnable effect) {
        PENDING.add(effect);
    }

    private static void draw() {
        PENDING.forEach(Runnable::run);
        PENDING.clear();
    }
}
