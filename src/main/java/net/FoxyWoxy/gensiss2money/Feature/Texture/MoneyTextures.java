package net.FoxyWoxy.gensiss2money.Feature.Texture;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public final class MoneyTextures {
    public enum Mode {
        GAME("game"), ACCURATE("accurate");
        public final String id;
        Mode(String id) { this.id = id; }
    }

    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_money_textures.txt");
    private static Mode current = Mode.GAME;

    public static Mode get() { return current; }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                String s = Files.readString(FILE).trim();
                for (Mode m : Mode.values()) if (m.id.equals(s)) current = m;
            }
        } catch (IOException ignored) {}
    }

    public static void set(Mode m) {
        current = m;
        try { Files.writeString(FILE, m.id); } catch (IOException ignored) {}
    }
}