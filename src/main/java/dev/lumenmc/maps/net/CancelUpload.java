package dev.lumenmc.maps.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: "forget my upload". */
public record CancelUpload() implements CustomPacketPayload {
    public static final CancelUpload INSTANCE = new CancelUpload();
    public static final Type<CancelUpload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmaps", "cancel_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CancelUpload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<CancelUpload> type() {
        return TYPE;
    }
}
