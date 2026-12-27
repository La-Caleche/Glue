package fr.lacaleche.glue.client.shader;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
import fr.lacaleche.glue.client.shader.internal.NoopVertexConsumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CustomVertexElementsTest {

    private static final VertexFormat FORMAT = VertexFormat.builder(0)
            .addAttribute("Position", GpuFormat.RGB32_FLOAT)
            .addAttribute("Curve", GpuFormat.RGBA32_FLOAT)
            .addAttribute("Age", GpuFormat.R32_FLOAT)
            .build();
    private static final VertexFormatElement CURVE = FORMAT.getElement("Curve");
    private static final VertexFormatElement AGE = FORMAT.getElement("Age");

    private final ByteBufferBuilder memory = new ByteBufferBuilder(256);

    @AfterEach
    void freeTheVertices() {
        memory.close();
    }

    @Test
    void valuesLandInTheVertexBeingBuilt() {
        BufferBuilder builder = new BufferBuilder(memory, PrimitiveTopology.POINTS, FORMAT);
        for (int vertex = 0; vertex < 2; vertex++) {
            builder.addVertex(vertex, 0.0F, 0.0F);
            CustomVertexElements.put(builder, CURVE, vertex + 1.0F, vertex + 2.0F, vertex + 3.0F, vertex + 4.0F);
            CustomVertexElements.put(builder, AGE, new float[]{vertex + 5.0F});
        }

        try (MeshData mesh = builder.buildOrThrow()) {
            ByteBuffer vertices = mesh.vertexBuffer();
            for (int vertex = 0; vertex < 2; vertex++) {
                int start = vertex * FORMAT.getVertexSize();
                assertEquals(vertex, vertices.getFloat(start));
                for (int value = 0; value < 4; value++)
                    assertEquals(vertex + 1.0F + value, vertices.getFloat(start + CURVE.offset() + 4 * value));
                assertEquals(vertex + 5.0F, vertices.getFloat(start + AGE.offset()));
            }
        }
    }

    @Test
    void aFormatWithoutTheElementIsLeftAsItIs() {
        BufferBuilder builder = new BufferBuilder(memory, PrimitiveTopology.POINTS, DefaultVertexFormat.POSITION);
        builder.addVertex(1.0F, 2.0F, 3.0F);

        assertDoesNotThrow(() -> CustomVertexElements.put(builder, CURVE, 9.0F, 9.0F, 9.0F, 9.0F));

        try (MeshData mesh = builder.buildOrThrow()) {
            assertEquals(3.0F, mesh.vertexBuffer().getFloat(8));
        }
    }

    @Test
    void theNumberOfValuesMustBeTheElements() {
        BufferBuilder builder = new BufferBuilder(memory, PrimitiveTopology.POINTS, FORMAT);
        builder.addVertex(0.0F, 0.0F, 0.0F);

        assertThrows(IllegalArgumentException.class, () -> CustomVertexElements.put(builder, CURVE, new float[]{1.0F, 2.0F}));
        assertThrows(IllegalArgumentException.class, () -> CustomVertexElements.put(builder, AGE, 1.0F, 2.0F, 3.0F, 4.0F));
    }

    @Test
    void writingNeedsABufferBuilderWithAVertexBegun() {
        BufferBuilder empty = new BufferBuilder(memory, PrimitiveTopology.POINTS, FORMAT);

        assertThrows(IllegalArgumentException.class, () -> CustomVertexElements.put(empty, CURVE, 1.0F, 2.0F, 3.0F, 4.0F));
        assertThrows(IllegalArgumentException.class,
                () -> CustomVertexElements.put(NoopVertexConsumer.INSTANCE, CURVE, 1.0F, 2.0F, 3.0F, 4.0F));
    }
}
