package dev.lumenmc.maps.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** C2S: "all chunks sent, create the maps". */
public record CommitUpload() implements CustomPacketPayload {
    public static final CommitUpload INSTANCE = new CommitUpload();
    public static final Type<CommitUpload> TYPE = new Type<>(Identifier.fromNamespaceAndPath("lumenmaps", "commit_v2"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CommitUpload> CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<CommitUpload> type() {
        return TYPE;
    }
}
