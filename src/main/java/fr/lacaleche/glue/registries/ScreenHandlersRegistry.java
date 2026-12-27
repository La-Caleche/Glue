package fr.lacaleche.glue.registries;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.util.function.Function;

public class ScreenHandlersRegistry extends GlueRegistry {

    public ScreenHandlersRegistry(String modId) {
        super(modId);
    }

    public ScreenHandlersRegistry(String modId, Function<String, Identifier> idFunction) {
        super(modId, idFunction);
    }

    public <T extends AbstractContainerMenu, D extends CustomPacketPayload> ExtendedMenuType<T, D> register(
            String id, ExtendedMenuType.ExtendedFactory<T, D> factory,
            StreamCodec<? super RegistryFriendlyByteBuf, D> packetCodec
    ) {
        return Registry.register(BuiltInRegistries.MENU, this.id(id), new ExtendedMenuType<>(factory, packetCodec));
    }
}
