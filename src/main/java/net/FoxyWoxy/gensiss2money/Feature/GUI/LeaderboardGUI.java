package net.FoxyWoxy.gensiss2money.Feature.GUI;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.Leaderboard;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.util.List;

/** Top 10 with three tabs (total earned / advancements / best streak) and your own rank at the bottom. */
public class LeaderboardGUI extends SimpleGui {
    private static final int[] RANK_SLOTS = {11, 12, 13, 14, 15, 20, 21, 22, 23, 24};
    private static final int YOU_SLOT = 40;

    private Leaderboard.Sort sort = Leaderboard.Sort.EARNED;

    private DebugToggles.Feature feature() {
        return DebugToggles.Feature.LEADERBOARD;
    }

    @Override
    public boolean open() {
        return DebugToggles.check(getPlayer(), feature()) && super.open();
    }

    @Override
    public void onTick() {
        if (!DebugToggles.allowed(getPlayer(), feature())) close(); // switched off while open
    }

    public LeaderboardGUI(ServerPlayer player) {
        super(MenuType.GENERIC_9x5, player, false);
        redraw();
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false));
    }

    private static String label(Leaderboard.Sort s) {
        return switch (s) {
            case EARNED -> Leaderboard.balanceMode() ? "Total balance" : "Total earned";
            case ADVANCEMENTS -> "Advancements";
            case STREAK -> "Best streak";
        };
    }

    private static String show(Leaderboard.Sort s, long value) {
        return switch (s) {
            case EARNED -> Cash.fmt(value);
            case ADVANCEMENTS -> value + " unlocked";
            case STREAK -> value + " day(s)";
        };
    }

    private void redraw() {
        for (int i = 0; i < 45; i++) {
            setSlot(i, new GuiElementBuilder(Items.GRAY_STAINED_GLASS_PANE).hideTooltip());
        }
        setTitle(Component.literal("Leaderboard: " + label(sort)));

        setSlot(2, tab(Leaderboard.Sort.EARNED, Items.EMERALD));
        setSlot(4, tab(Leaderboard.Sort.ADVANCEMENTS, Items.BOOK));
        setSlot(6, tab(Leaderboard.Sort.STREAK, Items.CLOCK));

        List<Leaderboard.Ranked> ranked = Leaderboard.ranked(sort, getPlayer().level().getServer());
        String me = getPlayer().getUUID().toString();

        for (int i = 0; i < RANK_SLOTS.length && i < ranked.size(); i++) {
            Leaderboard.Ranked r = ranked.get(i);
            Item icon = switch (i) {
                case 0 -> Items.GOLD_INGOT;
                case 1 -> Items.IRON_INGOT;
                case 2 -> Items.COPPER_INGOT;
                default -> Items.PAPER;
            };
            boolean mine = r.uuid().equals(me);
            GuiElementBuilder b = new GuiElementBuilder(icon)
                    .setName(line("#" + (i + 1) + " " + r.entry().name, mine ? ChatFormatting.GREEN : ChatFormatting.YELLOW))
                    .addLoreLine(line(label(sort) + ": " + show(sort, Leaderboard.value(sort, r)), ChatFormatting.WHITE))
                    .addLoreLine(line("Earned " + Cash.fmt(r.entry().earned), ChatFormatting.GOLD))
                    .addLoreLine(line(r.entry().advancements + " advancements, best streak " + r.entry().bestStreak,
                            ChatFormatting.GRAY));
            if (mine) b.glow();
            setSlot(RANK_SLOTS[i], b);
        }

        if (ranked.isEmpty()) {
            setSlot(22, new GuiElementBuilder(Items.BARRIER)
                    .setName(line("Nobody is on the board yet", ChatFormatting.RED)));
        }

        // your own rank
        int rank = -1;
        for (int i = 0; i < ranked.size(); i++) {
            if (ranked.get(i).uuid().equals(me)) {
                rank = i + 1;
                break;
            }
        }
        GuiElementBuilder you = new GuiElementBuilder(Items.NETHER_STAR);
        if (rank < 0) {
            you.setName(line("You are not ranked yet", ChatFormatting.GRAY))
                    .addLoreLine(line("Earn rewards to get on the board.", ChatFormatting.DARK_GRAY));
        } else {
            you.setName(line("Your rank: #" + rank, ChatFormatting.GREEN))
                    .addLoreLine(line(label(sort) + ": " + show(sort,
                            Leaderboard.value(sort, ranked.get(rank - 1))), ChatFormatting.WHITE));
        }
        setSlot(YOU_SLOT, you);
    }

    private GuiElementBuilder tab(Leaderboard.Sort s, Item icon) {
        boolean selected = s == sort;
        GuiElementBuilder b = new GuiElementBuilder(icon)
                .setName(line(label(s), selected ? ChatFormatting.YELLOW : ChatFormatting.WHITE))
                .setCallback(() -> {
                    sort = s;
                    Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.3f, 1.6f);
                    redraw();
                });
        if (selected) b.glow();
        return b;
    }
}