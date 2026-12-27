package fr.lacaleche.glue.registries;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.color.block.BlockTintSources;
import net.minecraft.util.ARGB;
import net.minecraft.world.level.block.Block;

import java.util.List;

@Environment(EnvType.CLIENT)
public class BlocksRendererRegistry {

    /** Tints a block's faces of tint index 0 with an RGB colour. */
    public void registerTint(Block block, int color) {
        // A tint multiplies the alpha too, and an RGB colour has none.
        this.registerTint(block, BlockTintSources.constant(ARGB.opaque(color)));
    }

    /** Tints a block's faces of tint index 0 with another block's map colour. */
    public void registerTint(Block block, Block reference) {
        this.registerTint(block, reference.defaultMapColor().col);
    }

    /** Tints a block's faces of tint index 0 with the ARGB colour the provider gives, alpha included. */
    public void registerTint(Block block, BlockTintSource provider) {
        BlockColorRegistry.register(List.of(provider), block);
    }
}
