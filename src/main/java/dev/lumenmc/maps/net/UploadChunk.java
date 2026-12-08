package dev.lumenmc.maps.net;

import dev.lumenmc.maps.core.Limits;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: one piece of the picture. Index = map * 4 + part; data is exactly {@link Limits#CHUNK_SIZE} map color bytes. */
public record UploadChunk(int index, byte[] data) implements CustomPacketPayload {
    public static final Type<UploadChunk> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmaps", "chunk_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UploadChunk> CODEC = StreamCodec.of(
            (buf, p) -> {
                buf.writeVarInt(p.index);
                buf.writeByteArray(p.data);
            },
            // the read is capped at the chunk size, so a hostile client cannot make the server allocate more
            buf -> new UploadChunk(buf.readVarInt(), buf.readByteArray(Limits.CHUNK_SIZE)));

    @Override
    public Type<UploadChunk> type() {
        return TYPE;
    }
}
