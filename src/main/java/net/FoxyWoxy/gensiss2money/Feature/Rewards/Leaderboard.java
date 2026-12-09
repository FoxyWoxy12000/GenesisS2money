package net.FoxyWoxy.gensiss2money.Feature.Rewards;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lifetime reward stats per player, saved to config/genesiss2_leaderboard.json so offline players still rank.
 * Counts what players earned from advancements and daily logins (not ATM conversions).
 */
public final class Leaderboard {
    public enum Sort { EARNED, ADVANCEMENTS, STREAK }

    public static final class Entry {
        public String name = "";
        public long earned;      // cents
        public int advancements;
        public int bestStreak;
    }

    public record Ranked(String uuid, Entry entry) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type TYPE = new TypeToken<Map<String, Entry>>() {}.getType();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_leaderboard.json");
    private static Map<String, Entry> entries = new HashMap<>();

    private Leaderboard() {}

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                Map<String, Entry> m = GSON.fromJson(Files.readString(FILE), TYPE);
                if (m != null) entries = m;
            }
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
    }

    private static void save() {
        try {
            Files.writeString(FILE, GSON.toJson(entries));
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static Entry entry(ServerPlayer p) {
        Entry e = entries.computeIfAbsent(p.getUUID().toString(), k -> new Entry());
        e.name = p.getName().getString();
        return e;
    }

    public static void touch(ServerPlayer p) {
        entry(p);
        save();
    }

    public static void recordAdvancement(ServerPlayer p, long cents) {
        Entry e = entry(p);
        e.earned += cents;
        e.advancements++;
        save();
    }

    public static void recordDaily(ServerPlayer p, long cents, int streak) {
        Entry e = entry(p);
        e.earned += cents;
        e.bestStreak = Math.max(e.bestStreak, streak);
        save();
    }

    public static long value(Sort sort, Entry e) {
        return switch (sort) {
            case EARNED -> e.earned;
            case ADVANCEMENTS -> e.advancements;
            case STREAK -> e.bestStreak;
        };
    }

    /** Everyone with a score above zero, best first. */
    public static List<Ranked> ranked(Sort sort) {
        List<Ranked> out = new ArrayList<>();
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            if (value(sort, e.getValue()) > 0) out.add(new Ranked(e.getKey(), e.getValue()));
        }
        out.sort(Comparator.comparingLong((Ranked r) -> value(sort, r.entry())).reversed()
                .thenComparing(r -> r.entry().name));
        return out;
    }
}
