package net.FoxyWoxy.gensiss2money.Core;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

/**
 * On/off switches for every feature, plus per-player blocks. Saved in config/genesiss2_toggles.properties.
 * Changed in game with /genesis debug money toggle | block | unblock.
 */
public final class DebugToggles {
    private DebugToggles() {}

    public enum Feature {
        SHOP(true, "/shop menu"),
        ORDERS(true, "creating new buy/sell orders"),
        CLAIMS(true, "claiming and cancelling orders"),
        SELL(true, "selling to the void"),
        BUY(true, "buying from the void"),
        WALLET(true, "wallet menu"),
        ATM(true, "ATM menu"),
        DAILY(true, "daily reward and its menu"),
        DAILY_POPUP(true, "daily menu opening on join"),
        ADVANCEMENT_REWARDS(true, "money for advancements"),
        ADVANCEMENT_MENU(true, "advancement menu"),
        LEADERBOARD(true, "leaderboard menu"),
        MOB_DROPS(true, "money from mobs"),
        CRAFTING(true, "wallet and ATM recipes (needs /reload)"),
        ORDER_EXPIRY(true, "automatic order expiry"),
        SOUNDS(true, "money and menu sounds"),
        OPS_BYPASS(false, "ops ignore disabled features and blocks"),
        LOG_MONEY(false, "print money changes to the server log");

        public final boolean byDefault;
        public final String about;

        Feature(boolean byDefault, String about) {
            this.byDefault = byDefault;
            this.about = about;
        }

        public String id() {
            return name().toLowerCase();
        }

        /** Everything except the two debug flags. */
        public boolean isGameFeature() {
            return this != OPS_BYPASS && this != LOG_MONEY;
        }
    }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_toggles.properties");
    private static final EnumSet<Feature> on = EnumSet.noneOf(Feature.class);
    private static final Map<UUID, EnumSet<Feature>> blocked = new HashMap<>();

    public static void load() {
        on.clear();
        blocked.clear();
        Properties props = new Properties();
        try {
            if (Files.exists(FILE)) {
                try (var in = Files.newInputStream(FILE)) { props.load(in); }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        for (Feature f : Feature.values()) {
            if (Boolean.parseBoolean(props.getProperty(f.id(), String.valueOf(f.byDefault)))) on.add(f);
        }
        for (String key : props.stringPropertyNames()) {
            if (!key.startsWith("blocked.")) continue;
            try {
                EnumSet<Feature> set = EnumSet.noneOf(Feature.class);
                for (String s : props.getProperty(key).split(",")) {
                    if (!s.isBlank()) set.add(Feature.valueOf(s.trim().toUpperCase()));
                }
                blocked.put(UUID.fromString(key.substring("blocked.".length())), set);
            } catch (IllegalArgumentException e) {
                e.printStackTrace();
            }
        }
    }

    private static void save() {
        Properties props = new Properties();
        for (Feature f : Feature.values()) props.setProperty(f.id(), String.valueOf(on.contains(f)));
        blocked.forEach((uuid, set) -> props.setProperty("blocked." + uuid,
                String.join(",", set.stream().map(Feature::id).toList())));
        try (var out = Files.newOutputStream(FILE)) {
            props.store(out, "GenesisS2 Money feature switches");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static boolean isOn(Feature f) {
        return on.contains(f);
    }

    public static void set(Feature f, boolean value) {
        if (value) on.add(f);
        else on.remove(f);
        save();
    }

    public static void reset() {
        on.clear();
        for (Feature f : Feature.values()) if (f.byDefault) on.add(f);
        blocked.clear();
        save();
    }

    public static void block(UUID player, Feature f) {
        blocked.computeIfAbsent(player, k -> EnumSet.noneOf(Feature.class)).add(f);
        save();
    }

    public static void unblock(UUID player, Feature f) {
        EnumSet<Feature> set = blocked.get(player);
        if (set == null) return;
        set.remove(f);
        if (set.isEmpty()) blocked.remove(player);
        save();
    }

    public static Map<UUID, EnumSet<Feature>> blocks() {
        return blocked;
    }

    /** Can this player use the feature right now? */
    public static boolean allowed(ServerPlayer p, Feature f) {
        if (on.contains(Feature.OPS_BYPASS)
                && Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(p.createCommandSourceStack())) {
            return true;
        }
        EnumSet<Feature> set = blocked.get(p.getUUID());
        return on.contains(f) && (set == null || !set.contains(f));
    }

    public static String disabledText(Feature f) {
        return "Disabled right now: " + f.about + ".";
    }

    /** Like allowed(), but tells the player why not. */
    public static boolean check(ServerPlayer p, Feature f) {
        if (allowed(p, f)) return true;
        p.displayClientMessage(Component.literal(disabledText(f)).withStyle(ChatFormatting.RED), false);
        return false;
    }
}