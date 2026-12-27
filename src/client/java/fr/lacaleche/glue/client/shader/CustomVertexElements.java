package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.system.MemoryUtil;

/**
 * Writes the vertex elements the game has no setter for, in a {@link com.mojang.renderpearl.api.vertex.VertexFormat}
 * that names elements of its own. The game does not check that they were written: a vertex left without one holds
 * whatever the memory held.
 */
@Environment(EnvType.CLIENT)
public final class CustomVertexElements {

    private CustomVertexElements() {
    }

    /**
     * Writes the float element of the vertex being built that has the name of {@code element}. Like the game's
     * setters it writes nothing when the consumer's format has none.
     *
     * @throws IllegalArgumentException when {@code consumer} is not a {@link BufferBuilder} with a vertex begun, or
     *                                  the element does not hold as many floats as {@code values}
     */
    public static void put(VertexConsumer consumer, VertexFormatElement element, float... values) {
        long pointer = pointer(consumer, element, values.length);
        if (pointer == MemoryUtil.NULL) return;
        for (int index = 0; index < values.length; index++)
            MemoryUtil.memPutFloat(pointer + 4L * index, values[index]);
    }

    /** {@link #put(VertexConsumer, VertexFormatElement, float...)} for a four-float element, allocating nothing. */
    public static void put(VertexConsumer consumer, VertexFormatElement element, float x, float y, float z, float w) {
        long pointer = pointer(consumer, element, 4);
        if (pointer == MemoryUtil.NULL) return;
        MemoryUtil.memPutFloat(pointer, x);
        MemoryUtil.memPutFloat(pointer + 4L, y);
        MemoryUtil.memPutFloat(pointer + 8L, z);
        MemoryUtil.memPutFloat(pointer + 12L, w);
    }

    /** Where the element of the vertex being built is written, {@code NULL} when the consumer's format has none. */
    private static long pointer(VertexConsumer consumer, VertexFormatElement element, int count) {
        if (!(consumer instanceof BufferBuilder builder))
            throw new IllegalArgumentException("Custom elements are written to a BufferBuilder, not " + consumer.getClass().getName());
        VertexFormatElement written = builder.format.getElement(element.name());
        if (written == null) return MemoryUtil.NULL;
        GpuFormat format = written.format();
        if (format.componentType() != GpuFormat.ComponentType.FLOAT_32 || format.componentCount() != count)
            throw new IllegalArgumentException("Element " + written + " does not hold " + count + " floats");
        if (builder.vertexPointer == -1L)
            throw new IllegalArgumentException("Element " + written + " needs a vertex begun by addVertex");
        return builder.vertexPointer + written.offset();
    }
}
