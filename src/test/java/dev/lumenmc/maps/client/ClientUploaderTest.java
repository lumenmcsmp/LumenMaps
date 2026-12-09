package dev.lumenmc.maps.client;

import static org.junit.jupiter.api.Assertions.*;

import dev.lumenmc.maps.core.Limits;
import dev.lumenmc.maps.core.Result;
import dev.lumenmc.maps.core.Tiler;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ClientUploaderTest {
    private final List<CustomPacketPayload> sent = new ArrayList<>();
    private boolean connected = true;
    private final ClientUploader.Wire saved = ClientUploader.wire;

    ClientUploaderTest() {
        ClientUploader.wire = new ClientUploader.Wire() {
            @Override
            public boolean canSend(CustomPacketPayload.Type<?> type) {
                return connected;
            }

            @Override
            public void send(CustomPacketPayload payload) {
                if (!connected) throw new IllegalStateException("Cannot send packets when not in game!");
                sent.add(payload);
            }
        };
    }

    @AfterEach
    void restore() {
        ClientUploader.reset();
        ClientUploader.wire = saved;
    }

    @Test
    void aMissingItemsRefusalKeepsHowManyAreNeededForTheScreen() {
        assertTrue(ClientUploader.start(new byte[][]{new byte[Tiler.MAP_BYTES]}, 1, 1));
        ClientUploader.onAnswer(Result.NO_ITEMS, 4);
        assertEquals(ClientUploader.State.REFUSED, ClientUploader.state());
        assertEquals(Result.NO_ITEMS, ClientUploader.refusal());
        assertEquals(4, ClientUploader.refusalArg());
        ClientUploader.tick();
        assertEquals(1, sent.size(), "nothing else is sent after a refusal");
    }

    @Test
    void theNoItemsAnswerTellsEmptyMapsFromOtherItems() {
        var cfg = new dev.lumenmc.maps.Config();
        assertEquals(4, Limits.noItemsArg(cfg, 4));
        cfg.costItem = "minecraft:diamond";
        assertEquals(-4, Limits.noItemsArg(cfg, 4));
    }

    @Test
    void theCostIsAskedAgainEveryTimeTheScreenOpens() {
        ClientUploader.onCost(new dev.lumenmc.maps.net.Cost(0, ""));
        ClientUploader.askCost();
        assertNull(ClientUploader.cost(), "an old answer is not shown");
        assertEquals(dev.lumenmc.maps.net.CostRequest.INSTANCE, sent.getLast());
        ClientUploader.onCost(new dev.lumenmc.maps.net.Cost(1, "minecraft:map"));
        assertTrue(ClientUploader.cost().inEmptyMaps());
    }

    @Test
    void sendsTwoChunksPerTickThenCommits() {
        assertTrue(ClientUploader.start(new byte[][]{new byte[Tiler.MAP_BYTES]}, 1, 1));
        ClientUploader.tick();
        assertEquals(1, sent.size(), "nothing but Begin before the server says READY");
        ClientUploader.onAnswer(Result.READY, 0);
        ClientUploader.tick();
        assertEquals(1 + ClientUploader.CHUNKS_PER_TICK, sent.size());
        ClientUploader.tick();
        assertEquals(1 + Limits.CHUNKS_PER_MAP + 1, sent.size(), "4 chunks and the commit");
        assertEquals(ClientUploader.State.WAITING, ClientUploader.state());
    }

    @Test
    void leavingTheServerMidUploadDoesNotThrowOnTheNextTick() {
        assertTrue(ClientUploader.start(new byte[][]{new byte[Tiler.MAP_BYTES]}, 1, 1));
        ClientUploader.onAnswer(Result.READY, 0);
        ClientUploader.tick();
        connected = false; // disconnected: the title screen keeps ticking
        assertDoesNotThrow(ClientUploader::tick);
        assertFalse(ClientUploader.busy());
        assertEquals(ClientUploader.State.IDLE, ClientUploader.state());
    }

    @Test
    void onlyHttpsLinksAreFetched() {
        for (String url : new String[]{"http://example.com/a.png", "HTTP://example.com/a.png", "ftp://example.com/a.png", "gopher://x/a"}) {
            var e = assertThrows(ImageSource.LoadException.class, () -> ImageSource.load(url), url);
            assertEquals("url", e.reason, url);
        }
        assertEquals("not_found", assertThrows(ImageSource.LoadException.class, () -> ImageSource.load("   ")).reason);
        assertEquals("not_found", assertThrows(ImageSource.LoadException.class, () -> ImageSource.load("/definitely/not/here.png")).reason);
    }
}
