package dev.lumenmc.maps.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: what one map costs this player. perMap 0 = free; item is the id of what is charged (empty when free). */
public record Cost(int perMap, String item) implements CustomPacketPayload {
    public static final Type<Cost> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmaps", "cost_v1"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Cost> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.perMap);
                buf.writeUtf(p.item, 256);
            },
            buf -> new Cost(buf.readVarInt(), buf.readUtf(256)));

    public boolean inEmptyMaps() {
        return item.equals("minecraft:map") || item.equals("map");
    }

    @Override
    public Type<Cost> type() {
        return TYPE;
    }
}
