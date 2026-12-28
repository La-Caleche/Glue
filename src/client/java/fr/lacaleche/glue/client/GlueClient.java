package fr.lacaleche.glue.client;

import fr.lacaleche.glue.Glue;
import fr.lacaleche.glue.client.debug.DeveloperMenu;
import fr.lacaleche.glue.client.debug.internal.Framebuffers;
import fr.lacaleche.glue.client.events.DrawSelectionEvents;
import fr.lacaleche.glue.client.events.LevelEventHooks;
import fr.lacaleche.glue.client.events.ParticleManagerEvents;
import fr.lacaleche.glue.client.registries.GlueOutlineRenderers;
import fr.lacaleche.glue.client.render.BlockRenderer;
import fr.lacaleche.glue.client.render.gizmo.WorldGizmos;
import fr.lacaleche.glue.client.render.model.GlueBlockModels;
import fr.lacaleche.glue.client.render.outline.OutlineDefinitionLoader;
import fr.lacaleche.glue.client.shader.ShaderContext;
import fr.lacaleche.glue.client.shader.bloom.Bloom;
import fr.lacaleche.glue.client.shader.effect.internal.ActivePostEffects;
import fr.lacaleche.glue.client.shader.effect.internal.TimedPostEffectLoader;
import fr.lacaleche.glue.client.shader.pipeline.PipelineDefinitionLoader;
import fr.lacaleche.glue.client.viewport.GameViewport;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

public class GlueClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        GlueOutlineRenderers.registerOutlineRenderers();

        DrawSelectionEvents.BLOCK.register(BlockRenderer::drawBlockOutline);
        ParticleManagerEvents.BLOCK_BREAK.register(BlockRenderer::getBreakParticleShape);
        LevelEventHooks.register();

        GlueBlockModels.register();

        Bloom.bootstrap();
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (!client.isPaused()) ActivePostEffects.INSTANCE.tick();
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            // Frames are still drawn after this: without a viewport, none takes its image again.
            GameViewport.clear();
            GameViewportStage.cleanup();
            Framebuffers.INSTANCE.free();
            WorldGizmos.cleanup();
            ShaderContext.get().cleanup();
            Bloom.cleanup();
        });

        registerReloadListeners();

        DeveloperMenu.bootstrap();

        Glue.LOGGER.info("Glue Client library ready !");
    }

    private static void registerReloadListeners() {
        ResourceLoader loader = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        loader.registerReloadListener(id("pipeline_loader"), new PipelineDefinitionLoader());
        loader.registerReloadListener(id("timed_effect_loader"), new TimedPostEffectLoader());
        loader.registerReloadListener(id("outline_loader"), new OutlineDefinitionLoader());
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("glue", path);
    }
}
