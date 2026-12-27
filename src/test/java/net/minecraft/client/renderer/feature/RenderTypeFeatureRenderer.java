package net.minecraft.client.renderer.feature;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;

/** Stands in for the game's, which needs a GPU, so that unit tests run the renderers built on it. */
public abstract class RenderTypeFeatureRenderer<Submit extends SubmitNode> implements FeatureRenderer<Submit> {

    private Function<RenderType, VertexConsumer> buffers;

    /** Writes {@code submits} into what {@code buffers} gives for their types. */
    public final void write(List<Submit> submits, Function<RenderType, VertexConsumer> buffers) {
        this.buffers = buffers;
        buildGroup(null, submits);
    }

    @Override
    public final void prepareGroup(FeatureFrameContext context, List<Submit> submits, boolean strictlyOrdered) {
        throw new UnsupportedOperationException("A unit test calls write");
    }

    @Override
    public void executeGroup(FeatureFrameContext context, @Nullable OitStage stage, RenderPass renderPass,
                             int groupIndex, List<Submit> submits, boolean strictlyOrdered) {
        throw new UnsupportedOperationException("A unit test calls write");
    }

    protected abstract void buildGroup(FeatureFrameContext context, List<Submit> submits);

    protected final VertexConsumer getVertexBuilder(RenderType renderType) {
        return buffers.apply(renderType);
    }
}
