package dev.lumenmc.maps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

/** config/lumenmaps.json. Read when the server starts. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static Config INSTANCE = new Config();

    /** Master switch. */
    public boolean enabled = true;
    /** Most maps one picture may use (width x height of the grid). Hard limit 64. */
    public int maxMapsPerImage = 25;
    /** Most maps one player may create per rolling hour. 0 = no limit. */
    public int maxMapsPerPlayerPerHour = 50;
    /** Item charged for every map created. Empty or costPerMap 0 = free. Default: an empty map ("minecraft:map"). */
    public String costItem = "minecraft:map";
    /** How many of {@link #costItem} one created map costs. */
    public int costPerMap = 1;
    /** Permission node (LuckPerms and other Fabric permission mods, when installed) needed to create maps. */
    public String permission = "lumenmaps.use";
    /** Without a permission mod: minimum op level (0 = everybody, 1-4 = ops only). */
    public int permissionOpLevel = 0;
    /** Players with this node skip the cost. */
    public String freePermission = "lumenmaps.free";
    /** Without a permission mod: op level that creates maps for free (2 = gamemasters; 5 = nobody). */
    public int freeOpLevel = 2;
    /** An upload that goes quiet for this many seconds is dropped. */
    public int uploadTimeoutSeconds = 60;

    /** Hard ceilings no config can raise: protect the server from a typo. */
    public static final int HARD_MAX_MAPS = 64;
    public static final int HARD_MAX_SIDE = 8;

    /** Loads (and rewrites, so new options show up) the config file; falls back to defaults when it is unreadable. */
    public static void load() {
        Path path = FabricLoader.getInstance().getConfigDir().resolve("lumenmaps.json");
        Config c = null;
        try {
            if (Files.exists(path)) c = GSON.fromJson(Files.readString(path), Config.class);
        } catch (Exception e) {
            LumenMaps.LOGGER.error("Bad config {}, using defaults", path, e);
        }
        if (c == null) c = new Config();
        c.fix();
        INSTANCE = c;
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(c));
        } catch (Exception e) {
            LumenMaps.LOGGER.error("Could not save {}", path, e);
        }
    }

    /** Repairs values a hand edit can break. */
    public void fix() {
        maxMapsPerImage = Math.max(1, Math.min(HARD_MAX_MAPS, maxMapsPerImage));
        if (maxMapsPerPlayerPerHour < 0) maxMapsPerPlayerPerHour = 0;
        if (costItem == null) costItem = "";
        if (costPerMap < 0) costPerMap = 0;
        if (permission == null) permission = "";
        if (freePermission == null) freePermission = "";
        permissionOpLevel = Math.max(0, Math.min(5, permissionOpLevel));
        freeOpLevel = Math.max(0, Math.min(5, freeOpLevel));
        uploadTimeoutSeconds = Math.max(5, uploadTimeoutSeconds);
    }

    /** True when creating maps costs nothing for everybody. */
    public boolean isFree() {
        return costItem.isBlank() || costPerMap <= 0;
    }
}
