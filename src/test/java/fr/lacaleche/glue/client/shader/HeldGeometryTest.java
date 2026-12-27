package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

class HeldGeometryTest {

    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/item/diamond.png");
    private static final CustomGeometryRenderer GEOMETRY = (pose, buffer) -> {
    };

    private static final GluePipeline FIRST = pipeline("held_first");
    private static final GluePipeline SECOND = pipeline("held_second");

    private final HeldGeometry held = new HeldGeometry();

    @Test
    void eachPipelineIsDrawnOnceInTheOrderOfItsFirstSubmission() {
        hold(FIRST, new PoseStack());
        hold(SECOND, new PoseStack());
        hold(FIRST, new PoseStack());

        assertEquals(List.of("held_first x2", "held_second x1"), drained());
    }

    @Test
    void theCallersStackMayMoveOn() {
        PoseStack stack = new PoseStack();
        stack.translate(1.0f, 2.0f, 3.0f);
        hold(FIRST, stack);
        stack.translate(10.0f, 10.0f, 10.0f);

        held.drain((pipeline, submits) -> assertEquals(new Vector3f(1.0f, 2.0f, 3.0f),
                submits.getFirst().pose().pose().getTranslation(new Vector3f())));
    }

    @Test
    void whatWasDrawnIsNotDrawnAgain() {
        hold(FIRST, new PoseStack());
        drained();

        assertEquals(List.of(), drained());
    }

    @Test
    void aFailedDrawLeavesNothingToTheNextFrame() {
        hold(FIRST, new PoseStack());
        hold(SECOND, new PoseStack());

        assertThrows(IllegalStateException.class, () -> held.drain((pipeline, submits) -> {
            throw new IllegalStateException("draw");
        }));
        assertEquals(List.of(), drained());
    }

    @Test
    void aFrameThatNeverCompositesLeavesNothing() {
        HeldGeometry ofTheFrame = ShaderContext.get().heldGeometry();
        ofTheFrame.hold(FIRST, new PoseStack().last(), FIRST.renderType(TEXTURE), GEOMETRY);

        ShaderContext.get().endFrame();

        ofTheFrame.drain((pipeline, submits) -> fail("left by the frame before: " + submits));
    }

    private void hold(GluePipeline pipeline, PoseStack stack) {
        held.hold(pipeline, stack.last(), pipeline.renderType(TEXTURE), GEOMETRY);
    }

    private List<String> drained() {
        List<String> drawn = new ArrayList<>();
        held.drain((pipeline, submits) -> drawn.add(pipeline.getName() + " x" + submits.size()));
        return drawn;
    }

    private static GluePipeline pipeline(String name) {
        Identifier id = Identifier.fromNamespaceAndPath("glue-unit", name);
        return GluePipeline.builder(id, id, id).build();
    }
}
