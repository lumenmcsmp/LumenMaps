package dev.lumenmc.maps.client;

import dev.lumenmc.maps.core.Limits;
import dev.lumenmc.maps.core.Result;
import dev.lumenmc.maps.net.BeginUpload;
import dev.lumenmc.maps.net.CancelUpload;
import dev.lumenmc.maps.net.CommitUpload;
import dev.lumenmc.maps.net.Cost;
import dev.lumenmc.maps.net.CostRequest;
import dev.lumenmc.maps.net.UploadChunk;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Sends the quantized maps to the server a few chunks per tick, after the server said READY. */
public final class ClientUploader {
    public enum State { IDLE, WAITING, SENDING, DONE, REFUSED }

    /** Well under the server's per-tick limit. */
    static final int CHUNKS_PER_TICK = 2;

    /** The wire, swappable so the state machine can be tested without a connection. */
    interface Wire {
        boolean canSend(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type);

        void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload payload);
    }

    static Wire wire = new Wire() {
        @Override
        public boolean canSend(net.minecraft.network.protocol.common.custom.CustomPacketPayload.Type<?> type) {
            return ClientPlayNetworking.canSend(type);
        }

        @Override
        public void send(net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
            ClientPlayNetworking.send(payload);
        }
    };

    private static State state = State.IDLE;
    private static byte[][] maps;
    private static int next;
    private static int total;
    private static Result refusal;
    private static int refusalArg;
    private static Cost cost;

    private ClientUploader() {}

    public static State state() {
        return state;
    }

    /** Why the last request was refused (meaningful in state REFUSED), and the number that came with it. */
    public static Result refusal() {
        return refusal;
    }

    public static int refusalArg() {
        return refusalArg;
    }

    /** What a map costs here, or null while unknown (not answered yet, or a server older than 0.2.1). */
    public static Cost cost() {
        return cost;
    }

    public static void onCost(Cost c) {
        cost = c;
    }

    /** Forgets the last price and asks the server again (it depends on the player's op level and permissions). */
    public static void askCost() {
        cost = null;
        if (wire.canSend(CostRequest.TYPE)) wire.send(CostRequest.INSTANCE);
    }

    public static boolean busy() {
        return state == State.WAITING || state == State.SENDING;
    }

    /** 0..100 */
    public static int percent() {
        return total == 0 ? 0 : next * 100 / total;
    }

    public static boolean start(byte[][] tiles, int gridW, int gridH) {
        if (busy() || !wire.canSend(BeginUpload.TYPE)) return false;
        maps = tiles;
        next = 0;
        total = Limits.totalChunks(gridW, gridH);
        state = State.WAITING;
        wire.send(new BeginUpload(gridW, gridH));
        return true;
    }

    public static void cancel() {
        if (busy() && wire.canSend(CancelUpload.TYPE)) wire.send(CancelUpload.INSTANCE);
        reset();
    }

    public static void reset() {
        state = State.IDLE;
        maps = null;
    }

    /** The server's answer to Begin or Commit. */
    public static void onAnswer(Result r, int arg) {
        if (r == Result.READY && state == State.WAITING) state = State.SENDING;
        else if (r == Result.OK) {
            state = State.DONE;
            maps = null;
        } else if (r != Result.READY) {
            state = State.REFUSED;
            refusal = r;
            refusalArg = arg;
            maps = null;
        }
    }

    public static void tick() {
        if (state != State.SENDING || maps == null) return;
        // left the world (or the server went away) mid-upload: sending now would throw on the title screen
        if (!wire.canSend(UploadChunk.TYPE)) {
            reset();
            return;
        }
        for (int i = 0; i < CHUNKS_PER_TICK && next < total; i++, next++) {
            wire.send(new UploadChunk(next, Limits.chunkOf(maps[next / Limits.CHUNKS_PER_MAP], next % Limits.CHUNKS_PER_MAP)));
        }
        if (next >= total) {
            wire.send(CommitUpload.INSTANCE);
            state = State.WAITING; // now waiting for OK
        }
    }
}
