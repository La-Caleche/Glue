package fr.lacaleche.glue.client.registries;

import fr.lacaleche.glue.registries.BlocksRendererRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BlocksRendererRegistryTest {

    @Test
    void rgbTintIsOpaque() {
        List<BlockTintSource> tints = new ArrayList<>();
        BlocksRendererRegistry registry = new BlocksRendererRegistry() {
            @Override
            public void registerTint(Block block, BlockTintSource provider) {
                tints.add(provider);
            }
        };

        registry.registerTint(null, 0x3495EB);

        assertEquals(0xFF3495EB, tints.getFirst().color(null));
    }
}
