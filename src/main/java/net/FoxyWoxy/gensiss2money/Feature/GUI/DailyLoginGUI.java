package net.FoxyWoxy.gensiss2money.Feature.GUI;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.MoneyRewards;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Items;

import java.time.Duration;
import java.time.LocalDate;

/**
 * One page, one week: Day 1-7 in a row, a streak summary on top and a countdown to the next reward below.
 * The week shown is the one your streak is currently in (streak day 9 shows week 2).
 * Past days are green panes, today is the bill you get (click it to claim if you stayed online past midnight),
 * future days are black panes with what they will pay.
 */

public class DailyLoginGUI extends SimpleGui {
    private static final int[] DAY_SLOTS = {10, 11, 12, 13, 14, 15, 16};
    private static final int INFO_SLOT = 4;
    private static final int CLOCK_SLOT = 22;

    private LocalDate drawnOn = LocalDate.now();
    private int ticks = 0;

    private DebugToggles.Feature feature() {
        return DebugToggles.Feature.DAILY;
    }

    @Override
    public boolean open() {
        return DebugToggles.check(getPlayer(), feature()) && super.open();
    }

    public DailyLoginGUI(ServerPlayer player) {
        super(MenuType.GENERIC_9x3, player, false);
        redraw();
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false));
    }

    private void redraw() {
        drawnOn = LocalDate.now();
        ServerPlayer p = getPlayer();
        boolean claimed = MoneyRewards.claimedToday(p);
        int current = MoneyRewards.currentStreak(p);
        int weekStart = (current - 1) / 7 * 7;

        setTitle(Component.literal("Daily Login - Week " + (weekStart / 7 + 1)));

        for (int i = 0; i < 27; i++) {
            setSlot(i, new GuiElementBuilder(Items.GRAY_STAINED_GLASS_PANE).hideTooltip());
        }

        // streak summary
        GuiElementBuilder info = new GuiElementBuilder(Items.BOOK)
                .setName(line("Streak: " + (claimed ? current : current - 1) + " day(s)", ChatFormatting.AQUA))
                .addLoreLine(line("Log in every day to keep it going.", ChatFormatting.GRAY))
                .addLoreLine(line("Longer streaks pay more each day.", ChatFormatting.GRAY));
        if (MoneyConfig.dailyWeekBonuses) {
            info.addLoreLine(line("Every finished week pays x" + MoneyConfig.dailyWeekScale + " more.", ChatFormatting.GOLD));
            info.addLoreLine(line("Day 7 of every week pays x" + MoneyConfig.dailyWeekBonus + "!", ChatFormatting.GOLD));
        }
        setSlot(INFO_SLOT, info);

        // the seven days
        for (int i = 0; i < 7; i++) {
            int streakDay = weekStart + i + 1;
            long cents = MoneyRewards.dailyCents(streakDay);
            boolean bonusDay = MoneyRewards.isBonusDay(streakDay);
            String name = "Day " + (i + 1);

            if (streakDay < current) {
                // collected on an earlier day
                GuiElementBuilder b = new GuiElementBuilder(Items.LIME_STAINED_GLASS_PANE)
                        .setName(line(name + " - Collected", ChatFormatting.GREEN))
                        .addLoreLine(line("Streak day " + streakDay, ChatFormatting.GRAY))
                        .addLoreLine(line(Cash.fmt(cents), ChatFormatting.GOLD));
                setSlot(DAY_SLOTS[i], b);
            } else if (streakDay == current) {
                // today
                GuiElementBuilder b = GuiElementBuilder.from(ModItems.stack(Cash.biggest(cents), 1))
                        .glow()
                        .setName(line(name + " - Today", ChatFormatting.YELLOW))
                        .addLoreLine(line("Streak day " + streakDay, ChatFormatting.GRAY))
                        .addLoreLine(line(Cash.fmt(cents), ChatFormatting.GOLD));
                if (bonusDay) b.addLoreLine(line("Weekly bonus!", ChatFormatting.GOLD));
                if (claimed) {
                    b.addLoreLine(line("Collected", ChatFormatting.GREEN));
                } else {
                    b.addLoreLine(line("Click to claim!", ChatFormatting.GREEN));
                    b.setCallback(() -> {
                        if (MoneyRewards.claim(getPlayer())) redraw();
                    });
                }
                setSlot(DAY_SLOTS[i], b);
            } else {
                // still to come
                GuiElementBuilder b = new GuiElementBuilder(Items.BLACK_STAINED_GLASS_PANE)
                        .setName(line(name, ChatFormatting.GRAY))
                        .addLoreLine(line("Streak day " + streakDay, ChatFormatting.DARK_GRAY))
                        .addLoreLine(line("Reward: " + Cash.fmt(cents), ChatFormatting.GOLD));
                if (bonusDay) b.addLoreLine(line("Weekly bonus!", ChatFormatting.GOLD));
                setSlot(DAY_SLOTS[i], b);
            }
        }

        setSlot(CLOCK_SLOT, clock(claimed));
    }

    private GuiElementBuilder clock(boolean claimed) {
        Duration d = MoneyRewards.untilReset();
        String time = String.format("%dh %02dm %02ds", d.toHours(), d.toMinutesPart(), d.toSecondsPart());
        return new GuiElementBuilder(Items.CLOCK)
                .setName(line(claimed ? "Next reward in" : "Reward ready - resets in", ChatFormatting.YELLOW))
                .addLoreLine(line(time, ChatFormatting.WHITE));
    }

    @Override
    public void onOpen() {
        Cash.play(getPlayer(), SoundEvents.CHEST_OPEN, 0.5f, 1.2f);
    }

    @Override
    public void onTick() {
        if (!DebugToggles.allowed(getPlayer(), feature())) {
            close();
            return;
        }
        if (++ticks % 20 != 0) return; // once a second
        if (!LocalDate.now().equals(drawnOn)) {
            redraw(); // midnight passed while open: new day, new state
        } else {
            setSlot(CLOCK_SLOT, clock(MoneyRewards.claimedToday(getPlayer())));
        }
    }
}