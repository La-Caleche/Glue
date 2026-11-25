package fr.lacaleche.glue.client.shader.internal;

import com.mojang.blaze3d.systems.RenderSystem;
import fr.lacaleche.glue.client.render.gl.ProgramCompile;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.ApiStatus;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Full-screen passes: one triangle over the viewport, its corners taken from the vertex index, drawn with a
 * program made of {@code glue_fullscreen.vsh} and a fragment shader from {@code glue:shaders/internal/}. A program
 * compiles in the background and reads 0 until it is ready, so a pass skips the frames before.
 *
 * <p><strong>Internal:</strong> render thread only; its owner calls {@link #cleanup()}.</p>
 */
@ApiStatus.Internal
@Environment(EnvType.CLIENT)
public final class FullscreenPass {

    private static final Logger LOGGER = LoggerFactory.getLogger("glue/shader");
    private static final String VERTEX = "glue_fullscreen.vsh";
    private static final int FAILED = -1;

    private final Map<String, ProgramCompile> compiling = new HashMap<>();
    private final Map<String, Integer> programs = new HashMap<>();
    private final Map<Integer, Map<String, Integer>> locations = new HashMap<>();
    private int vertexArray;

    /** The program drawing {@code fragmentFile}, compiled on first ask; 0 while it compiles or if it failed. */
    public int program(String fragmentFile) {
        RenderSystem.assertOnRenderThread();
        Integer program = programs.get(fragmentFile);
        if (program != null) return Math.max(program, 0);
        ProgramCompile compile = compiling.computeIfAbsent(fragmentFile,
                file -> ProgramCompile.start(source(VERTEX), source(file), List.of()));
        if (!compile.ready()) return 0;
        compiling.remove(fragmentFile);
        ProgramCompile.Linked linked = compile.finish();
        if (linked.problems() != null) {
            LOGGER.error("[Glue] Full-screen program {} failed:\n{}", fragmentFile, linked.problems());
            programs.put(fragmentFile, FAILED);
            return 0;
        }
        programs.put(fragmentFile, linked.program());
        return linked.program();
    }

    /** A uniform's location in {@code program}, asked of the driver once. */
    public int uniform(int program, String name) {
        return locations.computeIfAbsent(program, key -> new HashMap<>())
                .computeIfAbsent(name, key -> GL20.glGetUniformLocation(program, key));
    }

    /** Draws the triangle with the program, textures and framebuffer the caller bound. */
    public void draw() {
        if (vertexArray == 0) vertexArray = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vertexArray);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
    }

    public void cleanup() {
        RenderSystem.assertOnRenderThread();
        compiling.values().forEach(ProgramCompile::cancel);
        compiling.clear();
        programs.values().stream().filter(program -> program > 0).forEach(GL20::glDeleteProgram);
        programs.clear();
        locations.clear();
        if (vertexArray != 0) GL30.glDeleteVertexArrays(vertexArray);
        vertexArray = 0;
    }

    private static String source(String file) {
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath("glue", "shaders/internal/" + file);
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
        if (resource.isEmpty()) {
            LOGGER.error("[Glue] Missing internal shader resource: {}", location);
            return "";
        }
        try (InputStream stream = resource.get().open()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.error("[Glue] Failed to read internal shader resource: {}", location, e);
            return "";
        }
    }
}
