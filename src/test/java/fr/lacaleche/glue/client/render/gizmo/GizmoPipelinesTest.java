package fr.lacaleche.glue.client.render.gizmo;

import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import fr.lacaleche.glue.client.shader.HeadlessShaderCompiler;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GizmoPipelinesTest {

    @Test
    void theirShadersAreTheGamesAndCompile() {
        ShaderSource source = new ClasspathShaders();
        for (RenderPipeline pipeline : new RenderPipeline[]{WorldGizmos.HIDDEN_PIPELINE, WorldGizmos.VISIBLE_PIPELINE,
                GizmoGuiRenderState.PIPELINE}) {
            assertTrue(HeadlessShaderCompiler.compiles(pipeline, source), pipeline::toString);
        }
    }

    /** 26.3 keeps the greater depth: a gizmo in front of the world has it, one behind has not. */
    @Test
    void theyTestTheReversedDepthAndLeaveIt() {
        assertEquals(CompareOp.GREATER_THAN_OR_EQUAL,
                WorldGizmos.VISIBLE_PIPELINE.getDepthStencilState().depthTest());
        assertEquals(CompareOp.ALWAYS_PASS,
                WorldGizmos.HIDDEN_PIPELINE.getDepthStencilState().depthTest());
        assertFalse(WorldGizmos.VISIBLE_PIPELINE.getDepthStencilState().writeDepth());
        assertFalse(WorldGizmos.HIDDEN_PIPELINE.getDepthStencilState().writeDepth());
    }

    /** The shaders of the game's jar, read as its resource packs give them. */
    private static final class ClasspathShaders implements ShaderSource {

        @Override
        public @Nullable String getShader(Identifier id, ShaderType type) {
            return read(id, "shaders/" + id.getPath() + (type == ShaderType.VERTEX ? ".vsh" : ".fsh"));
        }

        @Override
        public CachedIncludeSource getInclude(Identifier id) {
            return CachedIncludeSource.create(id, read(id, "shaders/include/" + id.getPath()));
        }

        @Override
        public void close() {
        }

        private static @Nullable String read(Identifier id, String path) {
            try (InputStream in = Minecraft.class.getResourceAsStream("/assets/" + id.getNamespace() + "/" + path)) {
                return in == null ? null : new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }
}
