package net.FoxyWoxy.gensiss2money.Feature.Rewards;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.FoxyWoxy.gensiss2money.Feature.GUI.DailyLoginGUI;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class MoneyRewards {
    private static final AttachmentType<DailyData> DAILY = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(ModItems.MOD_ID, "daily"),
            builder -> builder.persistent(DailyData.CODEC).copyOnDeath());

    // players waiting for the daily UI to open (a couple of seconds after joining)
    private static final Map<UUID, Integer> pendingOpen = new HashMap<>();

    public static void init() {
        // daily login: claim on join, then show the UI
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Leaderboard.touch(handler.getPlayer()); // keeps the name on the leaderboard current
            Leaderboard.syncAdvancements(handler.getPlayer()); // drops credit for advancements revoked while offline
            if (claim(handler.getPlayer())
                    && DebugToggles.allowed(handler.getPlayer(), DebugToggles.Feature.DAILY_POPUP)) {
                pendingOpen.put(handler.getPlayer().getUUID(), 40);
            }
        });

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                Leaderboard.snapshotBalance(handler.getPlayer()));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            Iterator<Map.Entry<UUID, Integer>> it = pendingOpen.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Integer> e = it.next();
                if (e.getValue() > 1) {
                    e.setValue(e.getValue() - 1);
                    continue;
                }
                it.remove();
                ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
                if (p != null) new DailyLoginGUI(p).open();
            }
        });

        // random mob drop example
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Monster
                    && source.getEntity() instanceof ServerPlayer p
                    && p.getRandom().nextDouble() * 100 < MoneyConfig.mobDropChance) {
                mobDrop(p);
            }
        });
    }

    // ---------------- daily login ----------------

    public static DailyData data(ServerPlayer p) {
        return p.getAttachedOrElse(DAILY, DailyData.NONE);
    }

    public static boolean claimedToday(ServerPlayer p) {
        return data(p).lastClaim().equals(LocalDate.now().toString());
    }

    /** The streak day that today is (or would be) on: continues if you claimed yesterday, else restarts at 1. */
    public static int currentStreak(ServerPlayer p) {
        DailyData d = data(p);
        LocalDate today = LocalDate.now();
        if (d.lastClaim().equals(today.toString())) return d.streak();
        if (d.lastClaim().equals(today.minusDays(1).toString())) return d.streak() + 1;
        return 1;
    }

    /**
     * Reward for a streak day: base + growth * ln(day). The log means it never stops growing,
     * but each extra day adds a little less than the day before. Every 7th day gets a bonus.
     */
    /** True on day 7, 14, 21... when the weekly bonus is on. */
    /** True on day 7, 14, 21... when the weekly options are on. */
    public static boolean isBonusDay(int streakDay) {
        return MoneyConfig.dailyWeekBonuses && MoneyConfig.dailyWeekBonus != 1.0 && streakDay % 7 == 0;
    }

    public static long dailyCents(int streakDay) {
        // 1) daily increase: base + growth * ln(day). Never stops growing, each day adds a little less
        double raw = MoneyConfig.dailyBaseCents + MoneyConfig.dailyGrowthCents * Math.log(streakDay);
        double c = raw;

        if (MoneyConfig.dailyWeekBonuses) {
            // 2) weekly multiplier: the whole reward x1.2 for every finished week
            c = raw * Math.pow(MoneyConfig.dailyWeekScale, (streakDay - 1) / 7);
            // 3) day-7 bonus: worked out from the UNscaled amount, so the weekly multiplier never touches it
            if (isBonusDay(streakDay)) c += raw * (MoneyConfig.dailyWeekBonus - 1);
        }

        if (MoneyConfig.dailyMaxCents > 0) c = Math.min(c, MoneyConfig.dailyMaxCents);
        return Math.max(5, Math.round(c / 5.0) * 5); // round to 5 cents so it pays in fewer coins
    }

    /** Pays today's reward if it hasn't been claimed. Returns true if it paid. */
    public static boolean claim(ServerPlayer p) {
        if (!DebugToggles.allowed(p, DebugToggles.Feature.DAILY)) return false;
        if (claimedToday(p)) return false;
        int streak = currentStreak(p);
        p.setAttached(DAILY, new DailyData(LocalDate.now().toString(), streak));

        long cents = dailyCents(streak);
        Cash.pay(p, cents);
        Leaderboard.recordDaily(p, cents, streak);
        Cash.play(p, SoundEvents.PLAYER_LEVELUP, 0.6f, 1.2f);
        p.displayClientMessage(Component.literal("Daily reward: " + Cash.fmt(cents)
                + " (day " + streak + " streak)").withStyle(ChatFormatting.GOLD), false);
        return true;
    }

    public static Duration untilReset() {
        LocalDateTime now = LocalDateTime.now();
        return Duration.between(now, LocalDate.now().plusDays(1).atStartOfDay());
    }

    // ---------------- items ----------------

    //------------------ helpers --------------
    public static void mobDrop(ServerPlayer p) {
        if (!DebugToggles.allowed(p, DebugToggles.Feature.MOB_DROPS)) return;
        give(p, Money.CENT, 1 + p.getRandom().nextInt(MoneyConfig.mobDropMaxCents));
    }

    public static void give(ServerPlayer player, Money m, int count) {
        Cash.give(player, m, count);
    }

    /** Debug: makes the NEXT claim be this streak day, and un-claims today. */
    public static void debugSetNextDay(ServerPlayer p, int day) {
        p.setAttached(DAILY, new DailyData(LocalDate.now().minusDays(1).toString(), day - 1));
    }

    /** Debug: wipes the daily streak completely. */
    public static void debugClear(ServerPlayer p) {
        p.setAttached(DAILY, DailyData.NONE);
    }
}