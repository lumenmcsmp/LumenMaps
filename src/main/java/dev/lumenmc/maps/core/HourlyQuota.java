package dev.lumenmc.maps.core;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Maps created per player in the last hour (rolling window). In memory: a server restart clears it. */
public final class HourlyQuota {
    private record Entry(long timeMs, int maps) {}

    private final Map<UUID, ArrayDeque<Entry>> used = new HashMap<>();

    private int usedNow(UUID who, long nowMs) {
        ArrayDeque<Entry> q = used.get(who);
        if (q == null) return 0;
        while (!q.isEmpty() && nowMs - q.peekFirst().timeMs >= Limits.HOUR_MS) q.pollFirst();
        int sum = 0;
        for (Entry e : q) sum += e.maps;
        if (q.isEmpty()) used.remove(who);
        return sum;
    }

    /** Maps the player may still create; Integer.MAX_VALUE when the limit is off (0). */
    public int remaining(UUID who, int limitPerHour, long nowMs) {
        if (limitPerHour <= 0) return Integer.MAX_VALUE;
        return Math.max(0, limitPerHour - usedNow(who, nowMs));
    }

    public void record(UUID who, int maps, long nowMs) {
        usedNow(who, nowMs); // prune old entries here too: with the limit off remaining() is never called and the queue would grow forever
        used.computeIfAbsent(who, k -> new ArrayDeque<>()).addLast(new Entry(nowMs, maps));
    }

    /** Milliseconds until the oldest entry leaves the window; 0 when nothing is counted. */
    public long msUntilFree(UUID who, long nowMs) {
        usedNow(who, nowMs);
        ArrayDeque<Entry> q = used.get(who);
        return q == null || q.isEmpty() ? 0 : Limits.HOUR_MS - (nowMs - q.peekFirst().timeMs);
    }

    public int entries(UUID who) {
        ArrayDeque<Entry> q = used.get(who);
        return q == null ? 0 : q.size();
    }

    public void forget(UUID who) {
        used.remove(who);
    }
}
