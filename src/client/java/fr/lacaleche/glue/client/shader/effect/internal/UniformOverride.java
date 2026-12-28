package fr.lacaleche.glue.client.shader.effect.internal;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import fr.lacaleche.glue.client.mixin.shader.post.PostChainAccessor;
import fr.lacaleche.glue.client.mixin.shader.post.PostPassAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** Replaces a uniform block of a post effect while it is drawn. */
@Environment(EnvType.CLIENT)
final class UniformOverride {

    private UniformOverride() {
    }

    /**
     * Runs {@code drawing} while each pass that has the block reads what {@code writer} fills it with. The game keeps
     * one chain per id for whoever shows it: the buffers its JSON filled are back when this returns or throws.
     */
    @SuppressWarnings("PMD.CloseResource") // The chain owns the buffers of its JSON, the finally closes the others.
    static void during(PostChain chain, String blockName, Consumer<Std140Builder> writer, Runnable drawing) {
        List<Replaced> replaced = new ArrayList<>();
        try {
            for (PostPass pass : ((PostChainAccessor) chain).glue$getPasses()) {
                Map<String, GpuBuffer> buffers = ((PostPassAccessor) pass).glue$getCustomUniforms();
                GpuBuffer fromJson = buffers.get(blockName);
                if (fromJson == null) continue;

                GpuBuffer written = fill(blockName, (int) fromJson.size(), writer);
                buffers.put(blockName, written);
                replaced.add(new Replaced(buffers, fromJson, written));
            }
            if (replaced.isEmpty()) {
                throw new IllegalStateException("No pass of " + chain.id() + " has a uniform block " + blockName);
            }

            drawing.run();
        } finally {
            for (Replaced block : replaced) {
                block.buffers.put(blockName, block.fromJson);
                block.written.close();
            }
        }
    }

    private static GpuBuffer fill(String blockName, int size, Consumer<Std140Builder> writer) {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            Std140Builder values = Std140Builder.onStack(stack, size);
            writer.accept(values);
            ByteBuffer bytes = values.get();
            if (bytes.remaining() != size) {
                throw new IllegalStateException("Uniform block " + blockName + " is " + size + " bytes long, "
                        + bytes.remaining() + " were written");
            }

            return RenderSystem.getDevice().createBuffer(() -> "Glue " + blockName, GpuBuffer.USAGE_UNIFORM, bytes);
        }
    }

    /** A pass's buffers by block name, and the two that took turns in it. */
    private record Replaced(Map<String, GpuBuffer> buffers, GpuBuffer fromJson, GpuBuffer written) {
    }
}
