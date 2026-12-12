package dev.lumenmc.maps.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.lumenmc.maps.LumenMaps;
import dev.lumenmc.maps.net.Answer;
import dev.lumenmc.maps.net.BeginUpload;
import dev.lumenmc.maps.net.Cost;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** The key and the /lumenui maps command open the picture screen. Without the mod on the server they only say so. */
public final class LumenMapsClient implements ClientModInitializer {
    private static KeyMapping openKey;
    private static boolean pendingOpen;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(LumenMaps.MODID, "main"));
        // No default key: players pick one in Controls so it never collides with anything.
        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.lumenmaps.open",
                InputConstants.Type.KEYBOARD, InputConstants.UNKNOWN.getValue(), category));

        ClientPlayNetworking.registerGlobalReceiver(Answer.TYPE, (payload, ctx) -> ctx.client().execute(() -> ClientUploader.onAnswer(payload.result(), payload.arg())));

        ClientPlayNetworking.registerGlobalReceiver(Cost.TYPE, (payload, ctx) -> ctx.client().execute(() -> ClientUploader.onCost(payload)));

        // a half-sent picture belongs to the connection it started on
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientUploader.reset());

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registry) ->
                dispatcher.register(ClientCommands.literal("lumenui").then(ClientCommands.literal("maps").executes(c -> {
                    pendingOpen = true; // the chat screen closes after the command, so open ours on the next tick
                    return 1;
                }))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            ClientUploader.tick();
            boolean open = pendingOpen;
            pendingOpen = false;
            while (openKey.consumeClick()) open = true;
            if (open && client.player != null) openScreen(client);
        });
    }

    private static void openScreen(Minecraft client) {
        if (!FabricLoader.getInstance().isModLoaded("lumenui")) {
            client.player.sendOverlayMessage(Component.translatable("lumenmaps.no_ui"));
            return;
        }
        if (!ClientPlayNetworking.canSend(BeginUpload.TYPE)) {
            client.player.sendOverlayMessage(Component.translatable("lumenmaps.no_server"));
            return;
        }
        // The screen class refers to LumenUI, so it is only touched when LumenUI is present.
        client.setScreenAndShow(new dev.lumenmc.maps.client.gui.ImageScreen(client.gui.screen()));
    }
}
