package dev.lumenmc.maps.server;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.Permissions;

import java.lang.reflect.Method;

/**
 * Permission check: asks fabric-permissions-api (LuckPerms and friends) when one is installed, and otherwise falls back to op levels.
 * Looked up by reflection so the mod has no dependency on it.
 */
public final class Perms {
    private static Method lucko;
    private static Method luckoExplicit;
    private static boolean looked;

    private Perms() {}

    /** @param node permission node; blank = skip the lookup. @param opLevel level used when no permission mod answers (0 = everybody, 5 = nobody) */
    public static boolean has(ServerPlayer p, String node, int opLevel) {
        Method m = luckoMethod();
        if (m != null && node != null && !node.isBlank()) {
            try {
                return (boolean) m.invoke(null, p, node, opLevel);
            } catch (Throwable t) {
                // fall through to the vanilla check
            }
        }
        return opLevelOf(p) >= opLevel;
    }

    /** True only when a permission mod grants the node. There is no op fallback: without such a mod nobody has it. */
    public static boolean granted(ServerPlayer p, String node) {
        luckoMethod();
        if (luckoExplicit == null || node == null || node.isBlank()) return false;
        try {
            return (boolean) luckoExplicit.invoke(null, p, node, false);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 0 (nothing) to 4 (owner), from vanilla permissions. */
    public static int opLevelOf(ServerPlayer p) {
        Permission[] levels = {Permissions.COMMANDS_MODERATOR, Permissions.COMMANDS_GAMEMASTER, Permissions.COMMANDS_ADMIN, Permissions.COMMANDS_OWNER};
        int level = 0;
        for (int i = 0; i < levels.length; i++) if (p.permissions().hasPermission(levels[i])) level = i + 1;
        return level;
    }

    private static synchronized Method luckoMethod() {
        if (looked) return lucko;
        looked = true;
        if (!FabricLoader.getInstance().isModLoaded("fabric-permissions-api-v0")) return null;
        try {
            Class<?> c = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
            lucko = c.getMethod("check", net.minecraft.world.entity.Entity.class, String.class, int.class);
            luckoExplicit = c.getMethod("check", net.minecraft.world.entity.Entity.class, String.class, boolean.class);
        } catch (Throwable t) {
            // whichever was found stays usable
        }
        return lucko;
    }
}
