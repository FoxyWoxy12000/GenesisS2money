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

    public static void load() {
        Properties props = new Properties();
        try {
            if (Files.exists(FILE)) {
                try (var in = Files.newInputStream(FILE)) { props.load(in); }
            }
            keepBalanceWallet = Boolean.parseBoolean(props.getProperty("keep_balance_wallet", "false"));
            keepBalanceAtm = Boolean.parseBoolean(props.getProperty("keep_balance_atm", "false"));

            // write the file back so the options always exist for you to edit
            props.setProperty("keep_balance_wallet", String.valueOf(keepBalanceWallet));
            props.setProperty("keep_balance_atm", String.valueOf(keepBalanceAtm));
            try (var out = Files.newOutputStream(FILE)) {
                props.store(out, "GenesisS2 Money: false = balance is paid out as items when the menu closes");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}