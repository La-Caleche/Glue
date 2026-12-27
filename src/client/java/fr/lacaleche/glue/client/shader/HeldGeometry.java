package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.SubmitNodeCollector.CustomGeometryRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Geometry submitted for the level that the game cannot draw through its pipeline, held until the world's image is
 * whole. Nothing stays past its frame.
 */
@Environment(EnvType.CLIENT)
final class HeldGeometry {

    /** By pipeline, in the order of their first submission. */
    private final Map<GluePipeline, List<Submit>> submits = new LinkedHashMap<>();

    void hold(GluePipeline pipeline, PoseStack.Pose pose, RenderType type, CustomGeometryRenderer geometry) {
        submits.computeIfAbsent(pipeline, held -> new ArrayList<>()).add(new Submit(pose.copy(), type, geometry));
    }

    /** Gives {@code draw} what each pipeline holds, and holds nothing any more, even when it throws. */
    void drain(BiConsumer<GluePipeline, List<Submit>> draw) {
        try {
            submits.forEach(draw);
        } finally {
            clear();
        }
    }

    void clear() {
        submits.clear();
    }

    /** @param type of the pipeline it is held for */
    record Submit(PoseStack.Pose pose, RenderType type, CustomGeometryRenderer geometry) {
    }
}
