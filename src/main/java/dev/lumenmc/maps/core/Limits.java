package dev.lumenmc.maps.core;

import dev.lumenmc.maps.Config;

/** Size and quota rules, free of Minecraft classes so they can be unit tested. */
public final class Limits {
    /** Colors per chunk. A map is 16384 bytes, so four chunks. Small enough for any packet limit. */
    public static final int CHUNK_SIZE = 4096;
    public static final int CHUNKS_PER_MAP = Tiler.MAP_BYTES / CHUNK_SIZE;
    /** The server drops an upload that sends more chunks than this in one tick. */
    public static final int MAX_CHUNKS_PER_TICK = 8;
    /** A new upload may start only this long after the last one began. */
    public static final long MIN_BEGIN_INTERVAL_MS = 1000;
    public static final long HOUR_MS = 3_600_000L;

    private Limits() {}

    /** Biggest side of the grid the server accepts. */
    public static int maxSide(Config cfg) {
        return Math.min(Config.HARD_MAX_SIDE, cfg.maxMapsPerImage);
    }

    /** First rule that refuses a grid of this size, or OK. */
    public static Result checkGrid(Config cfg, int gridW, int gridH) {
        if (!cfg.enabled) return Result.DISABLED;
        if (gridW < 1 || gridH < 1 || gridW > Config.HARD_MAX_SIDE || gridH > Config.HARD_MAX_SIDE) return Result.BAD_SIZE;
        if (gridW * gridH > Math.min(cfg.maxMapsPerImage, Config.HARD_MAX_MAPS)) return Result.TOO_MANY;
        return Result.OK;
    }

    /** Chunks in a whole upload. */
    public static int totalChunks(int gridW, int gridH) {
        return gridW * gridH * CHUNKS_PER_MAP;
    }

    /** Splits one map into the chunks sent over the network; chunk i of map m has index m * CHUNKS_PER_MAP + i. */
    public static byte[] chunkOf(byte[] map, int part) {
        byte[] out = new byte[CHUNK_SIZE];
        System.arraycopy(map, part * CHUNK_SIZE, out, 0, CHUNK_SIZE);
        return out;
    }

    /** What the NO_ITEMS answer carries: the total cost, positive when it is paid in empty maps, negative for another item. */
    public static int noItemsArg(Config cfg, int cost) {
        String item = cfg.costItem.trim();
        return item.equals("minecraft:map") || item.equals("map") ? cost : -cost;
    }

    /** Total items to charge. Overflow-safe. */
    public static int totalCost(Config cfg, int mapCount) {
        if (cfg.isFree()) return 0;
        return (int) Math.min(Integer.MAX_VALUE, (long) cfg.costPerMap * mapCount);
    }
}
