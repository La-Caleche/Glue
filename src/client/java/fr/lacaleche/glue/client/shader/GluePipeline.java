package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import fr.lacaleche.glue.client.events.RenderEvents;
import fr.lacaleche.glue.client.shader.internal.RuntimeCompile;
import fr.lacaleche.glue.client.shader.internal.RuntimePipelines;
import fr.lacaleche.glue.compat.RenderCompat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Wraps a {@link RenderPipeline} and provides factory methods for the three
 * standard geometry categories (entity, block, particle).
 *
 * <p>Use the convenience factories for common cases, or {@link #builder} for
 * full control. All factories delegate to {@link Builder} — a single code path
 * for construction.</p>
 *
 * <p>Three ways to draw with it in the world:</p>
 * <ul>
 *   <li>A vanilla item, model or block, and geometry that blends or must keep its own look under a shader pack, is
 *       submitted from its renderer to {@link #wrap(SubmitNodeCollector)}.</li>
 *   <li>Opaque or cut out geometry may go to the game's collector, and takes its place among the world's:
 *       {@code collector.submitCustomGeometry(pose, pipeline.renderType(texture), ...)}. Under a shader pack the
 *       pack gives it its look: it is drawn by the pack's program that {@link Builder#irisProgram} names, not by
 *       this pipeline's shaders, and casts no shadow.</li>
 *   <li>Geometry that reads the scene, binds uniforms of its own or comes from no renderer goes through
 *       {@link #wrap()}, once the world is drawn.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public class GluePipeline {

    private static final int MAX_RENDER_TYPE_CACHE = 16;
    private static final String TEXTURE_SAMPLER = "Sampler0";

    private final String name;
    private final RenderPipeline pipeline;
    private final PipelineCategory category;
    private final boolean runtime;

    /** What the types from {@link #createRenderType} bind of their own. */
    private final Map<RenderType, RenderPassBinder> binders = new IdentityHashMap<>();
    private boolean released;

    /** The types this pipeline made last, by what they were asked for. */
    private final Map<TypeKey, RenderType> renderTypeCache =
            new LinkedHashMap<>(MAX_RENDER_TYPE_CACHE, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<TypeKey, RenderType> eldest) {
                    return size() > MAX_RENDER_TYPE_CACHE;
                }
            };

    private GluePipeline(String name, RenderPipeline pipeline, PipelineCategory category, boolean runtime) {
        this.name = name;
        this.pipeline = pipeline;
        this.category = category;
        this.runtime = runtime;
    }

    /**
     * Entity pipeline with {@link BlendFunction#TRANSLUCENT} and {@code ENTITIES_TRANSLUCENT} Iris program.
     */
    public static GluePipeline entity(Identifier location,
                                      Identifier vertShader,
                                      Identifier fragShader) {
        return entity(location, vertShader, fragShader, BlendFunction.TRANSLUCENT);
    }

    /**
     * Entity pipeline with a custom blend function and {@code ENTITIES_TRANSLUCENT} Iris program.
     */
    public static GluePipeline entity(Identifier location,
                                      Identifier vertShader,
                                      Identifier fragShader,
                                      BlendFunction blendFunction) {
        return builder(location, vertShader, fragShader)
                .blend(blendFunction)
                .build();
    }

    /**
     * Block pipeline with {@link BlendFunction#TRANSLUCENT} and {@code TERRAIN} Iris program.
     */
    public static GluePipeline block(Identifier location,
                                     Identifier vertShader,
                                     Identifier fragShader) {
        return block(location, vertShader, fragShader, BlendFunction.TRANSLUCENT, "TERRAIN");
    }

    /**
     * Block pipeline with a custom blend function and Iris program.
     */
    public static GluePipeline block(Identifier location,
                                     Identifier vertShader,
                                     Identifier fragShader,
                                     BlendFunction blendFunction,
                                     String irisProgram) {
        return builder(location, vertShader, fragShader)
                .snippet(RenderPipelines.MATRICES_FOG_SNIPPET)
                .vertexFormat(DefaultVertexFormat.BLOCK, PrimitiveTopology.QUADS)
                .samplers("Sampler0", "Sampler2")
                .noAlphaCutout()
                .blend(blendFunction)
                .irisProgram(irisProgram)
                .category(PipelineCategory.BLOCK)
                .build();
    }

    /**
     * Particle pipeline with {@link BlendFunction#TRANSLUCENT} and {@code PARTICLES} Iris program.
     */
    public static GluePipeline particle(Identifier location,
                                        Identifier vertShader,
                                        Identifier fragShader) {
        return particle(location, vertShader, fragShader, BlendFunction.TRANSLUCENT, "PARTICLES");
    }

    /**
     * Particle pipeline with a custom blend function and Iris program.
     */
    public static GluePipeline particle(Identifier location,
                                        Identifier vertShader,
                                        Identifier fragShader,
                                        BlendFunction blendFunction,
                                        String irisProgram) {
        return builder(location, vertShader, fragShader)
                .snippet(RenderPipelines.MATRICES_FOG_SNIPPET)
                .vertexFormat(DefaultVertexFormat.PARTICLE, PrimitiveTopology.QUADS)
                .samplers("Sampler0", "Sampler2")
                .noAlphaCutout()
                .blend(blendFunction)
                .irisProgram(irisProgram)
                .category(PipelineCategory.PARTICLE)
                .build();
    }

    /**
     * Creates a {@link Builder} for full control over every pipeline parameter.
     * Defaults match the entity preset:
     * <ul>
     *   <li>Snippet: {@code MATRICES_FOG_LIGHT_DIR_SNIPPET}</li>
     *   <li>Vertex format: {@code ENTITY / QUADS}</li>
     *   <li>Blend: {@code TRANSLUCENT}</li>
     *   <li>Samplers: {@code Sampler0, Sampler1, Sampler2}</li>
     *   <li>Alpha cutout: {@code 0.1}</li>
     *   <li>Cull: {@code false}</li>
     *   <li>Iris program: {@code ENTITIES_TRANSLUCENT}</li>
     *   <li>Category: {@code ENTITY}</li>
     * </ul>
     */
    public static Builder builder(Identifier location,
                                  Identifier vertShader,
                                  Identifier fragShader) {
        return new Builder(location, vertShader, fragShader);
    }

    /**
     * Creates a {@link Builder} for a pipeline whose GLSL is text in memory rather than resources, finished
     * with {@link Builder#buildRuntime}. Same defaults as {@link #builder}.
     */
    public static Builder runtimeBuilder(Identifier location) {
        return new Builder(location, null, null);
    }

    public RenderPipeline getPipeline() {
        return pipeline;
    }

    public String getName() {
        return name;
    }

    /** As {@link RenderType#hasBlending()}, for every type of this pipeline. */
    boolean blends() {
        for (ColorTargetState target : pipeline.getColorTargetStates()) {
            if (target != null && target.blendFunction().isPresent()) return true;
        }
        return false;
    }

    /** Whether this pipeline uses additive blending ({@code LIGHTNING} or {@code ADDITIVE}). */
    public boolean isAdditive() {
        for (ColorTargetState target : pipeline.getColorTargetStates()) {
            if (target == null || target.blendFunction().isEmpty()) continue;
            BlendFunction blend = target.blendFunction().get();
            return blend.equals(BlendFunction.LIGHTNING) || blend.equals(BlendFunction.ADDITIVE);
        }
        return false;
    }

    public boolean writesDepth() {
        DepthStencilState depth = pipeline.getDepthStencilState();
        return depth != null && depth.writeDepth();
    }

    public PipelineCategory getCategory() {
        return category;
    }

    /** Whether this pipeline came from {@link Builder#buildRuntime} and must be {@linkplain #release() released}. */
    public boolean isRuntime() {
        return runtime;
    }

    /**
     * Frees a runtime pipeline's program. Call it on the render thread, outside any wrap, once nothing draws
     * through it: not between a submission to {@link #wrap(SubmitNodeCollector)} and the end of its frame. A second
     * call does nothing.
     *
     * @throws IllegalStateException for a pipeline built from resources, which the resource reload owns
     */
    public void release() {
        if (!runtime)
            throw new IllegalStateException("Pipeline '" + name + "' is built from resources and cannot be released");
        if (released) return;

        released = true;
        binders.clear();
        RuntimePipelines.release(pipeline);
    }

    /**
     * A {@link RenderType} of this pipeline that the caller owns, outside the cache of {@link #renderType}, with the
     * same state as {@link #renderType(Identifier)}. The pipeline keeps its {@code binder} until the caller frees it
     * with {@link #releaseRenderType}, or a runtime pipeline is {@linkplain #release() released}.
     *
     * @param label    names the type in debug output
     * @param binder   binds the type's own uniforms and textures on each draw of a wrap; may be null
     */
    public RenderType createRenderType(Identifier texture, String label, @Nullable RenderPassBinder binder) {
        RenderType type = create(label, categorySetup(texture, category));
        if (binder != null) binders.put(type, binder);
        return type;
    }

    /** Frees what {@link #createRenderType} made; the type must not be drawn again. */
    public void releaseRenderType(RenderType type) {
        binders.remove(type);
    }

    @Nullable RenderPassBinder binder(RenderType type) {
        return binders.get(type);
    }

    /** {@code type} when it is this pipeline's, else this pipeline's type for its texture, null when it has none. */
    @Nullable RenderType shaded(RenderType type) {
        if (type.pipeline() == pipeline) return type;

        RenderSetup.TextureBinding texture = type.state.textures.get(TEXTURE_SAMPLER);
        return texture == null ? null : renderType(texture.location());
    }

    /**
     * Returns the standard {@link RenderType} for this pipeline, dispatched by category.
     * Results are cached per texture in an LRU cache (max {@value MAX_RENDER_TYPE_CACHE} entries).
     *
     * <p>Submitted to the game, a type is drawn by the shader pack's program when there is a pack, and through this
     * pipeline's shaders otherwise. A type that blends must not be: under improved transparency the game asks for
     * pipelines a Glue type does not have, and throws. {@link #wrap(SubmitNodeCollector)} takes both, and draws them
     * through these shaders.</p>
     */
    public RenderType renderType(Identifier texture) {
        return switch (category) {
            case ENTITY -> entityType(texture);
            case BLOCK -> blockType(texture);
            case PARTICLE -> particleType(texture);
        };
    }

    /**
     * Returns a {@link RenderType} for this pipeline whose state {@code customization} completes, such as one
     * without a lightmap for fullbright sprites. The {@code stateKey} is a stable name for that customization, and
     * part of the cache key.
     *
     * <pre>{@code
     * RenderType lit = pipeline.renderType(SPRITE_TEXTURE, "lit", RenderSetup.RenderSetupBuilder::useLightmap);
     * }</pre>
     *
     * <p>Submitted to the game, it is drawn as {@link #renderType(Identifier)} says.</p>
     *
     * @param texture       texture to bind as {@code Sampler0}, when the pipeline declares it
     * @param stateKey      stable string key for this customization
     * @param customization completes the state, which holds the pipeline and the texture
     */
    public RenderType renderType(Identifier texture, String stateKey,
                                 Consumer<RenderSetup.RenderSetupBuilder> customization) {
        return renderType(texture, stateKey, true, customization);
    }

    /**
     * Variant of {@link #renderType(Identifier, String, Consumer)} with control over quad sorting.
     *
     * <p>{@code sortOnUpload} has every quad of a batch sorted back to front from the projection's origin. That is
     * what translucency wants on the camera path, but it silently OVERRIDES any submission order the caller arranged.
     * Pass {@code false} when the pass depends on its own draw order &mdash; e.g. the shadow tint bake, which draws
     * panes front-to-back from the light so the depth test keeps only the nearest one per texel. Only quads are
     * sorted, whatever is passed.</p>
     */
    public RenderType renderType(Identifier texture, String stateKey, boolean sortOnUpload,
                                 Consumer<RenderSetup.RenderSetupBuilder> customization) {
        return renderTypeCache.computeIfAbsent(new TypeKey(null, stateKey, sortOnUpload, texture), key -> {
            RenderSetup.RenderSetupBuilder setup = setup(texture, sortOnUpload);
            customization.accept(setup);
            return create(stateKey, setup);
        });
    }

    /**
     * Entity-category {@link RenderType} with lightmap and overlay state.
     */
    public RenderType entityType(Identifier texture) {
        return categoryType(texture, PipelineCategory.ENTITY);
    }

    /**
     * Block-category {@link RenderType} with lightmap state.
     */
    public RenderType blockType(Identifier texture) {
        return categoryType(texture, PipelineCategory.BLOCK);
    }

    /**
     * Particle-category {@link RenderType} with lightmap state.
     */
    public RenderType particleType(Identifier texture) {
        return categoryType(texture, PipelineCategory.PARTICLE);
    }

    private RenderType categoryType(Identifier texture, PipelineCategory category) {
        return renderTypeCache.computeIfAbsent(new TypeKey(category, "", true, texture),
                key -> create(category.name().toLowerCase(Locale.ROOT), categorySetup(texture, category)));
    }

    /** The state of the category types: the texture and the lightmap, and the overlay for entities. */
    private RenderSetup.RenderSetupBuilder categorySetup(Identifier texture, PipelineCategory category) {
        RenderSetup.RenderSetupBuilder setup = setup(texture, true).useLightmap();
        return category == PipelineCategory.ENTITY ? setup.useOverlay() : setup;
    }

    private RenderSetup.RenderSetupBuilder setup(Identifier texture, boolean sortOnUpload) {
        RenderSetup.RenderSetupBuilder setup = RenderSetup.builder(pipeline);
        if (samplesTexture()) setup.withTexture(TEXTURE_SAMPLER, texture);
        if (sortOnUpload && pipeline.getPrimitiveTopology() == PrimitiveTopology.QUADS) setup.sortOnUpload();
        return setup;
    }

    private RenderType create(String stateKey, RenderSetup.RenderSetupBuilder setup) {
        return RenderType.create("glue_" + name + "_" + stateKey, setup.createRenderSetup());
    }

    /** @param category what a category type was asked for, null for a type its caller customized */
    private record TypeKey(@Nullable PipelineCategory category, String stateKey, boolean sorted, Identifier texture) {
    }

    private boolean samplesTexture() {
        return BindGroupLayout.flattenUniforms(pipeline.getBindGroupLayouts()).stream()
                .anyMatch(uniform -> uniform.name().equals(TEXTURE_SAMPLER));
    }

    /**
     * Draws through this pipeline until it is closed, in a try-with-resources block:
     * <ul>
     *   <li>while {@link RenderEvents#WORLD_COMPOSITED} fires, onto the finished world, tested against its depth.
     *       A pipeline that writes depth writes it into the scene, under a shader pack too, where what draws after
     *       it reads it;</li>
     *   <li>inside an {@link fr.lacaleche.glue.client.render.scene.AbstractSceneRenderer}, into the scene's
     *       target.</li>
     * </ul>
     *
     * @throws IllegalStateException anywhere else, where there is nothing to draw on
     */
    public ShadedBufferSource wrap() {
        return new ShadedBufferSource(this);
    }

    /**
     * {@code collector}, except that the items, models, blocks and custom geometry submitted to it are drawn through
     * this pipeline, with their own texture. For a renderer's {@code submit}:
     * <pre>{@code
     * state.item.submit(poseStack, pipeline.wrap(collector), state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
     * }</pre>
     *
     * <p>In the world these shaders are the ones seen, with and without a shader pack. The game draws the geometry
     * among its own when it can, before the water. Under a pack, or when this pipeline blends under improved
     * transparency, Glue holds it and draws it onto the finished world, before the listeners of
     * {@link RenderEvents#WORLD_COMPOSITED}, whatever {@linkplain SubmitNodeCollector#order order} it was given: what
     * was submitted must not change before. It is then hidden by water and stained glass in front of it, and under
     * improved transparency by all that blends, rain and particles included.
     *
     * <p>A collector that is not the level's is given the geometry at once: a scene draws it through this pipeline,
     * and the first-person hand gives it the look of the pack when there is one. In a pack's shadow pass this returns
     * {@code collector} itself, and the item casts its usual shadow; a renderer that wants none returns early when
     * {@link RenderCompat#isRenderingShadowPass()}. It also returns the collector of another mod itself, when this
     * pipeline blends under improved transparency: the item keeps its own look, where the game would throw.
     *
     * <p>What this pipeline cannot draw goes to {@code collector} as it came: text, name tags, leashes, flames,
     * shadows, particles, moving blocks, the cracks of a block, any type without a texture, and custom geometry whose
     * type lacks an element of the game's that this pipeline's vertex format has, as a map in an item frame through an
     * entity pipeline. In the hand under a shader pack, the block format has a normal too: there a map and a beacon's
     * beam keep their look through a block pipeline. The enchantment glint and the glowing outline are left out.
     * Wrapping a collector that is already wrapped replaces its pipeline: the geometry is drawn once, through this one.
     *
     * <p>Items, models and blocks write neither {@code UV3} nor {@code LineWidth}: the game throws when this pipeline's
     * format has one. An element of the mod's own is not looked for, and vanilla geometry does not write it: see
     * {@link CustomVertexElements}.
     *
     * <p>Wrap in each {@code submit}, without keeping the result: a pack or an option may change what it does.
     *
     * <p>A type from {@link #createRenderType} with a binder is refused with an {@link IllegalArgumentException}: draw
     * it through {@link #wrap()}.
     */
    public SubmitNodeCollector wrap(SubmitNodeCollector collector) {
        return ShaderContext.get().collectorFor(this, collector);
    }

    /**
     * As {@link #wrap()}, but the world stays as it is: each batch clears and draws a target of its own, which
     * {@link ShaderContext#getIsolatedTarget()} gives to a post effect. Not tested against the scene's depth.
     *
     * @throws IllegalStateException as {@link #wrap()}
     */
    public ShadedBufferSource wrapIsolated() {
        return new ShadedBufferSource(this, true);
    }

    /**
     * The geometry category this pipeline targets.
     * Determines which {@link RenderType} factory is used by {@link #renderType(Identifier)}.
     */
    public enum PipelineCategory {
        ENTITY, BLOCK, PARTICLE
    }

    /**
     * Fluent builder for {@link GluePipeline}.
     * All factory methods delegate here — this is the single construction path.
     */
    public static class Builder {

        private final Identifier location;
        private final @Nullable Identifier vertShader;
        private final @Nullable Identifier fragShader;

        private RenderPipeline.Snippet snippet = RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET;
        private VertexFormat vertexFormat = DefaultVertexFormat.ENTITY;
        private PrimitiveTopology topology = PrimitiveTopology.QUADS;
        private @Nullable BlendFunction blendFunction = BlendFunction.TRANSLUCENT;
        private boolean alphaCutoutEnabled = true;
        private float alphaCutout = 0.1f;
        private boolean cull = false;
        private boolean colorWrite = true;
        private boolean depthWrite = true;
        private CompareOp depthTest = CompareOp.GREATER_THAN_OR_EQUAL;
        private float depthBiasScaleFactor = 0.0f;
        private float depthBiasConstant = 0.0f;
        private String irisProgram = "ENTITIES_TRANSLUCENT";
        private PipelineCategory category = PipelineCategory.ENTITY;
        private List<GpuFormat> colorFormats = List.of(GpuFormat.RGBA8_UNORM);
        private List<String> samplers = new ArrayList<>(List.of("Sampler0", "Sampler1", "Sampler2"));
        private final Map<String, UniformType> uniforms = new LinkedHashMap<>();

        private Builder(Identifier location, @Nullable Identifier vertShader,
                        @Nullable Identifier fragShader) {
            this.location = location;
            this.vertShader = vertShader;
            this.fragShader = fragShader;
        }

        public Builder snippet(RenderPipeline.Snippet snippet) {
            this.snippet = snippet;
            return this;
        }

        public Builder vertexFormat(VertexFormat format, PrimitiveTopology topology) {
            this.vertexFormat = format;
            this.topology = topology;
            return this;
        }

        public Builder blend(BlendFunction blend) {
            this.blendFunction = blend;
            return this;
        }

        public Builder noBlend() {
            this.blendFunction = null;
            return this;
        }

        public Builder cull(boolean cull) {
            this.cull = cull;
            return this;
        }

        /**
         * The formats of the colour textures this pipeline draws into, in order; one {@code RGBA8_UNORM}, the
         * game's own, unless set. The game refuses to draw it into textures of any other number or format.
         */
        public Builder colorFormats(GpuFormat... formats) {
            this.colorFormats = List.of(formats);
            return this;
        }

        /**
         * Whether fragments write colour. Set {@code false} for a depth-only pass
         * (shadow maps, depth pre-passes).
         */
        public Builder colorWrite(boolean colorWrite) {
            this.colorWrite = colorWrite;
            return this;
        }

        /**
         * Whether fragments write depth. Set {@code false} to draw against an existing
         * depth buffer without occluding anything behind you.
         */
        public Builder depthWrite(boolean depthWrite) {
            this.depthWrite = depthWrite;
            return this;
        }

        /**
         * Depth comparison function, {@code GREATER_THAN_OR_EQUAL} unless set: depth is 1 at the near plane and
         * 0 at the far one, so what is nearer has the greater depth.
         */
        public Builder depthTest(CompareOp depthTest) {
            this.depthTest = depthTest;
            return this;
        }

        /**
         * Polygon depth bias (glPolygonOffset). Positive values pull fragments toward the camera,
         * so a coplanar re-render passes the default test against the existing depth without
         * z-fighting -- the decal technique. Both default to 0 (no bias).
         */
        public Builder depthBias(float scaleFactor, float constant) {
            this.depthBiasScaleFactor = scaleFactor;
            this.depthBiasConstant = constant;
            return this;
        }

        /**
         * Adds the {@code ALPHA_CUTOUT} shader define with the given threshold.
         */
        public Builder alphaCutout(float cutout) {
            this.alphaCutoutEnabled = true;
            this.alphaCutout = cutout;
            return this;
        }

        /**
         * Omits the {@code ALPHA_CUTOUT} shader define entirely.
         */
        public Builder noAlphaCutout() {
            this.alphaCutoutEnabled = false;
            return this;
        }

        public Builder irisProgram(String program) {
            this.irisProgram = program;
            return this;
        }

        public Builder category(PipelineCategory category) {
            this.category = category;
            return this;
        }

        /**
         * Replaces the sampler list entirely.
         */
        public Builder samplers(String... samplers) {
            this.samplers = new ArrayList<>(List.of(samplers));
            return this;
        }

        /**
         * Appends a sampler to the existing list.
         */
        public Builder addSampler(String sampler) {
            this.samplers.add(sampler);
            return this;
        }

        /**
         * Declares a uniform the shaders read beyond the snippet's, bound per draw by a
         * {@link RenderPassBinder} (see {@link #createRenderType}).
         *
         * @throws IllegalArgumentException for a texel buffer, which only uniform blocks replace here
         */
        public Builder uniform(String name, UniformType type) {
            if (type == UniformType.TEXEL_BUFFER)
                throw new IllegalArgumentException("Uniform '" + name + "': a texel buffer needs a texture format the builder does not take");
            this.uniforms.put(name, type);
            return this;
        }

        public GluePipeline build() {
            if (vertShader == null || fragShader == null)
                throw new IllegalStateException("A runtime builder is finished with buildRuntime(ShaderSources)");
            RenderPipeline pipeline = RenderPipelines.register(pipeline(location.getPath(), vertShader, fragShader));
            RenderCompat.assignIrisProgram(pipeline, irisProgram);

            return new GluePipeline(location.getPath(), pipeline, category, false);
        }

        /**
         * Compiles {@code sources} now, on the render thread, into a pipeline no resource reload knows of:
         * Glue compiles it again after each reload, and the caller {@linkplain GluePipeline#release() releases}
         * it once done. Nothing stays allocated when the sources fail to compile or link.
         *
         * @throws IllegalStateException on a builder from {@link GluePipeline#builder}
         */
        public RuntimePipelineResult buildRuntime(ShaderSources sources) {
            RenderPipeline pipeline = runtimePipeline();
            return complete(pipeline, sources, RuntimePipelines.compile(pipeline, sources));
        }

        /**
         * As {@link #buildRuntime}, but in the background as far as the game allows: the caller
         * {@linkplain PendingRuntimePipeline#poll() polls} the result from later frames, and draws nothing
         * through it before.
         *
         * @throws IllegalStateException on a builder from {@link GluePipeline#builder}
         */
        public PendingRuntimePipeline buildRuntimeAsync(ShaderSources sources) {
            RenderPipeline pipeline = runtimePipeline();
            return new PendingRuntimePipeline(RuntimePipelines.compile(pipeline, sources),
                    compile -> complete(pipeline, sources, compile));
        }

        private RenderPipeline runtimePipeline() {
            if (vertShader != null || fragShader != null)
                throw new IllegalStateException("A builder with shader resources is finished with build()");
            Identifier shaderId = RuntimePipelines.nextShaderId(location);
            return pipeline(shaderId.getPath(), shaderId, shaderId);
        }

        private RuntimePipelineResult complete(RenderPipeline pipeline, ShaderSources sources, RuntimeCompile compile) {
            CompiledRenderPipeline compiled = compile.finish();
            if (compiled == null) return new RuntimePipelineResult.Failed(compile.log());

            RenderCompat.assignIrisProgram(pipeline, irisProgram);
            RuntimePipelines.register(pipeline, sources, compiled);
            return new RuntimePipelineResult.Compiled(new GluePipeline(location.getPath(), pipeline, category, true));
        }

        private RenderPipeline pipeline(String path, Identifier vertex, Identifier fragment) {
            RenderPipeline.Builder builder = RenderPipeline.builder(snippet)
                    .withLocation(Identifier.fromNamespaceAndPath(location.getNamespace(), "pipeline/" + path))
                    .withVertexShader(vertex)
                    .withFragmentShader(fragment)
                    .withCull(cull)
                    .withDepthStencilState(new DepthStencilState(depthTest, depthWrite, depthBiasScaleFactor, depthBiasConstant))
                    .withVertexBinding(0, vertexFormat)
                    .withPrimitiveTopology(topology)
                    .withBindGroupLayout(bindings());

            int writeMask = colorWrite ? ColorTargetState.WRITE_ALL : ColorTargetState.WRITE_NONE;
            for (int target = 0; target < colorFormats.size(); target++)
                builder.withColorTargetState(target,
                        new ColorTargetState(Optional.ofNullable(blendFunction), colorFormats.get(target), writeMask));

            if (alphaCutoutEnabled) builder.withShaderDefine("ALPHA_CUTOUT", alphaCutout);
            return builder.build();
        }

        /** The samplers and uniforms the shaders read beyond the snippet's. */
        private BindGroupLayout bindings() {
            BindGroupLayout.Builder bindings = BindGroupLayout.builder();
            for (String sampler : samplers) bindings.withUniform(sampler, UniformType.COMBINED_IMAGE_SAMPLER);
            uniforms.forEach(bindings::withUniform);
            return bindings.build();
        }
    }
}
