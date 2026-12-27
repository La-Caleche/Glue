package fr.lacaleche.glue.registries;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A mod's key mappings, each with what a press runs. Keep one per mod: the game takes a category only once, so a second
 * registry that names a category of the first throws an {@link IllegalArgumentException}.
 */
@Environment(EnvType.CLIENT)
public class KeybindingsRegistry extends GlueRegistry {

    private final Map<KeyMapping, Consumer<Minecraft>> keyBindings = new HashMap<>();
    private final Map<String, KeyMapping.Category> categories = new HashMap<>();

    public KeybindingsRegistry(String modId) {
        this(modId, path -> Identifier.fromNamespaceAndPath(modId, path));
    }

    public KeybindingsRegistry(String modId, Function<String, Identifier> idFunction) {
        super(modId, idFunction);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            for (Map.Entry<KeyMapping, Consumer<Minecraft>> entry : this.keyBindings.entrySet()) {
                KeyMapping keyBinding = entry.getKey();
                Consumer<Minecraft> onPress = entry.getValue();

                while (keyBinding.consumeClick()) {
                    onPress.accept(client);
                }
            }
        });
    }

    /**
     * Registers a key mapping, named by the translation of {@code key.<mod id>.<name>}.
     *
     * @param category a path under the mod's namespace: the category {@code <mod id>:<category>} is registered
     *        on first use and named by the translation of {@code key.category.<mod id>.<category>}
     * @param keyCode the default key or mouse button, one of {@link InputConstants}'s
     * @param onPress run at the end of the tick for each press, or null to read the returned mapping instead
     */
    public KeyMapping register(String name, String category, int keyCode, InputConstants.Type type,
                               Consumer<Minecraft> onPress) {
        KeyMapping keyBinding = new KeyMapping(
                "key." + this.getModId() + "." + name,
                type,
                keyCode,
                this.categories.computeIfAbsent(category, path -> KeyMapping.Category.register(this.id(path))));

        KeyMappingHelper.registerKeyMapping(keyBinding);

        if (onPress != null) {
            this.keyBindings.put(keyBinding, onPress);
        }
        return keyBinding;
    }

    /** The same, with a key of the keyboard as its default. */
    public KeyMapping register(String name, String category, int keyCode, Consumer<Minecraft> onPress) {
        return register(name, category, keyCode, InputConstants.Type.KEYBOARD, onPress);
    }
}
