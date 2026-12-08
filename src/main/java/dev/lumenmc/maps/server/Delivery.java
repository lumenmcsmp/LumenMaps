package dev.lumenmc.maps.server;

import dev.lumenmc.maps.Config;
import dev.lumenmc.maps.Lang;
import dev.lumenmc.maps.core.Tiler;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** The parts that touch the game: charging the cost and building the filled maps. */
public final class Delivery {
    private Delivery() {}

    /** The configured cost item, or null when it is free; throws when the id does not exist (config typo). */
    public static Item costItem(Config cfg) {
        if (cfg.isFree()) return null;
        Identifier id = Identifier.tryParse(cfg.costItem);
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalStateException("unknown costItem " + cfg.costItem);
        return BuiltInRegistries.ITEM.getValue(id);
    }

    private static List<Integer> slots(Inventory inv) {
        List<Integer> s = new ArrayList<>();
        for (int i = 0; i < 36; i++) s.add(i);
        s.add(Inventory.SLOT_OFFHAND);
        return s;
    }

    public static int count(ServerPlayer p, Item item) {
        int n = 0;
        for (int i : slots(p.getInventory())) {
            ItemStack st = p.getInventory().getItem(i);
            if (st.is(item)) n += st.getCount();
        }
        return n;
    }

    /** Removes {@code amount} of the item; the caller already checked {@link #count}. */
    public static void take(ServerPlayer p, Item item, int amount) {
        Predicate<ItemStack> match = st -> st.is(item);
        int left = amount;
        for (int i : slots(p.getInventory())) {
            ItemStack st = p.getInventory().getItem(i);
            if (left <= 0) break;
            if (!match.test(st)) continue;
            int t = Math.min(left, st.getCount());
            st.shrink(t);
            left -= t;
        }
        p.getInventory().setChanged();
    }

    /** One locked, position-less filled map per tile, named "Image column,row" and handed over in order. */
    public static List<ItemStack> createMaps(ServerPlayer p, byte[][] maps, int gridW, int gridH) {
        ServerLevel level = p.level();
        String lang = p.clientInformation().language();
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < maps.length; i++) {
            ItemStack stack = MapItem.create(level, 0, 0, (byte) 0, false, false);
            MapId id = stack.get(DataComponents.MAP_ID);
            MapItemSavedData fresh = level.getMapData(id);
            MapItemSavedData locked = fresh.locked(); // locked maps never repaint themselves from the world
            System.arraycopy(maps[i], 0, locked.colors, 0, Tiler.MAP_BYTES);
            level.setMapData(id, locked);
            locked.setDirty();
            int col = i % gridW + 1, row = i / gridW + 1;
            stack.set(DataComponents.CUSTOM_NAME,
                    Component.literal(Lang.tr(lang, "lumenmaps.item.name", col, row)).withStyle(s -> s.withItalic(false)));
            out.add(stack);
        }
        return out;
    }

    public static void give(ServerPlayer p, List<ItemStack> stacks) {
        for (ItemStack st : stacks) {
            if (!p.getInventory().add(st)) p.spawnAtLocation(p.level(), st);
        }
    }
}
