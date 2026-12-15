package net.FoxyWoxy.gensiss2money.Feature.Rewards;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.FoxyWoxy.gensiss2money.Core.WorldStorage;
import net.FoxyWoxy.gensiss2money.Feature.Market.OrderBook;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.FoxyWoxy.gensiss2money.Core.Balance;
import java.util.HashSet;
import java.util.Set;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Lifetime reward stats per player, saved to config/genesiss2_leaderboard.json so offline players still rank.
 * Counts what players earned from advancements and daily logins (not ATM conversions).
 * Every advancement we counted is remembered in "paid", so revoking it can take the credit back.
 */
public final class Leaderboard {
    public enum Sort { EARNED, ADVANCEMENTS, STREAK }

    public static final class Entry {
        public String name = "";
        public long earned;       // cents: advancements + daily
        public long dailyEarned;  // cents: the daily-login part of earned
        public int advancements;
        public int bestStreak;
        public Map<String, Integer> paid = new HashMap<>(); // advancement id -> cents counted for it
        public long balance;
    }

    public record Ranked(String uuid, Entry entry) {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type TYPE = new TypeToken<Map<String, Entry>>() {}.getType();
    private static Map<String, Entry> entries = new HashMap<>();

    private Leaderboard() {}

    /** Called when a world starts (see WorldStorage). */
    public static void load() {
        entries = new HashMap<>();
        Path file = WorldStorage.leaderboardFile();
        try {
            if (file != null && Files.exists(file)) {
                Map<String, Entry> m = GSON.fromJson(Files.readString(file), TYPE);
                if (m != null) entries = m;
            }
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
    }

    /** Called when the world stops, so the next world never sees this one's data. */
    public static void unload() {
        entries = new HashMap<>();
    }

    private static void save() {
        WorldStorage.write(WorldStorage.leaderboardFile(), GSON.toJson(entries));
    }

    /**
     * Debug: merges a legacy (config folder) leaderboard file into the current data. Players that are
     * already known keep whichever entry has earned more. Returns how many entries were added or replaced.
     */
    public static int importLegacy(Path legacy) throws IOException {
        Map<String, Entry> old = GSON.fromJson(Files.readString(legacy), TYPE);
        if (old == null) return 0;
        int changed = 0;
        for (Map.Entry<String, Entry> e : old.entrySet()) {
            Entry current = entries.get(e.getKey());
            if (current == null || e.getValue().earned >= current.earned) {
                entries.put(e.getKey(), e.getValue());
                changed++;
            }
        }
        save();
        return changed;
    }

    public record Known(String uuid, String name, long balance, boolean online) {}

    /** Remember a player's balance (called when they leave). */
    public static void snapshotBalance(ServerPlayer p) {
        Entry e = entry(p);
        e.balance = Balance.get(p);
        save();
    }

    /** Everyone we know: online players live, offline players as of when they last left. */
    public static List<Known> knownBalances(MinecraftServer server) {
        List<Known> out = new ArrayList<>();
        Set<String> online = new HashSet<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            online.add(p.getUUID().toString());
            out.add(new Known(p.getUUID().toString(), p.getName().getString(), Balance.get(p), true));
        }
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            if (!online.contains(e.getKey())) {
                out.add(new Known(e.getKey(), e.getValue().name, e.getValue().balance, false));
            }
        }
        out.sort(Comparator.comparingLong((Known k) -> k.balance()).reversed().thenComparing(k -> k.name()));
        return out;
    }

