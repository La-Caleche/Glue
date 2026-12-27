package fr.lacaleche.glue.client.events;

import fr.lacaleche.glue.client.debug.DebugManager;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.BlockOutlineRenderState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.ApiStatus;

/** Fires Glue's world events from Fabric's level rendering events: the one place that listens to those. */
@ApiStatus.Internal
public final class LevelEventHooks {

    private LevelEventHooks() {
    }

    /** Called by Glue's client initializer. */
    public static void register() {
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register(LevelEventHooks::beforeBlockOutline);
        LevelRenderEvents.COLLECT_SUBMITS.register(LevelEventHooks::collectSubmits);
    }

    /** Whether the game still submits its own outline. */
    private static boolean beforeBlockOutline(LevelRenderContext context, BlockOutlineRenderState outline) {
        Minecraft client = Minecraft.getInstance();
        return !DrawSelectionEvents.BLOCK.invoker().onHighlightBlock(client, client.level, cameraPosition(context),
                client.hitResult, context.poseStack(), context.submitNodeCollector());
    }

    private static void collectSubmits(LevelRenderContext context) {
        Vec3 camera = cameraPosition(context);
        DebugManager.getInstance().renderAll(context.poseStack(), context.submitNodeCollector(),
                camera.x, camera.y, camera.z);
        DebugEvents.WORLD_DEBUG.invoker().onRenderWorldDebug(context.poseStack(), context.submitNodeCollector(),
                camera.x, camera.y, camera.z);
    }

    private static Vec3 cameraPosition(LevelRenderContext context) {
        return context.levelState().cameraRenderState.pos;
    }
}
