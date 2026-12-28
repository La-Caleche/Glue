package fr.lacaleche.glue.client.options.internal;

import fr.lacaleche.glue.client.options.GraphicsOptions;
import fr.lacaleche.glue.client.options.GraphicsOptionsPage;
import net.caffeinemc.mods.sodium.api.config.ConfigEntryPoint;
import net.caffeinemc.mods.sodium.api.config.structure.ConfigBuilder;
import net.caffeinemc.mods.sodium.api.config.structure.ModOptionsBuilder;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Lists the registered graphics options pages in Sodium's video settings, under Glue's name: a page's button opens
 * its {@link GraphicsOptionsScreen}. Sodium creates it through the {@code sodium:config_api_user} entrypoint; without
 * Sodium nothing loads this class.
 */
@Environment(EnvType.CLIENT)
public final class SodiumOptionsEntryPoint implements ConfigEntryPoint {

    /** Sodium calls it when the game has finished loading, after the client initializers have registered their pages. */
    @Override
    public void registerConfigLate(ConfigBuilder builder) {
        addPages(builder, GraphicsOptions.pages());
    }

    /** Without a page there is no entry either: Sodium stops the game on an entry that has none. */
    static void addPages(ConfigBuilder builder, List<GraphicsOptionsPage<?>> pages) {
        if (pages.isEmpty()) return;

        ModOptionsBuilder glue = builder.registerOwnModOptions();
        for (GraphicsOptionsPage<?> page : pages) {
            glue.addPage(builder.createExternalPage()
                    .setName(Component.translatable(page.key("button")))
                    .setScreenConsumer(sodiumSettings -> GraphicsOptionsScreen.open(sodiumSettings, page)));
        }
    }
}
