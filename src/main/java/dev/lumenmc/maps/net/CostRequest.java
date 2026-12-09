package dev.lumenmc.maps.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: "what would a map cost me?", sent when the screen opens. */
public record CostRequest() implements CustomPacketPayload {
    public static final CostRequest INSTANCE = new CostRequest();
    public static final Type<CostRequest> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmaps", "cost_request_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CostRequest> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<CostRequest> type() {
        return TYPE;
    }
}
