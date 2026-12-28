package fr.lacaleche.glue.client.registries;

import fr.lacaleche.glue.client.render.outline.GlueOutlineRenderer;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.effect.TimedPostEffect;

/**
 * Central hub for all Glue client-side {@link ReloadableRegistry} instances.
 */
public class GlueClientRegistries {

    public static final ReloadableRegistry<GlueOutlineRenderer> OUTLINE_RENDERERS = new ReloadableRegistry<>("outline_renderer");

    public static final ReloadableRegistry<GluePipeline> PIPELINES = new ReloadableRegistry<>("pipeline");

    public static final ReloadableRegistry<TimedPostEffect> TIMED_POST_EFFECTS = new ReloadableRegistry<>("timed_post_effect");
}
