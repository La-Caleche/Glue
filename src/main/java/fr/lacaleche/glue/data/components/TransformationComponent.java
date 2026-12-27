package fr.lacaleche.glue.data.components;

import com.mojang.math.Transformation;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ExtraCodecs;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public record TransformationComponent(
        Vector3f translation, Quaternionf leftRotation, Vector3f scale, Quaternionf rightRotation) {

    public static final TransformationComponent DEFAULT = new TransformationComponent(
            new Vector3f(), new Quaternionf(), new Vector3f(1f, 1f, 1f), new Quaternionf());

    private static final Codec<Vector3f> VECTOR_CODEC = ExtraCodecs.VECTOR3F.xmap(Vector3f::new, vector -> vector);
    private static final Codec<Quaternionf> ROTATION_CODEC = ExtraCodecs.QUATERNIONF.xmap(Quaternionf::new, rotation -> rotation);
    private static final StreamCodec<ByteBuf, Vector3f> VECTOR_PACKET_CODEC =
            ByteBufCodecs.VECTOR3F.map(Vector3f::new, vector -> vector);
    private static final StreamCodec<ByteBuf, Quaternionf> ROTATION_PACKET_CODEC =
            ByteBufCodecs.QUATERNIONF.map(Quaternionf::new, rotation -> rotation);

    public static final Codec<TransformationComponent> CODEC = RecordCodecBuilder.create(
            instance -> instance.group(
                            VECTOR_CODEC.fieldOf("translation").forGetter(TransformationComponent::translation),
                            ROTATION_CODEC.fieldOf("left_rotation")
                                    .forGetter(TransformationComponent::leftRotation),
                            VECTOR_CODEC.fieldOf("scale").forGetter(TransformationComponent::scale),
                            ROTATION_CODEC.fieldOf("right_rotation")
                                    .forGetter(TransformationComponent::rightRotation))
                    .apply(instance, TransformationComponent::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, TransformationComponent> PACKET_CODEC = StreamCodec
            .composite(
                    VECTOR_PACKET_CODEC, TransformationComponent::translation,
                    ROTATION_PACKET_CODEC, TransformationComponent::leftRotation,
                    VECTOR_PACKET_CODEC, TransformationComponent::scale,
                    ROTATION_PACKET_CODEC, TransformationComponent::rightRotation,
                    TransformationComponent::new);

    public Transformation toTransformation() {
        Transformation leftTransform = new Transformation(translation, leftRotation, new Vector3f(1f, 1f, 1f), null);
        Transformation scaleTransform = new Transformation(new Vector3f(), new Quaternionf(), scale, null);
        Transformation rightTransform = new Transformation(new Vector3f(), rightRotation, new Vector3f(1f, 1f, 1f), null);
        return leftTransform.compose(scaleTransform).compose(rightTransform);
    }
}