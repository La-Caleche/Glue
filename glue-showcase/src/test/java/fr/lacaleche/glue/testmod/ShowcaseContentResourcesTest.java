package fr.lacaleche.glue.testmod;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.predicates.ExplosionCondition;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShowcaseContentResourcesTest {

    private static final List<String> BLOCKS = List.of(
            "test_outline",
            "test_spinning",
            "test_shader",
            "test_additive_sprite",
            "test_shape",
            "test_chair",
            "test_stove"
    );

    @BeforeAll
    static void bootstrapRegistries() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void everyDemoBlockHasCompleteResources() throws IOException {
        JsonObject translations = resourceJson("assets/glue-test/lang/en_us.json");
        JsonArray pickaxeBlocks = resourceJson("data/minecraft/tags/block/mineable/pickaxe.json")
                .getAsJsonArray("values");

        for (String block : BLOCKS) {
            assertNotNull(resourceJson("assets/glue-test/blockstates/" + block + ".json"));
            assertNotNull(resourceJson("assets/glue-test/items/" + block + ".json"));
            JsonObject loot = resourceJson("data/glue-test/loot_table/blocks/" + block + ".json");

            assertEquals("glue-test:" + block,
                    loot.getAsJsonArray("pools").get(0).getAsJsonObject()
                            .getAsJsonArray("entries").get(0).getAsJsonObject()
                            .get("name").getAsString());
            assertTrue(translations.has("block.glue-test." + block), "Missing translation for " + block);
            assertTrue(pickaxeBlocks.asList().stream()
                    .anyMatch(value -> value.getAsString().equals("glue-test:" + block)),
                    "Missing pickaxe tag entry for " + block);
        }
    }

    /** The game ignores a key it does not know: only its own codec tells whether the condition is read. */
    @Test
    void everyDemoBlockCanBeLostToAnExplosion() throws IOException {
        for (String block : BLOCKS) {
            JsonObject pool = resourceJson("data/glue-test/loot_table/blocks/" + block + ".json")
                    .getAsJsonArray("pools").get(0).getAsJsonObject();
            // The block's item is registered by the mod, which is not running.
            pool.getAsJsonArray("entries").get(0).getAsJsonObject().addProperty("name", "minecraft:stone");
            LootPool read = LootPool.CODEC.parse(JsonOps.INSTANCE, pool).getOrThrow();

            assertInstanceOf(ExplosionCondition.class, read.condition.map(Holder::value).orElse(null), block);
        }
    }

    @Test
    void keybindingAndComponentTranslationsArePackaged() throws IOException {
        for (String locale : List.of("en_us", "fr_fr")) {
            JsonObject translations = resourceJson("assets/glue-test/lang/" + locale + ".json");
            assertTrue(translations.has("key.glue-test.open_showcase_menu"));
            assertTrue(translations.has("item.glue-test.test_component.tooltip.use"));
            for (int preset = 0; preset < 5; preset++) {
                assertTrue(translations.has("item.glue-test.test_component.preset." + preset));
            }
        }
    }

    @Test
    void descriptorRequiresEveryDirectModule() throws IOException {
        JsonObject dependencies = resourceJson("fabric.mod.json").getAsJsonObject("depends");

        assertTrue(dependencies.has("glue"), "Missing required dependency glue");
        assertFalse(dependencies.has("glue-gametest"), "The client test helpers belong to the test mod only");
    }

    private static JsonObject resourceJson(String path) throws IOException {
        try (InputStream stream = ShowcaseContentResourcesTest.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing showcase resource: " + path);
            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }
}
