package dev.lumenmc.maps.net;

import dev.lumenmc.maps.core.Result;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** S2C: how the server took the last request. READY = start sending chunks, OK = maps delivered, anything else = refused (details are in chat). */
public record Answer(Result result, int arg) implements CustomPacketPayload {
    public static final Type<Answer> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmaps", "answer_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, Answer> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeByte(p.result.ordinal());
                buf.writeVarInt(p.arg);
            },
            buf -> new Answer(Result.fromCode(buf.readByte()), buf.readVarInt()));

    @Override
    public Type<Answer> type() {
        return TYPE;
    }
}
