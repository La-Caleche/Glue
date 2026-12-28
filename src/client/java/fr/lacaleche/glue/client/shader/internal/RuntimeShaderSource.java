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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Gives the game's compiler the text of one {@link ShaderSources} and of what it includes. An included text counts
 * once per stage, however often it is included. Used from the compiler's threads; {@link #close} frees the native
 * copies once the compiler is done with them.
 *
 * <p>The compiler asks for an include from native code, where Java that reads a file or loads a class can crash the
 * game. So a stage's includes are all read as its text is given, before the compiler starts.</p>
 */
@Environment(EnvType.CLIENT)
public final class RuntimeShaderSource implements ShaderSource {

    private static final String INCLUDE_DIRECTORY = "shaders/include/";
    /** GLSL joins a line that ends with a backslash to the next one before it reads either. */
    private static final Pattern LINE_CUT = Pattern.compile("\\\\\\r?\\n");
    /** What GLSL takes for a space, a comment included. */
    private static final String GAP = "(?:[ \\t]++|/\\*(?s:.*?)\\*/)*+";
    /** Finds an include in a comment too: reading one too many costs nothing, missing one breaks the shader. */
    private static final Pattern INCLUDE = Pattern.compile("#" + GAP + "include" + GAP + "[<\"]([^<>\"\\n]+)[>\"]");

    private final ShaderSources sources;
    private final Function<Identifier, String> resources;
    private final Map<Identifier, CachedIncludeSource> includes = new HashMap<>();

    /** @param resources reads a loaded resource's text, null when it does not exist */
    public RuntimeShaderSource(ShaderSources sources, Function<Identifier, String> resources) {
        this.sources = sources;
        this.resources = resources;
    }

    @Override
    public synchronized String getShader(Identifier id, ShaderType type) {
        String text = type == ShaderType.VERTEX ? sources.vertex() : sources.fragment();
        readIncludes(text);
        return text;
    }

    /** Called from native code: a lookup, and nothing more. */
    @Override
    public synchronized @Nullable CachedIncludeSource getInclude(Identifier id) {
        return includes.get(id);
    }

    /** Reads what {@code text} includes and what that includes in turn. The compiler reports what is not found. */
    private void readIncludes(String text) {
        Matcher include = INCLUDE.matcher(LINE_CUT.matcher(text).replaceAll(""));
        while (include.find()) {
            Identifier id = Identifier.tryParse(include.group(1));
            if (id == null || includes.containsKey(id)) continue;

            String included = includeText(id);
            if (included == null) continue;

            includes.put(id, CachedIncludeSource.create(id, included));
            readIncludes(included);
        }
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
