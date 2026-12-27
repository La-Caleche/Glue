package fr.lacaleche.glue.client.shader;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Map;
import java.util.Objects;

/**
 * The GLSL text of a runtime pipeline: its two stages and the includes no resource pack holds. An
 * {@code #include <ns:path>} names a key of {@code includes} first, then a loaded
 * {@code <ns>:shaders/include/<path>}. The game reads that name as an identifier, so a key must be a valid one.
 */
@Environment(EnvType.CLIENT)
public record ShaderSources(String vertex, String fragment, Map<String, String> includes) {

    public ShaderSources {
        Objects.requireNonNull(vertex, "vertex");
        Objects.requireNonNull(fragment, "fragment");
        includes = Map.copyOf(includes);
    }

    public ShaderSources(String vertex, String fragment) {
        this(vertex, fragment, Map.of());
    }
}
