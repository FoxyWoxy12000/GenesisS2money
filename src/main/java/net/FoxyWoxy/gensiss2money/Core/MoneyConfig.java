package net.FoxyWoxy.gensiss2money.Core;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;

public final class MoneyConfig {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_money.properties");

    // false = closing the menu pays your balance out as items (conversion only)
    // true  = balance stays saved on the player
    public static boolean keepBalanceWallet = true;
    public static boolean keepBalanceAtm = true;

    // money that doesn't fit in the inventory:
    //   "balance" = goes to your wallet/ATM balance
    //   "cursor"  = goes on the mouse cursor (whatever still doesn't fit goes to the balance)
    //   "drop"    = dropped on the ground
    public static String fullInventoryMode = "balance";

    // daily login: reward(day) = base + growth * ln(day)
    public static int dailyBaseCents = 500;
    public static int dailyGrowthCents = 350;
    public static boolean dailyWeekBonuses = true; // master switch for the two options below
    public static double dailyWeekScale = 1.2;     // whole reward x1.2 for every finished week
    public static double dailyWeekBonus = 1.75;    // extra multiplier on day 7 of each week
    public static int dailyMaxCents = 0;           // cap per day, 0 = no cap

    // market (/sell, /buy, /shop)
    public static int marketOrderExpiryHours = 168; // unfilled orders are cancelled after this long (refund waits to be claimed), 0 = never
    public static boolean marketPayToBalance = true; // with keep_balance on, market payouts go to the balance instead of bills
    // where order + leaderboard data live: true = <world>/genesiss2money/ (per world), false = the config folder (shared by every world)
    public static boolean storageInWorld = true;
    public static double marketTaxPercent = 0;  // cut taken from player-to-player sales (sell offers), 0 = off
    public static int marketMaxOrders = 14;        // open orders per player (1-36, the order screen has 36 slots)
    public static int marketMaxAmount = 71680;     // most items in one order

    // money from killing monsters
    public static double mobDropChance = 5.0; // percent
    public static int mobDropMaxCents = 5;    // drops 1 to this many cents

    /** Debug: changes one option in the file and reloads. Returns an error message, or null if it worked. */
    public static String set(String key, String value) {
        if (key.equals("storage_in_world")) return "storage_in_world can only be changed in the file, with a restart";
        Properties props = new Properties();
        try {
            try (var in = Files.newInputStream(FILE)) { props.load(in); }
            String old = props.getProperty(key);
            if (old == null) return "Unknown option: " + key;
            if (old.equals("true") || old.equals("false")) {
                if (!value.equals("true") && !value.equals("false")) return key + " must be true or false";
            } else if (key.equals("full_inventory_mode")) {
                if (!Set.of("balance", "cursor", "drop").contains(value)) return "Use balance, cursor or drop";
            } else {
                try {
                    if (old.contains(".")) {
                        double d = Double.parseDouble(value);
                        if (!Double.isFinite(d) || d < 0) return key + " must be 0 or more";
                    } else if (Integer.parseInt(value) < 0) {
                        return key + " must be 0 or more";
                    }
                } catch (NumberFormatException e) {
                    return "Not a valid number for " + key + ": " + value;
                }
            }
            props.setProperty(key, value);
            try (var out = Files.newOutputStream(FILE)) { props.store(out, "GenesisS2 Money"); }
        } catch (IOException e) {
            return "Could not write the config: " + e.getMessage();
        }
        load();
        return null;
    }

    /** Every option as it is in the file. */
    public static Properties options() {
        Properties props = new Properties();
        try (var in = Files.newInputStream(FILE)) { props.load(in); } catch (IOException e) { e.printStackTrace(); }
        return props;
    }

