package fr.lacaleche.glue.client.events;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.EventFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public interface DebugEvents {

    Event<BlockOutline> BLOCK_OUTLINE = EventFactory.createArrayBacked(
            BlockOutline.class,
            listeners -> (client, world, pos, blockState, camera, hitResult, matrices, collector) -> {
                for (BlockOutline listener : listeners) {
                    listener.onRenderBlockOutline(client, world, pos, blockState, camera, hitResult, matrices, collector);
                }
            });

    Event<GuiDebugLayers> GUI_DEBUG_LAYERS = EventFactory.createArrayBacked(
            GuiDebugLayers.class,
            listeners -> (guiGraphics, tickDelta, screenWidth, screenHeight) -> {
                for (GuiDebugLayers listener : listeners) {
                    listener.onRenderGuiDebug(guiGraphics, tickDelta, screenWidth, screenHeight);
                }
            });

    /**
     * The level's features are being submitted, before anything is drawn. {@code matrices} is relative to the camera,
     * whose rotation the model-view already carries.
     */
    Event<WorldDebug> WORLD_DEBUG = EventFactory.createArrayBacked(
            WorldDebug.class,
            listeners -> (matrices, collector, cameraX, cameraY, cameraZ) -> {
                for (WorldDebug listener : listeners) {
                    listener.onRenderWorldDebug(matrices, collector, cameraX, cameraY, cameraZ);
                }
            });

    Event<ParticleSpawn> PARTICLE_SPAWN = EventFactory.createArrayBacked(
            ParticleSpawn.class,
            listeners -> (particle, level, x, y, z, xSpeed, ySpeed, zSpeed) -> {
                for (ParticleSpawn listener : listeners) {
                    listener.onParticleSpawn(particle, level, x, y, z, xSpeed, ySpeed, zSpeed);
                }
            });

    @FunctionalInterface
    interface BlockOutline {
        void onRenderBlockOutline(Minecraft client, Level world, BlockPos pos, BlockState blockState, Vec3 camera,
                                  HitResult hitResult, PoseStack matrices, SubmitNodeCollector collector);
    }

    @FunctionalInterface
    interface GuiDebugLayers {
        void onRenderGuiDebug(GuiGraphicsExtractor guiGraphics, float tickDelta, int screenWidth, int screenHeight);
    }

    @FunctionalInterface
    interface WorldDebug {
        void onRenderWorldDebug(PoseStack matrices, SubmitNodeCollector collector, double cameraX, double cameraY,
                                double cameraZ);
    }

    @FunctionalInterface
    interface ParticleSpawn {
        void onParticleSpawn(Particle particle, ClientLevel level,
                             double x, double y, double z, double xSpeed, double ySpeed, double zSpeed);
    }
}
