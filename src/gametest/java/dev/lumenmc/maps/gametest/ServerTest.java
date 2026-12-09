package dev.lumenmc.maps.gametest;

import dev.lumenmc.maps.Config;
import dev.lumenmc.maps.core.Limits;
import dev.lumenmc.maps.core.Result;
import dev.lumenmc.maps.server.Uploads;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Headless server test (./gradlew runServerTest). Drives the same methods the packet receivers call with synthetic picture data:
 * valid uploads must turn into locked filled maps, invalid or abusive ones must be refused.
 */
public class ServerTest implements ModInitializer {
    private int ticks;
    private boolean failed;
    private MinecraftServer server;
    private long now = 1_000_000;
    private long tick = 1000;

    @Override
    public void onInitialize() {
        if (!Boolean.getBoolean("lumenmaps.servertest")) return;
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
    }

    private void check(boolean ok, String what) {
        System.out.println("[ServerTest] " + (ok ? "PASS " : "FAIL ") + what);
        if (!ok) failed = true;
    }

    private void tick(MinecraftServer server) {
        if (++ticks < 40) return;
        this.server = server;
        try {
            run();
        } catch (Throwable t) {
            t.printStackTrace();
            failed = true;
        }
        System.out.println("[ServerTest] " + (failed ? "FAILED" : "ALL OK"));
        server.halt(false);
        Runtime.getRuntime().halt(failed ? 1 : 0);
    }

