package fr.lacaleche.glue.gametest;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

/** Lazily installed once by a client-thread frame wait; no event listener is retained per test. */
final class WorldFrames {

    private static int count;

    static {
        LevelRenderEvents.END_MAIN.register(context -> count++);
    }

    private WorldFrames() {
    }

    static int count() {
        return count;
    }
}
