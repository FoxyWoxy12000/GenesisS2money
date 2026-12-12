package net.FoxyWoxy.gensiss2money.Core;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class MoneyConfig {
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_money.properties");

    // false = closing the menu pays your balance out as items (conversion only)
    // true  = balance stays saved on the player
    public static boolean keepBalanceWallet = false;
    public static boolean keepBalanceAtm = false;

    // daily login: reward(streak) = base + growth * ln(streak), x weekBonus on every 7th streak day
    public static int dailyBaseCents = 500;     // $3.00 on day 1
    public static int dailyGrowthCents = 350;   // each extra streak day adds less than the one before
    public static double dailyWeekBonus = 2.0;  // multiplier on streak days 7, 14, 21... (1.0 = off)

    public static void load() {
        Properties props = new Properties();
        try {
            if (Files.exists(FILE)) {
                try (var in = Files.newInputStream(FILE)) { props.load(in); }
            }
            keepBalanceWallet = Boolean.parseBoolean(props.getProperty("keep_balance_wallet", "false"));
            keepBalanceAtm = Boolean.parseBoolean(props.getProperty("keep_balance_atm", "false"));
            dailyBaseCents = parseInt(props.getProperty("daily_base_cents"), 300);
            dailyGrowthCents = parseInt(props.getProperty("daily_growth_cents"), 250);
            dailyWeekBonus = parseDouble(props.getProperty("daily_week_bonus"), 2.0);

            // write the file back so the options always exist for you to edit
            props.setProperty("keep_balance_wallet", String.valueOf(keepBalanceWallet));
            props.setProperty("keep_balance_atm", String.valueOf(keepBalanceAtm));
            props.setProperty("daily_base_cents", String.valueOf(dailyBaseCents));
            props.setProperty("daily_growth_cents", String.valueOf(dailyGrowthCents));
            props.setProperty("daily_week_bonus", String.valueOf(dailyWeekBonus));
            try (var out = Files.newOutputStream(FILE)) {
                props.store(out, "GenesisS2 Money: keep_balance_* false = balance is paid out as items when the menu closes");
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
