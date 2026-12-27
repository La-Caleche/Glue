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
import fr.lacaleche.glue.client.shader.PostShaderHandle;
import fr.lacaleche.glue.client.shader.ShaderContext;
import fr.lacaleche.glue.client.shader.bloom.Bloom;
import fr.lacaleche.glue.client.shader.effect.PostChainDefinitionLoader;
import fr.lacaleche.glue.client.shader.effect.TimedEffectDefinitionLoader;
import fr.lacaleche.glue.client.shader.pipeline.PipelineDefinitionLoader;
import fr.lacaleche.glue.client.viewport.GameViewport;
import fr.lacaleche.glue.client.viewport.internal.GameViewportStage;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

public class GlueClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        GlueOutlineRenderers.registerOutlineRenderers();

        DrawSelectionEvents.BLOCK.register(BlockRenderer::drawBlockOutline);
        ParticleManagerEvents.BLOCK_BREAK.register(BlockRenderer::getBreakParticleShape);
        LevelEventHooks.register();

        GlueBlockModels.register();

        Bloom.bootstrap();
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
        // A pack may bring a chain back: report the missing ones again.
        loader.registerReloadListener(id("post_shader_warnings_reset"),
                (ResourceManagerReloadListener) manager -> PostShaderHandle.clearWarnings());

        Identifier postChains = id("post_chain_loader");
        Identifier timedEffects = id("timed_effect_loader");
        loader.registerReloadListener(postChains, new PostChainDefinitionLoader());
        loader.registerReloadListener(id("pipeline_loader"), new PipelineDefinitionLoader());
        loader.registerReloadListener(timedEffects, new TimedEffectDefinitionLoader());
        loader.registerReloadListener(id("outline_loader"), new OutlineDefinitionLoader());
        // A timed effect looks its post chain up as it loads.
        loader.addListenerOrdering(postChains, timedEffects);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("glue", path);
    }
}
