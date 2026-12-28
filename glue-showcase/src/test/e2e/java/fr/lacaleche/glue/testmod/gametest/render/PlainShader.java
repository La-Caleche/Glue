package fr.lacaleche.glue.testmod.gametest.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import fr.lacaleche.glue.client.shader.GluePipeline;
import fr.lacaleche.glue.client.shader.RuntimePipelineResult;
import fr.lacaleche.glue.client.shader.ShaderSources;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Pipelines compiled from text, which give every pixel one colour. Nothing the game or a pack draws looks so. */
final class PlainShader {

    static final String GREEN = "vec4(0, 1, 0, 1)";

    private PlainShader() {
    }

    static GluePipeline.Builder builder(String name) {
        return GluePipeline.runtimeBuilder(Identifier.fromNamespaceAndPath("glue-showcase-tests", name)).noBlend();
    }

    /**
     * One compiled at once which gives everything {@link #GREEN}. It reads what a block's vertices hold, so the game's
     * text type may be drawn with it too: Glue leaves a type its own look when its vertices lack something the
     * pipeline reads.
     */
    static GluePipeline greenBlock(String name) {
        return compiled(builder(name)
                .snippet(RenderPipelines.MATRICES_FOG_SNIPPET)
                .vertexFormat(DefaultVertexFormat.BLOCK, PrimitiveTopology.QUADS)
                .category(GluePipeline.PipelineCategory.BLOCK)
                .buildRuntime(sources(GREEN)));
    }

    /** @param colorExpression the colour of every pixel, in GLSL */
    static ShaderSources sources(String colorExpression) {
        return new ShaderSources("""
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                #include <minecraft:dynamictransforms.glsl>
                #include <minecraft:projection.glsl>
                layout(location = 0) in vec3 Position;
                void main() {
                    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
                }
                """, """
                #version 330
                #extension GL_ARB_separate_shader_objects : require
                layout(location = 0) out vec4 fragColor;
                void main() {
                    fragColor = %s;
                }
                """.formatted(colorExpression));
    }

    static GluePipeline compiled(RuntimePipelineResult result) {
        if (result instanceof RuntimePipelineResult.Compiled compiled) return compiled.pipeline();
        throw new AssertionError("A runtime pipeline must compile: " + result);
    }
}
