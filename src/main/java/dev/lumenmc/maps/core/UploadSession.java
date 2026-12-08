package dev.lumenmc.maps.core;

import java.util.BitSet;

/** The maps of one picture while its chunks arrive. Strict: wrong sizes, repeated or unknown chunks and impossible colors are refused. */
public final class UploadSession {
    public final int gridW, gridH;
    private final byte[][] maps;
    private final BitSet got;
    private final int total;
    public long lastActivityMs;

    public UploadSession(int gridW, int gridH, long nowMs) {
        this.gridW = gridW;
        this.gridH = gridH;
        this.maps = new byte[gridW * gridH][Tiler.MAP_BYTES];
        this.total = Limits.totalChunks(gridW, gridH);
        this.got = new BitSet(total);
        this.lastActivityMs = nowMs;
    }

    /** @return OK when stored, INVALID when the chunk must make the whole upload fail */
    public Result accept(int index, byte[] data, long nowMs) {
        if (index < 0 || index >= total || data == null || data.length != Limits.CHUNK_SIZE) return Result.INVALID;
        if (got.get(index)) return Result.INVALID;
        for (byte b : data) if (!MapPalette.isValid(b)) return Result.INVALID;
        int map = index / Limits.CHUNKS_PER_MAP, part = index % Limits.CHUNKS_PER_MAP;
        System.arraycopy(data, 0, maps[map], part * Limits.CHUNK_SIZE, Limits.CHUNK_SIZE);
        got.set(index);
        lastActivityMs = nowMs;
        return Result.OK;
    }

    public boolean isComplete() {
        return got.cardinality() == total;
    }

    public int received() {
        return got.cardinality();
    }

    public int mapCount() {
        return maps.length;
    }

    public byte[][] maps() {
        return maps;
    }

    public boolean expired(long nowMs, long timeoutMs) {
        return nowMs - lastActivityMs > timeoutMs;
    }
}
