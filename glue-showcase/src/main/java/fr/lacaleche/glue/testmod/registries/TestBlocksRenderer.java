package fr.lacaleche.glue.testmod.registries;

import fr.lacaleche.glue.client.render.model.GlueBlockModels;
import fr.lacaleche.glue.registries.BlocksRendererRegistry;
import fr.lacaleche.glue.testmod.TestmodClient;
import fr.lacaleche.glue.testmod.blocks.demo.TestChairBlock;
import fr.lacaleche.glue.testmod.render.block.entity.TestAdditiveSpriteBlockEntityRenderer;
import fr.lacaleche.glue.testmod.render.block.entity.TestOutlineBlockEntityRenderer;
import fr.lacaleche.glue.testmod.render.block.entity.TestShaderBlockEntityRenderer;
import fr.lacaleche.glue.testmod.render.block.entity.TestSpinningBlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.world.level.block.Blocks;

/**
 * Wires each block entity to its {@link net.minecraft.client.renderer.blockentity.BlockEntityRenderer}, and
 * demonstrates Glue's {@link BlocksRendererRegistry#registerTint}: the chair's template is tinted, as in Occamod,
 * with the map colour of the wood it stands for.
 */
public class TestBlocksRenderer {

    public static final BlocksRendererRegistry REGISTRY = new BlocksRendererRegistry();

    public static void registerBlocksRenderer() {
        TestmodClient.LOGGER.info("Registering blocks renderer settings");

        BlockEntityRenderers.register(TestBlockEntities.OUTLINE_BLOCK_ENTITY, TestOutlineBlockEntityRenderer::new);
        BlockEntityRenderers.register(TestBlockEntities.SPINNING_BLOCK_ENTITY, TestSpinningBlockEntityRenderer::new);
        BlockEntityRenderers.register(TestBlockEntities.SHADER_BLOCK_ENTITY, TestShaderBlockEntityRenderer::new);
        BlockEntityRenderers.register(TestBlockEntities.ADDITIVE_SPRITE_BLOCK_ENTITY, TestAdditiveSpriteBlockEntityRenderer::new);

        REGISTRY.registerTint(TestBlocks.TEST_CHAIR_BLOCK, Blocks.OAK_PLANKS);
        GlueBlockModels.rotation16(TestBlocks.TEST_CHAIR_BLOCK, TestChairBlock.ROTATION);
    }
}