    private ServerPlayer player(String name) {
        // Fabric's FakePlayer has no client information; a real ServerPlayer with a detached connection (packets just queue up) does
        ServerPlayer p = new ServerPlayer(server, server.overworld(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), name),
                net.minecraft.server.level.ClientInformation.createDefault());
        new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(), false));
        return p;
    }

    /** Synthetic picture: map m has color byte (4 + m*8 + i/4096 ...) so every chunk differs. */
    private byte[][] picture(int n) {
        byte[][] maps = new byte[n][16384];
        for (int m = 0; m < n; m++) for (int i = 0; i < 16384; i++) maps[m][i] = (byte) (4 + ((i / 7 + m * 13) % 240));
        return maps;
    }

    /** Sends all chunks, two per tick like the real client. */
    private Result upload(ServerPlayer p, byte[][] maps, int w, int h) {
        int total = Limits.totalChunks(w, h);
        for (int i = 0; i < total; i++) {
            if (i % 2 == 0) tick++;
            Result r = Uploads.chunk(p, i, Limits.chunkOf(maps[i / 4], i % 4), tick, now);
            if (r != Result.OK) return r;
        }
        return Result.OK;
    }

    private int count(ServerPlayer p, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(item)) n += p.getInventory().getItem(i).getCount();
        return n;
    }

    private void run() {
        Config cfg = Config.INSTANCE;
        cfg.maxMapsPerImage = 25;
        cfg.maxMapsPerPlayerPerHour = 50;
        cfg.costItem = "minecraft:map";
        cfg.costPerMap = 1;
        cfg.permissionOpLevel = 0;

        // 1. cost: no empty maps -> refused before anything is uploaded
        ServerPlayer a = player("Alice");
        now += 5000;
        check(Uploads.begin(a, 2, 1, now) == Result.NO_ITEMS, "begin refused without the cost item");
        check(!Uploads.hasUpload(a), "no upload session after a refusal");

        // 2. happy path 2x1 with two empty maps
        a.getInventory().add(new ItemStack(Items.MAP, 3));
        now += 5000;
        check(Uploads.begin(a, 2, 1, now) == Result.READY, "begin accepted with the cost item");
        byte[][] pic = picture(2);
        check(upload(a, pic, 2, 1) == Result.OK, "8 chunks accepted over several ticks");
        check(Uploads.commit(a, now) == Result.OK, "commit creates the maps");
        check(count(a, Items.MAP) == 1, "two empty maps were charged (3 -> 1)");
        List<ItemStack> filled = new ArrayList<>();
        for (int i = 0; i < a.getInventory().getContainerSize(); i++) if (a.getInventory().getItem(i).is(Items.FILLED_MAP)) filled.add(a.getInventory().getItem(i));
        check(filled.size() == 2, "two filled maps delivered");
        java.util.Set<Integer> ids = new java.util.HashSet<>();
        for (ItemStack st : filled) ids.add(st.get(DataComponents.MAP_ID).id());
        check(ids.size() == 2, "each map has its own id");
        boolean dataOk = true, locked = true;
        java.util.Set<String> names = new java.util.HashSet<>();
        for (ItemStack st : filled) {
            MapItemSavedData d = MapItem.getSavedData(st, server.overworld());
            names.add(st.get(DataComponents.CUSTOM_NAME).getString());
            if (d == null) {
                dataOk = false;
                continue;
            }
            locked &= d.locked;
            boolean match = false;
            for (byte[] m : pic) match |= java.util.Arrays.equals(m, d.colors);
            dataOk &= match;
        }
        check(dataOk, "map data equals the uploaded colors");
        check(locked, "maps are locked (never repaint from the world)");
        check(names.equals(java.util.Set.of("Image 1,1", "Image 2,1")), "maps are named Image column,row: " + names);

        // 3. invalid color byte drops the upload
        ServerPlayer b = player("Bob");
        b.getInventory().add(new ItemStack(Items.MAP, 5));
        now += 5000;
        check(Uploads.begin(b, 1, 1, now) == Result.READY, "begin ok (invalid color case)");
        byte[] bad = new byte[Limits.CHUNK_SIZE];
        bad[3] = (byte) 255;
        tick++;
        check(Uploads.chunk(b, 0, bad, tick, now) == Result.INVALID, "chunk with a nonexistent color is refused");
        check(!Uploads.hasUpload(b), "upload dropped after invalid chunk");
        check(Uploads.commit(b, now) == Result.NO_UPLOAD, "commit without upload refused");
        check(count(b, Items.MAP) == 5, "nothing charged after the refusal");

        // 4. wrong chunk size / index
        now += 5000;
        Uploads.begin(b, 1, 1, now);
        tick++;
        check(Uploads.chunk(b, 0, new byte[100], tick, now) == Result.INVALID, "short chunk refused");
        now += 5000;
        Uploads.begin(b, 1, 1, now);
        tick++;
        check(Uploads.chunk(b, 99, new byte[Limits.CHUNK_SIZE], tick, now) == Result.INVALID, "chunk index out of range refused");

        // 5. too many chunks in one tick
        now += 5000;
        Uploads.begin(b, 3, 1, now);
        tick++;
        Result last = Result.OK;
        for (int i = 0; i < Limits.MAX_CHUNKS_PER_TICK + 1 && last == Result.OK; i++) last = Uploads.chunk(b, i, new byte[Limits.CHUNK_SIZE], tick, now);
        check(last == Result.TOO_FAST && !Uploads.hasUpload(b), "more than " + Limits.MAX_CHUNKS_PER_TICK + " chunks in a tick drops the upload");

        // 6. incomplete commit
        now += 5000;
        Uploads.begin(b, 1, 1, now);
        tick++;
        Uploads.chunk(b, 0, new byte[Limits.CHUNK_SIZE], tick, now);
        check(Uploads.commit(b, now) == Result.INVALID, "commit with missing chunks refused");
        check(count(b, Items.FILLED_MAP) == 0 && count(b, Items.MAP) == 5, "no maps and no charge for an incomplete upload");

        // 7. size limits
        now += 5000;
        check(Uploads.begin(b, 9, 1, now) == Result.BAD_SIZE, "side 9 refused");
        now += 5000;
        check(Uploads.begin(b, 0, 2, now) == Result.BAD_SIZE, "side 0 refused");
        cfg.maxMapsPerImage = 4;
        now += 5000;
        check(Uploads.begin(b, 3, 2, now) == Result.TOO_MANY, "6 maps refused when the limit is 4");
        cfg.maxMapsPerImage = 25;

        // 8. begin rate limit
        now += 5000;
        check(Uploads.begin(b, 1, 1, now) == Result.READY, "begin ok before the rate test");
        check(Uploads.begin(b, 1, 1, now + 100) == Result.TOO_FAST, "second begin within a second refused");
        Uploads.cancel(b);

        // 9. hourly quota (Alice already made 2)
        cfg.maxMapsPerPlayerPerHour = 3;
        a.getInventory().add(new ItemStack(Items.MAP, 5));
        now += 5000;
        check(Uploads.begin(a, 2, 1, now) == Result.QUOTA, "2 more maps exceed the hourly limit of 3");
        check(Uploads.begin(a, 1, 1, now + 5000) == Result.READY, "1 more map still fits");
        Uploads.cancel(a);
        now += Limits.HOUR_MS + 10_000;
        check(Uploads.begin(a, 2, 1, now) == Result.READY, "quota frees up after an hour");
        Uploads.cancel(a);
        cfg.maxMapsPerPlayerPerHour = 50;

        // 10. permission
        cfg.permissionOpLevel = 1;
        ServerPlayer c = player("Carol");
        now += 5000;
        check(Uploads.begin(c, 1, 1, now) == Result.NO_PERMISSION, "non-op refused when an op level is required");
        cfg.permissionOpLevel = 0;

        // 11. disabled
        cfg.enabled = false;
        now += 5000;
        check(Uploads.begin(c, 1, 1, now) == Result.DISABLED, "enabled=false refuses");
        cfg.enabled = true;

        // 12. free mode
        cfg.costPerMap = 0;
        ServerPlayer d = player("Dave");
        now += 5000;
        check(Uploads.begin(d, 1, 1, now) == Result.READY, "free: begin ok with an empty inventory");
        check(upload(d, picture(1), 1, 1) == Result.OK && Uploads.commit(d, now) == Result.OK && count(d, Items.FILLED_MAP) == 1, "free: map delivered");
        cfg.costPerMap = 1;

        // 13. ops create for free; everybody else pays one empty map each, and a short inventory creates and consumes nothing
        ServerPlayer op = player("Olga");
        var opId = new net.minecraft.server.players.NameAndId(op.getGameProfile());
        server.getPlayerList().op(opId, java.util.Optional.of(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER), java.util.Optional.empty());
        check(dev.lumenmc.maps.server.Perms.opLevelOf(op) == 2, "test player really is a level 2 op");
        check(Uploads.cost(op, cfg).perMap() == 0, "the screen is told it is free for an op");
        now += 5000;
        check(Uploads.begin(op, 2, 2, now) == Result.READY && upload(op, picture(4), 2, 2) == Result.OK && Uploads.commit(op, now) == Result.OK,
                "op without empty maps makes 4");
        op.getInventory().add(new ItemStack(Items.MAP, 3));
        now += 5000;
        check(Uploads.begin(op, 1, 1, now) == Result.READY && upload(op, picture(1), 1, 1) == Result.OK && Uploads.commit(op, now) == Result.OK,
                "op with empty maps makes one more");
        check(count(op, Items.MAP) == 3 && count(op, Items.FILLED_MAP) == 5, "op keeps their empty maps");
        cfg.freeOpLevel = 3;
        check(Uploads.cost(op, cfg).perMap() == 1, "freeOpLevel above the op's level makes them pay");
        cfg.freeOpLevel = 2;
        server.getPlayerList().deop(opId);

        ServerPlayer e = player("Erin");
        check(Uploads.cost(e, cfg).perMap() == 1 && Uploads.cost(e, cfg).inEmptyMaps(), "the screen is told the price in empty maps");
        now += 5000;
        check(Uploads.begin(e, 1, 1, now) == Result.NO_ITEMS && !Uploads.hasUpload(e), "player without empty maps is refused");
        e.getInventory().add(new ItemStack(Items.MAP, 3));
        now += 5000;
        check(Uploads.begin(e, 2, 2, now) == Result.NO_ITEMS, "player with 3 empty maps cannot make 4");
        check(count(e, Items.MAP) == 3 && count(e, Items.FILLED_MAP) == 0, "nothing consumed or created");
        // enough at begin, gone before commit
        e.getInventory().add(new ItemStack(Items.MAP, 1));
        now += 5000;
        check(Uploads.begin(e, 2, 2, now) == Result.READY && upload(e, picture(4), 2, 2) == Result.OK, "4 maps: upload accepted");
        e.getInventory().removeItem(0, 1);
        check(Uploads.commit(e, now) == Result.NO_ITEMS, "commit refused when one empty map is gone");
        check(count(e, Items.MAP) == 3 && count(e, Items.FILLED_MAP) == 0, "still nothing consumed or created");
        e.getInventory().add(new ItemStack(Items.MAP, 2));
        now += 5000;
        check(Uploads.begin(e, 2, 2, now) == Result.READY && upload(e, picture(4), 2, 2) == Result.OK && Uploads.commit(e, now) == Result.OK,
                "player with 5 empty maps makes 4");
        check(count(e, Items.MAP) == 1 && count(e, Items.FILLED_MAP) == 4, "player paid exactly one empty map per map");

        // 14. timeout
        ServerPlayer f = player("Fay");
        f.getInventory().add(new ItemStack(Items.MAP, 5));
        now += 5000;
        Uploads.begin(f, 1, 1, now);
        Uploads.expire(server, now + 10_000);
        check(Uploads.hasUpload(f), "upload survives a short pause");
        Uploads.expire(server, now + 120_000);
        check(!Uploads.hasUpload(f), "upload dropped after the timeout");

        // 15. dead players get no maps and pay nothing
        ServerPlayer g = player("Gus");
        g.getInventory().add(new ItemStack(Items.MAP, 5));
        now += 5000;
        check(Uploads.begin(g, 1, 1, now) == Result.READY, "begin ok (dead player case)");
        check(upload(g, picture(1), 1, 1) == Result.OK, "chunks ok (dead player case)");
        g.setHealth(0f);
        check(Uploads.commit(g, now) == Result.NO_UPLOAD, "commit from a dead player is dropped");
        check(count(g, Items.FILLED_MAP) == 0 && count(g, Items.MAP) == 5 && !Uploads.hasUpload(g), "dead player: no maps, no charge, no session");
    }
}
