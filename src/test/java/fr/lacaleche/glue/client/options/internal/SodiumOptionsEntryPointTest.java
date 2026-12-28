package fr.lacaleche.glue.client.options.internal;

import fr.lacaleche.glue.client.options.GraphicsOptionsPage;
import net.caffeinemc.mods.sodium.client.config.ConfigManager;
import net.caffeinemc.mods.sodium.client.config.builder.ConfigBuilderImpl;
import net.caffeinemc.mods.sodium.client.config.structure.ExternalPage;
import net.caffeinemc.mods.sodium.client.config.structure.ModOptions;
import net.caffeinemc.mods.sodium.client.config.structure.Page;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Builds Glue's entry with Sodium's own builder, which throws on an entry it would not show. */
class SodiumOptionsEntryPointTest {

    @Test
    void withoutAPageGlueHasNoEntry() {
        assertTrue(entries(List.of()).isEmpty());
    }

    @Test
    void eachPageIsAButtonNamedByItsKeyInOrder() {
        Collection<ModOptions> entries = entries(List.of(page("first.options"), page("second.options")));

        assertEquals(1, entries.size());
        ModOptions glue = entries.iterator().next();
        assertEquals("glue", glue.configId());
        assertEquals(List.of(Component.translatable("first.options.button"),
                Component.translatable("second.options.button")), glue.pages().stream().map(Page::name).toList());
        glue.pages().forEach(page -> assertInstanceOf(ExternalPage.class, page));
    }

    private static Collection<ModOptions> entries(List<GraphicsOptionsPage<?>> pages) {
        ConfigBuilderImpl builder = new ConfigBuilderImpl(id -> new ConfigManager.ModMetadata("Glue", "4.0.0"), "glue");
        SodiumOptionsEntryPoint.addPages(builder, pages);
        return builder.build();
    }

    private static GraphicsOptionsPage<Boolean> page(String keyPrefix) {
        return GraphicsOptionsPage.<Boolean>builder(keyPrefix, () -> true, next -> { })
                .section()
                .toggle(keyPrefix + ".glow", glow -> glow, (settings, glow) -> glow)
                .build();
    }
}
