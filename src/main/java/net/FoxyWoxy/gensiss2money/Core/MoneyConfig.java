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
    public static boolean keepBalanceWallet = false;
    public static boolean keepBalanceAtm = false;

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