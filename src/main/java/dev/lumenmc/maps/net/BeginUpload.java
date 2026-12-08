package dev.lumenmc.maps.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: "I want to create a picture of gridW x gridH maps". The server answers with {@link Answer}. Bump the _v2 suffix if a field changes. */
public record BeginUpload(int gridW, int gridH) implements CustomPacketPayload {
    public static final Type<BeginUpload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmaps", "begin_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BeginUpload> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeByte(p.gridW);
                buf.writeByte(p.gridH);
            },
            buf -> new BeginUpload(buf.readByte(), buf.readByte()));

    @Override
    public Type<BeginUpload> type() {
        return TYPE;
    }
}
