package fr.lacaleche.glue.testmod.gametest.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** The item model {@value #ID}, drawn in the first-person hand as the running scenario says. */
public final class HandItem implements ClientModInitializer {

    static final String ID = "glue-showcase-tests:in_hand";

    /** Submits the item, in the unit cube of its pose. Called for each frame that shows it. */
    static BiConsumer<PoseStack, SubmitNodeCollector> look = (pose, collector) -> { };

    @Override
    public void onInitializeClient() {
        SpecialModelRenderers.ID_MAPPER.put(Identifier.parse(ID), Unbaked.CODEC);
    }

    private record Unbaked() implements SpecialModelRenderer.Unbaked<Void> {

        private static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

        @Override
        public SpecialModelRenderer<Void> bake(SpecialModelRenderer.BakingContext context) {
            return new Renderer();
        }

        @Override
        public MapCodec<Unbaked> type() {
            return CODEC;
        }
    }

    private static final class Renderer implements SpecialModelRenderer<Void> {

        @Override
        public void submit(@Nullable Void argument, PoseStack pose, SubmitNodeCollector collector, int lightCoords,
                           int overlayCoords, boolean hasFoil, int outlineColor) {
            look.accept(pose, collector);
        }

        @Override
        public void getExtents(Consumer<Vector3fc> output) {
            // Nothing asks for the size of an item that is only held.
        }

        @Override
        public @Nullable Void extractArgument(ItemStack stack) {
            return null;
        }
    }
}