    public static void load() {
        Properties props = new Properties();
        try {
            if (Files.exists(FILE)) {
                try (var in = Files.newInputStream(FILE)) { props.load(in); }
            }
            keepBalanceWallet = Boolean.parseBoolean(props.getProperty("keep_balance_wallet", String.valueOf(keepBalanceWallet)));
            keepBalanceAtm = Boolean.parseBoolean(props.getProperty("keep_balance_atm", String.valueOf(keepBalanceAtm)));

            String mode = props.getProperty("full_inventory_mode", fullInventoryMode).trim().toLowerCase();
            fullInventoryMode = Set.of("balance", "cursor", "drop").contains(mode) ? mode : "balance";

            dailyBaseCents = parseInt(props.getProperty("daily_base_cents"), dailyBaseCents);
            dailyGrowthCents = parseInt(props.getProperty("daily_growth_cents"), dailyGrowthCents);
            dailyWeekBonuses = Boolean.parseBoolean(props.getProperty("daily_week_bonuses", String.valueOf(dailyWeekBonuses)));
            dailyWeekScale = parseDouble(props.getProperty("daily_week_scale"), dailyWeekScale);
            dailyWeekBonus = parseDouble(props.getProperty("daily_week_bonus"), dailyWeekBonus);
            dailyMaxCents = parseInt(props.getProperty("daily_max_cents"), dailyMaxCents);

            marketTaxPercent = Math.max(0, Math.min(50, parseDouble(props.getProperty("market_tax_percent"), marketTaxPercent)));
            marketMaxOrders = Math.max(1, Math.min(36, parseInt(props.getProperty("market_max_orders"), marketMaxOrders)));
            marketMaxAmount = Math.max(1, parseInt(props.getProperty("market_max_amount"), marketMaxAmount));

            marketOrderExpiryHours = Math.max(0, parseInt(props.getProperty("market_order_expiry_hours"), marketOrderExpiryHours));
            marketPayToBalance = Boolean.parseBoolean(props.getProperty("market_pay_to_balance", String.valueOf(marketPayToBalance)));
            storageInWorld = Boolean.parseBoolean(props.getProperty("storage_in_world", String.valueOf(storageInWorld)));
            mobDropChance = Math.max(0, Math.min(100, parseDouble(props.getProperty("mob_drop_chance_percent"), mobDropChance)));
            mobDropMaxCents = Math.max(1, Math.min(10_000, parseInt(props.getProperty("mob_drop_max_cents"), mobDropMaxCents)));

            // write the file back so the options always exist for you to edit
            props.setProperty("keep_balance_wallet", String.valueOf(keepBalanceWallet));
            props.setProperty("keep_balance_atm", String.valueOf(keepBalanceAtm));
            props.setProperty("full_inventory_mode", fullInventoryMode);
            props.setProperty("daily_base_cents", String.valueOf(dailyBaseCents));
            props.setProperty("daily_growth_cents", String.valueOf(dailyGrowthCents));
            props.setProperty("daily_week_bonuses", String.valueOf(dailyWeekBonuses));
            props.setProperty("daily_week_scale", String.valueOf(dailyWeekScale));
            props.setProperty("daily_week_bonus", String.valueOf(dailyWeekBonus));
            props.setProperty("daily_max_cents", String.valueOf(dailyMaxCents));
            props.setProperty("market_tax_percent", String.valueOf(marketTaxPercent));
            props.setProperty("market_max_orders", String.valueOf(marketMaxOrders));
            props.setProperty("market_max_amount", String.valueOf(marketMaxAmount));
            props.setProperty("market_order_expiry_hours", String.valueOf(marketOrderExpiryHours));
            props.setProperty("market_pay_to_balance", String.valueOf(marketPayToBalance));
            props.setProperty("storage_in_world", String.valueOf(storageInWorld));
            props.setProperty("mob_drop_chance_percent", String.valueOf(mobDropChance));
            props.setProperty("mob_drop_max_cents", String.valueOf(mobDropMaxCents));
            try (var out = Files.newOutputStream(FILE)) {
                props.store(out, "GenesisS2 Money. full_inventory_mode = balance | cursor | drop");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static int parseInt(String s, int fallback) {
        try { return s == null ? fallback : Integer.parseInt(s.trim()); } catch (NumberFormatException e) { return fallback; }
    }

    private static double parseDouble(String s, double fallback) {
        try { return s == null ? fallback : Double.parseDouble(s.trim()); } catch (NumberFormatException e) { return fallback; }
    }
}