package dev.lumenmc.maps;

import dev.lumenmc.maps.net.Answer;
import dev.lumenmc.maps.net.BeginUpload;
import dev.lumenmc.maps.net.CancelUpload;
import dev.lumenmc.maps.net.CommitUpload;
import dev.lumenmc.maps.net.Cost;
import dev.lumenmc.maps.net.CostRequest;
import dev.lumenmc.maps.net.UploadChunk;
import dev.lumenmc.maps.server.Delivery;
import dev.lumenmc.maps.server.Uploads;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LumenMaps implements ModInitializer {
    public static final String MODID = "lumenmaps";
    public static final Logger LOGGER = LoggerFactory.getLogger(MODID);

    @Override
    public void onInitialize() {
        Config.load();
        PayloadTypeRegistry.serverboundPlay().register(BeginUpload.TYPE, BeginUpload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(UploadChunk.TYPE, UploadChunk.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CommitUpload.TYPE, CommitUpload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CancelUpload.TYPE, CancelUpload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Answer.TYPE, Answer.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(CostRequest.TYPE, CostRequest.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(Cost.TYPE, Cost.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(CostRequest.TYPE, (p, ctx) -> ctx.server().execute(() -> {
            if (ServerPlayNetworking.canSend(ctx.player(), Cost.TYPE)) ctx.responseSender().sendPacket(Uploads.cost(ctx.player(), Config.INSTANCE));
        }));

        // each handler hops to the server thread; the rules live in Uploads
        ServerPlayNetworking.registerGlobalReceiver(BeginUpload.TYPE, (p, ctx) -> ctx.server().execute(() ->
                Uploads.begin(ctx.player(), p.gridW(), p.gridH(), System.currentTimeMillis())));
        ServerPlayNetworking.registerGlobalReceiver(UploadChunk.TYPE, (p, ctx) -> ctx.server().execute(() ->
                Uploads.chunk(ctx.player(), p.index(), p.data(), ctx.server().getTickCount(), System.currentTimeMillis())));
        ServerPlayNetworking.registerGlobalReceiver(CommitUpload.TYPE, (p, ctx) -> ctx.server().execute(() ->
                Uploads.commit(ctx.player(), System.currentTimeMillis())));
        ServerPlayNetworking.registerGlobalReceiver(CancelUpload.TYPE, (p, ctx) -> ctx.server().execute(() -> Uploads.cancel(ctx.player())));

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Uploads.forget(handler.getPlayer().getUUID()));
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 20 == 0) Uploads.expire(server, System.currentTimeMillis());
        });
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                Delivery.costItem(Config.INSTANCE);
            } catch (IllegalStateException e) {
                LOGGER.error("config/lumenmaps.json: {} (nobody can pay until it is fixed)", e.getMessage());
            }
        });
    }
}
