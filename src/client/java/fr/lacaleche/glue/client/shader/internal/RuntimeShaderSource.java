package fr.lacaleche.glue.client.shader.internal;

import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import fr.lacaleche.glue.client.shader.ShaderSources;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Gives the game's compiler the text of one {@link ShaderSources}, which says where an {@code #include} is looked
 * for. An included text counts once per stage, however often it is included. Used from the compiler's threads;
 * {@link #close} frees the native copies once the compiler is done with them.
 */
@Environment(EnvType.CLIENT)
public final class RuntimeShaderSource implements ShaderSource {

    private static final String INCLUDE_DIRECTORY = "shaders/include/";

    private final ShaderSources sources;
    private final Function<Identifier, String> resources;
    private final Map<Identifier, CachedIncludeSource> includes = new HashMap<>();

    /** @param resources reads a loaded resource's text, null when it does not exist */
    public RuntimeShaderSource(ShaderSources sources, Function<Identifier, String> resources) {
        this.sources = sources;
        this.resources = resources;
    }

    @Override
    public String getShader(Identifier id, ShaderType type) {
        return type == ShaderType.VERTEX ? sources.vertex() : sources.fragment();
    }

    @Override
    public synchronized @Nullable CachedIncludeSource getInclude(Identifier id) {
        CachedIncludeSource include = includes.get(id);
        if (include != null) return include;

        String text = includeText(id);
        if (text == null) return null;
        include = CachedIncludeSource.create(id, text);
        includes.put(id, include);
        return include;
    }

    @Override
    public synchronized void close() {
        includes.values().forEach(CachedIncludeSource::close);
        includes.clear();
    }

    /** What {@code #include <id>} is replaced with, null when nothing has that name. */
    @Nullable String includeText(Identifier id) {
        String text = sources.includes().get(id.toString());
        if (text == null) text = resources.apply(id.withPrefix(INCLUDE_DIRECTORY));
        return text == null ? null : once(id, text);
    }

    /** {@code text} in a guard of its own, its lines still numbered from 1 in the compiler's messages. */
    private static String once(Identifier id, String text) {
        String guard = guard(id);
        return "#ifndef " + guard + "\n#define " + guard + "\n#line 1\n" + text + "\n#endif\n";
    }

    /** A macro name no other identifier gives: an identifier is in lower case, so upper case marks what is replaced. */
    private static String guard(Identifier id) {
        StringBuilder guard = new StringBuilder("GLUE_INCLUDE_");
        for (char character : id.toString().toCharArray()) {
            if (character >= 'a' && character <= 'z' || character >= '0' && character <= '9') guard.append(character);
            else guard.append('X').append(Integer.toHexString(character).toUpperCase(Locale.ROOT));
        }
        return guard.toString();
    }
}
