package dev.lumenmc.maps.server;

import dev.lumenmc.maps.Config;
import dev.lumenmc.maps.Lang;
import dev.lumenmc.maps.LumenMaps;
import dev.lumenmc.maps.core.HourlyQuota;
import dev.lumenmc.maps.core.Limits;
import dev.lumenmc.maps.core.Result;
import dev.lumenmc.maps.core.UploadSession;
import dev.lumenmc.maps.net.Answer;
import dev.lumenmc.maps.net.Cost;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the server does with the three requests. Time and tick are passed in so the rules can be tested without waiting.
 * Everything runs on the server thread. Any protocol violation drops the player's upload (and says so); it never throws.
 */
public final class Uploads {
    private static final class Active {
        final UploadSession session;
        long tick = -1;
        int chunksThisTick;

        Active(UploadSession session) {
            this.session = session;
        }
    }

    private static final Map<UUID, Active> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> LAST_BEGIN = new HashMap<>();
    static final HourlyQuota QUOTA = new HourlyQuota();

    private Uploads() {}

    private static String lang(ServerPlayer p) {
        return p.clientInformation().language();
    }

    /** Answers the player: chat text in their language, plus the packet the client screen waits for. */
    private static Result refuse(ServerPlayer p, Result r, Object... args) {
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(Lang.tr(lang(p), r.langKey(), args)));
        // the screen shows how many are needed; for NO_ITEMS the first argument is the total cost
        send(p, r, r == Result.NO_ITEMS ? Limits.noItemsArg(Config.INSTANCE, (int) args[0]) : 0);
        return r;
    }

    private static void send(ServerPlayer p, Result r, int arg) {
        if (ServerPlayNetworking.canSend(p, Answer.TYPE)) ServerPlayNetworking.send(p, new Answer(r, arg));
    }

    public static boolean canUse(ServerPlayer p, Config cfg) {
        return Perms.has(p, cfg.permission, cfg.permissionOpLevel);
    }

    public static boolean isFree(ServerPlayer p, Config cfg) {
        return cfg.isFree() || Perms.has(p, cfg.freePermission, cfg.freeOpLevel);
    }

    /** What the screen announces before creating: nothing for free players, else the configured price per map. */
    public static Cost cost(ServerPlayer p, Config cfg) {
        return isFree(p, cfg) ? new Cost(0, "") : new Cost(cfg.costPerMap, cfg.costItem.trim());
    }

    /** Dry run of the rules that need no data: enabled, permission, size, quota, rate, cost. */
    public static Result checkBegin(ServerPlayer p, int w, int h, long nowMs) {
        Config cfg = Config.INSTANCE;
        Result grid = Limits.checkGrid(cfg, w, h);
        if (grid != Result.OK) return grid;
        if (!canUse(p, cfg)) return Result.NO_PERMISSION;
        Long last = LAST_BEGIN.get(p.getUUID());
        if (last != null && nowMs - last < Limits.MIN_BEGIN_INTERVAL_MS && nowMs >= last) return Result.TOO_FAST;
        if (QUOTA.remaining(p.getUUID(), cfg.maxMapsPerPlayerPerHour, nowMs) < w * h) return Result.QUOTA;
        if (!isFree(p, cfg)) {
            try {
                Item item = Delivery.costItem(cfg);
                if (Delivery.count(p, item) < Limits.totalCost(cfg, w * h)) return Result.NO_ITEMS;
            } catch (IllegalStateException e) {
                return Result.NO_ITEMS;
            }
        }
        return Result.OK;
    }

    public static Result begin(ServerPlayer p, int w, int h, long nowMs) {
        ACTIVE.remove(p.getUUID());
        Config cfg = Config.INSTANCE;
        Result r = checkBegin(p, w, h, nowMs);
        if (r == Result.TOO_FAST) return refuse(p, r);
        LAST_BEGIN.put(p.getUUID(), nowMs);
        if (r != Result.OK) {
            return switch (r) {
                case TOO_MANY -> refuse(p, r, cfg.maxMapsPerImage);
                case QUOTA -> refuse(p, r, cfg.maxMapsPerPlayerPerHour, Math.max(1, QUOTA.msUntilFree(p.getUUID(), nowMs) / 60_000));
                case NO_ITEMS -> refuse(p, r, Limits.totalCost(cfg, w * h), cfg.costItem);
                default -> refuse(p, r);
            };
        }
        ACTIVE.put(p.getUUID(), new Active(new UploadSession(w, h, nowMs)));
        send(p, Result.READY, 0);
        return Result.READY;
    }

    /** @return OK when stored; anything else means the upload was dropped */
    public static Result chunk(ServerPlayer p, int index, byte[] data, long tick, long nowMs) {
        Active a = ACTIVE.get(p.getUUID());
        if (a == null) return Result.NO_UPLOAD; // late chunks after a refusal are ignored quietly
        if (a.tick != tick) {
            a.tick = tick;
            a.chunksThisTick = 0;
        }
        if (++a.chunksThisTick > Limits.MAX_CHUNKS_PER_TICK) {
            ACTIVE.remove(p.getUUID());
            return refuse(p, Result.TOO_FAST);
        }
        Result r = a.session.accept(index, data, nowMs);
        if (r != Result.OK) {
            ACTIVE.remove(p.getUUID());
            return refuse(p, Result.INVALID);
        }
        return Result.OK;
    }

    public static Result commit(ServerPlayer p, long nowMs) {
        Active a = ACTIVE.remove(p.getUUID());
        if (a == null) return refuse(p, Result.NO_UPLOAD);
        UploadSession s = a.session;
        Config cfg = Config.INSTANCE;
        // a dead player's inventory is already gone: maps handed over now would vanish with the old body
        if (!p.isAlive()) {
            send(p, Result.NO_UPLOAD, 0); // the screen is waiting for an answer: without one it would wait for ever
            return Result.NO_UPLOAD;
        }
        if (!s.isComplete()) return refuse(p, Result.INVALID);
        // everything may have changed while the chunks travelled: check it all again
        int w = s.gridW, h = s.gridH;
        Result grid = Limits.checkGrid(cfg, w, h);
        if (grid != Result.OK) return refuse(p, grid, cfg.maxMapsPerImage);
        if (!canUse(p, cfg)) return refuse(p, Result.NO_PERMISSION);
        int count = w * h;
        if (QUOTA.remaining(p.getUUID(), cfg.maxMapsPerPlayerPerHour, nowMs) < count) {
            return refuse(p, Result.QUOTA, cfg.maxMapsPerPlayerPerHour, Math.max(1, QUOTA.msUntilFree(p.getUUID(), nowMs) / 60_000));
        }
        int cost = 0;
        Item item = null;
        if (!isFree(p, cfg)) {
            try {
                item = Delivery.costItem(cfg);
            } catch (IllegalStateException e) {
                LumenMaps.LOGGER.error("Config costItem is not an item: {}", cfg.costItem);
                return refuse(p, Result.NO_ITEMS, Limits.totalCost(cfg, count), cfg.costItem);
            }
            cost = Limits.totalCost(cfg, count);
            if (Delivery.count(p, item) < cost) return refuse(p, Result.NO_ITEMS, cost, cfg.costItem);
        }
        List<ItemStack> stacks = Delivery.createMaps(p, s.maps(), w, h);
        if (item != null && cost > 0) Delivery.take(p, item, cost);
        QUOTA.record(p.getUUID(), count, nowMs);
        Delivery.give(p, stacks);
        p.sendSystemMessage(net.minecraft.network.chat.Component.literal(Lang.tr(lang(p), "lumenmaps.done", count, w, h)));
        send(p, Result.OK, count);
        return Result.OK;
    }

    public static void cancel(ServerPlayer p) {
        ACTIVE.remove(p.getUUID());
    }

    public static boolean hasUpload(ServerPlayer p) {
        return ACTIVE.containsKey(p.getUUID());
    }

    public static void forget(UUID who) {
        ACTIVE.remove(who);
        LAST_BEGIN.remove(who);
    }

    /** Drops uploads that went quiet. Called every second or so. */
    public static void expire(net.minecraft.server.MinecraftServer server, long nowMs) {
        long timeout = Config.INSTANCE.uploadTimeoutSeconds * 1000L;
        for (Iterator<Map.Entry<UUID, Active>> it = ACTIVE.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (!e.getValue().session.expired(nowMs, timeout)) continue;
            it.remove();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) refuse(p, Result.TIMEOUT);
        }
    }
}
