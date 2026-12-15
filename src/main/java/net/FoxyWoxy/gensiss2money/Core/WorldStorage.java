package net.FoxyWoxy.gensiss2money.Core;

import net.FoxyWoxy.gensiss2money.Feature.Market.OrderBook;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.Leaderboard;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Where the leaderboard and the order book are saved.
 *  storage_in_world=true  (default): <world>/genesiss2money/leaderboard.json and orders.json, so every world has its own
 *                                    data and a world backup restores it together with the players' inventories.
 *  storage_in_world=false           : the old shared files in the config folder.
 * Both are loaded when a world starts and dropped when it stops (a singleplayer session can open several worlds).
 * Changing storage_in_world needs a restart.
 */
public final class WorldStorage {
    private WorldStorage() {}

    private static Path worldDir; // null while no world is running

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            worldDir = server.getWorldPath(LevelResource.ROOT).resolve("genesiss2money");
            Leaderboard.load();
            OrderBook.load();
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            Leaderboard.unload();
            OrderBook.unload();
            worldDir = null;
        });
    }

    public static boolean inWorld() { return MoneyConfig.storageInWorld; }

    /** The file the leaderboard is saved to right now, or null if no world is running. */
    public static Path leaderboardFile() {
        return inWorld() ? (worldDir == null ? null : worldDir.resolve("leaderboard.json")) : legacyLeaderboard();
    }

    public static Path ordersFile() {
        return inWorld() ? (worldDir == null ? null : worldDir.resolve("orders.json")) : legacyOrders();
    }

    /** The old config-folder files (what older versions wrote). */
    public static Path legacyLeaderboard() {
        return FabricLoader.getInstance().getConfigDir().resolve("genesiss2_leaderboard.json");
    }

    public static Path legacyOrders() {
        return FabricLoader.getInstance().getConfigDir().resolve("genesiss2_bazaar.json");
    }

    /** Writes through a temp file so a crash mid-write can't leave a half-written file. Does nothing if file is null. */
    public static void write(Path file, String json) {
        if (file == null) return;
        try {
            if (file.getParent() != null) Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, json);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /** Renames a migrated legacy file to <name>.migrated so it can never be imported twice. */
    public static void retire(Path legacy) throws IOException {
        Files.move(legacy, legacy.resolveSibling(legacy.getFileName() + ".migrated"), StandardCopyOption.REPLACE_EXISTING);
    }
}