    /** Debug: overwrite one stat. */
    public static void set(ServerPlayer p, Sort sort, long value) {
        Entry e = entry(p);
        switch (sort) {
            case EARNED -> e.earned = value;
            case ADVANCEMENTS -> e.advancements = (int) value;
            case STREAK -> e.bestStreak = (int) value;
        }
        save();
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

    // ---------------- advancements ----------------

    /** Counts an advancement. Counting the same one twice only updates its price, never the count. */
    public static void recordAdvancement(ServerPlayer p, String advancementId, long cents) {
        Entry e = entry(p);
        Integer old = e.paid.put(advancementId, (int) cents);
        if (old == null) {
            e.advancements++;
            e.earned += cents;
        } else {
            e.earned += cents - old;
        }
        save();
    }

    /** Takes the credit for one revoked advancement back. */
    public static void revokeAdvancement(ServerPlayer p, String advancementId) {
        Entry e = entries.get(p.getUUID().toString());
        if (e == null) return;
        Integer old = e.paid.remove(advancementId);
        if (old == null) return;
        e.earned = Math.max(0, e.earned - old);
        e.advancements = Math.max(0, e.advancements - 1);
        save();
    }

    /** Rechecks everything we counted against the player's real progress. Returns how many were taken back. */
    public static int syncAdvancements(ServerPlayer p) {
        Entry e = entries.get(p.getUUID().toString());
        if (e == null || e.paid.isEmpty()) return 0;

        MinecraftServer server = p.level().getServer();
        int removed = 0;
        Iterator<Map.Entry<String, Integer>> it = e.paid.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Integer> credited = it.next();
            Identifier id = Identifier.tryParse(credited.getKey());
            AdvancementHolder holder = id == null ? null : server.getAdvancements().get(id);
            boolean stillHas = holder != null && p.getAdvancements().getOrStartProgress(holder).isDone();
            if (stillHas) continue;

            it.remove();
            e.earned = Math.max(0, e.earned - credited.getValue());
            e.advancements = Math.max(0, e.advancements - 1);
            removed++;
        }
        if (removed > 0) save();
        return removed;
    }

    /**
     * Rebuilds the advancement part from what the player really has right now.
     * earned = dailyEarned + every completed advancement at today's prices.
     */
    public static void recount(ServerPlayer p) {
        Entry e = entry(p);
        e.paid.clear();
        for (AdvancementHolder h : p.level().getServer().getAdvancements().getAllAdvancements()) {
            int cents = AdvancementRewards.centsFor(h);
            if (cents > 0 && p.getAdvancements().getOrStartProgress(h).isDone()) {
                e.paid.put(h.id().toString(), cents);
            }
        }
        long sum = 0;
        for (int c : e.paid.values()) sum += c;
        e.advancements = e.paid.size();
        e.earned = e.dailyEarned + sum;
        save();
    }

    // ---------------- daily ----------------

    public static void recordDaily(ServerPlayer p, long cents, int streak) {
        Entry e = entry(p);
        e.earned += cents;
        e.dailyEarned += cents;
        e.bestStreak = Math.max(e.bestStreak, streak);
        save();
    }

    // ---------------- reading / debug ----------------

    public static void reset(ServerPlayer p) {
        entries.remove(p.getUUID().toString());
        save();
    }

    public static String summary(ServerPlayer p) {
        Entry e = entry(p);
        return Cash.fmt(e.earned) + " earned, " + e.advancements + " advancements, best streak " + e.bestStreak;
    }

    public static long value(Sort sort, Entry e) {
        return switch (sort) {
            case EARNED -> e.earned;
            case ADVANCEMENTS -> e.advancements;
            case STREAK -> e.bestStreak;
        };
    }

    /**
     * True when balances are kept (keep_balance_wallet or keep_balance_atm). Then the money board ranks
     * what players HAVE (balance + money held in shop orders) instead of what they earned.
     */
    public static boolean balanceMode() {
        return MoneyConfig.keepBalanceWallet || MoneyConfig.keepBalanceAtm;
    }

    /** What a ranked player's score is for this tab. */
    public static long value(Sort sort, Ranked r) {
        if (sort == Sort.EARNED && balanceMode()) return wealth(r.uuid(), r.entry());
        return value(sort, r.entry());
    }

    /** Balance (live for online players, as of logout for offline ones) plus money held in shop orders. */
    public static long wealth(String uuid, Entry e) {
        long held = 0;
        try {
            held = OrderBook.heldCents(java.util.UUID.fromString(uuid));
        } catch (IllegalArgumentException ignored) {
        }
        return e.balance + held;
    }

    private static void refreshOnline(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Entry e = entries.get(p.getUUID().toString());
            if (e != null) e.balance = Balance.get(p); // in memory only, saved when they leave
        }
    }

    /** Everyone with a score above zero, best first. */
    public static List<Ranked> ranked(Sort sort, MinecraftServer server) {
        if (sort == Sort.EARNED && balanceMode() && server != null) refreshOnline(server);
        List<Ranked> out = new ArrayList<>();
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            Ranked r = new Ranked(e.getKey(), e.getValue());
            if (value(sort, r) > 0) out.add(r);
        }
        out.sort(Comparator.comparingLong((Ranked r) -> value(sort, r)).reversed()
                .thenComparing(r -> r.entry().name));
        return out;
    }
}