package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import fr.lacaleche.glue.client.shader.HeadlessShaderCompiler;
import fr.lacaleche.glue.client.shader.ShaderSources;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Compiled by the game's own frontend: an include it accepts and the source does not find fails here. */
class RuntimeShaderSourceTest {

    private static final Function<Identifier, String> NO_RESOURCES = location -> null;
    private static final String VERTEX = """
            #version 330
            #extension GL_ARB_separate_shader_objects : require
            layout(location = 0) in vec3 Position;
            void main() { gl_Position = vec4(Position, 1.0); }
            """;

    @Test
    void anIncludeFromTheMapCountsOnce() {
        assertTrue(compiles("#include <glue:common>\n#include <glue:common>\n", "one()",
                Map.of("glue:common", "float one() { return 1.0; }"), NO_RESOURCES));
    }

    @Test
    void anIncludeMissingFromTheMapIsReadFromShaderIncludes() {
        List<Identifier> read = new ArrayList<>();
        Function<Identifier, String> resources = location -> {
            read.add(location);
            return "float noise() { return 0.5; }\n";
        };

        assertTrue(compiles("#include <ignis:noise.glsl>\n", "noise()", Map.of(), resources));
        assertEquals(List.of(Identifier.parse("ignis:shaders/include/noise.glsl")), read);
    }

    @Test
    void anIncludeMayIncludeAnother() {
        Map<String, String> includes = Map.of(
                "glue:outer", "#include <glue:inner>\nfloat outer() { return inner(); }\n",
                "glue:inner", "float inner() { return 1.0; }\n");

        assertTrue(compiles("#include <glue:outer>\n#include <glue:inner>\n", "outer() + inner()", includes, NO_RESOURCES));
    }

    @Test
    void anIncludeLineMayHaveSpacesQuotesAndComments() {
        Map<String, String> includes = Map.of(
                "glue:spaced", "float spaced() { return 1.0; }\n",
                "glue:quoted", "float quoted() { return 1.0; }\n",
                "glue:after", "float after() { return 1.0; }\n");

        assertTrue(compiles("  #  include <glue:spaced> // kept\n#include \"glue:quoted\"\n/* one */ #include <glue:after>\n",
                "spaced() + quoted() + after()", includes, NO_RESOURCES));
    }

    @Test
    void anIncludeLineMayBeCutByACommentOrALineBreak() {
        Map<String, String> includes = Map.of(
                "glue:commented", "float commented() { return 1.0; }\n",
                "glue:broken", "float broken() { return 1.0; }\n");

        // The extension is what allows a line break after a backslash, in the middle of a word too.
        assertTrue(compiles("#extension GL_ARB_shading_language_420pack : require\n"
                + "# /* one */ include <glue:commented>\n"
                + "# \\\ninc\\\nlude \\\n<glue:bro\\\nken>\n", "commented() + broken()", includes, NO_RESOURCES));
    }

    @Test
    void aLongRunOfSpacesIsReadToItsEnd() {
        assertTrue(compiles("#" + " ".repeat(50_000) + "define ONE 1.0\n", "ONE", Map.of(), NO_RESOURCES));
    }

    @Test
    void includesAreReadBeforeTheCompilerAsksForThem() {
        List<Identifier> read = new ArrayList<>();
        Function<Identifier, String> resources = location -> {
            read.add(location);
            return location.getPath().endsWith("outer.glsl") ? "#include <glue:inner.glsl>\n" : "";
        };
        ShaderSources sources = new ShaderSources(VERTEX, "#version 330\n#include <glue:outer.glsl>\n");
        try (RuntimeShaderSource source = new RuntimeShaderSource(sources, resources)) {
            source.getShader(Identifier.parse("glue:test"), ShaderType.FRAGMENT);
            assertEquals(List.of(Identifier.parse("glue:shaders/include/outer.glsl"),
                    Identifier.parse("glue:shaders/include/inner.glsl")), read);

            assertNotNull(source.getInclude(Identifier.parse("glue:outer.glsl")));
            assertNotNull(source.getInclude(Identifier.parse("glue:inner.glsl")));
            assertNull(source.getInclude(Identifier.parse("glue:other.glsl")));
            assertEquals(2, read.size());
        }
    }

    @Test
    void idsThatDifferOnlyByAPunctuationMarkAreDifferentIncludes() {
        Map<String, String> includes = Map.of(
                "glue:a_b", "float first() { return 1.0; }\n",
                "glue:a/b", "float second() { return 1.0; }\n",
                "glue:a.b", "float third() { return 1.0; }\n");

        assertTrue(compiles("#include <glue:a_b>\n#include <glue:a/b>\n#include <glue:a.b>\n",
                "first() + second() + third()", includes, NO_RESOURCES));
    }

    @Test
    void anUnknownOrMalformedIncludeDoesNotCompile() {
        assertFalse(compiles("#include <glue:missing>\n", "1.0", Map.of(), NO_RESOURCES));
        assertFalse(compiles("#include <Bad Path!>\n", "1.0", Map.of(), NO_RESOURCES));
    }

    @Test
    void anUnknownIncludeHasNoText() {
        RuntimeShaderSource source = new RuntimeShaderSource(new ShaderSources(VERTEX, ""), NO_RESOURCES);

        assertNull(source.includeText(Identifier.parse("glue:missing")));
    }

    private static boolean compiles(String includeLines, String alpha, Map<String, String> includes,
                                    Function<Identifier, String> resources) {
        String fragment = "#version 330\n#extension GL_ARB_separate_shader_objects : require\n" + includeLines
                + "layout(location = 0) out vec4 fragColor;\nvoid main() { fragColor = vec4(" + alpha + "); }\n";
        RenderPipeline pipeline = RenderPipeline.builder()
                .withLocation(Identifier.parse("glue:pipeline/test"))
                .withVertexShader(Identifier.parse("glue:test"))
                .withFragmentShader(Identifier.parse("glue:test"))
                .withVertexBinding(0, DefaultVertexFormat.POSITION)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .build();
        try (RuntimeShaderSource source = new RuntimeShaderSource(new ShaderSources(VERTEX, fragment, includes), resources)) {
            return HeadlessShaderCompiler.compiles(pipeline, source);
        }
    }
}
