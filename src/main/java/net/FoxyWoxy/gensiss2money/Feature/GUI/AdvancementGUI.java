package net.FoxyWoxy.gensiss2money.Feature.GUI;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.AdvancementRewards;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Row 0 = one tab per advancement group, rows 1-4 = that group's advancements, row 5 = page controls.
 * Unlocked = the advancement's own icon (glowing). Locked = black pane. Both show the reward.
 */
public class AdvancementGUI extends SimpleGui {
    private static final int PER_PAGE = 36;
    private static final int FIRST_SLOT = 9;
    private static final int MAX_TABS = 9;
    private static final List<String> VANILLA_ORDER = List.of(
            "minecraft:story", "minecraft:nether", "minecraft:end", "minecraft:adventure", "minecraft:husbandry");

    private record Entry(AdvancementHolder holder, DisplayInfo info, boolean done, int cents, int depth) {}

    private record Group(String key, Component title, ItemStack icon, List<Entry> entries) {
        int unlocked() {
            int n = 0;
            for (Entry e : entries) if (e.done()) n++;
            return n;
        }

        long earned() {
            long n = 0;
            for (Entry e : entries) if (e.done()) n += e.cents();
            return n;
        }

        long total() {
            long n = 0;
            for (Entry e : entries) n += e.cents();
            return n;
        }
    }

    private final List<Group> groups;
    private int tab = 0;
    private int page = 0;

    private DebugToggles.Feature feature() {
        return DebugToggles.Feature.ADVANCEMENT_MENU;
    }

    @Override
    public boolean open() {
        return DebugToggles.check(getPlayer(), feature()) && super.open();
    }

    @Override
    public void onTick() {
        if (!DebugToggles.allowed(getPlayer(), feature())) close(); // switched off while open
    }

    public AdvancementGUI(ServerPlayer player) {
        super(MenuType.GENERIC_9x6, player, false);
        this.groups = build(player);
        redraw();
    }

    // ---------------- data ----------------

    private static List<Group> build(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        Map<String, AdvancementHolder> byId = new HashMap<>();
        for (AdvancementHolder h : server.getAdvancements().getAllAdvancements()) {
            byId.put(h.id().toString(), h);
        }

        Map<String, List<Entry>> byGroup = new LinkedHashMap<>();
        for (AdvancementHolder h : byId.values()) {
            if (h.value().parent().isEmpty()) continue; // tab roots
            DisplayInfo info = h.value().display().orElse(null);
            if (info == null) continue;                  // recipe unlocks etc.

            boolean done = player.getAdvancements().getOrStartProgress(h).isDone();
            Entry entry = new Entry(h, info, done, AdvancementRewards.cents(h, info), depth(h, byId));
            byGroup.computeIfAbsent(groupKey(h), k -> new ArrayList<>()).add(entry);
        }

        List<Group> out = new ArrayList<>();
        for (Map.Entry<String, List<Entry>> e : byGroup.entrySet()) {
            List<Entry> list = e.getValue();
            list.sort(Comparator.<Entry>comparingInt(Entry::depth)
                    .thenComparingInt(Entry::cents)
                    .thenComparing(x -> x.info().getTitle().getString()));

            // the tab's name and icon come from the group's root advancement (e.g. story/root = "Minecraft")
            AdvancementHolder root = byId.get(e.getKey() + "/root");
            DisplayInfo rootInfo = root == null ? null : root.value().display().orElse(null);
            Component title = rootInfo != null ? rootInfo.getTitle() : Component.literal(prettyName(e.getKey()));
            ItemStack icon = rootInfo != null ? rootInfo.getIcon().copy() : new ItemStack(Items.BOOK);
            out.add(new Group(e.getKey(), title, icon, list));
        }

        out.sort(Comparator.comparingInt((Group g) -> {
            int i = VANILLA_ORDER.indexOf(g.key());
            return i < 0 ? 100 : i;
        }).thenComparing(Group::key));

        return out.size() > MAX_TABS ? new ArrayList<>(out.subList(0, MAX_TABS)) : out;
    }

    /** "minecraft:story/mine_stone" -> "minecraft:story" */
    private static String groupKey(AdvancementHolder h) {
        String path = h.id().getPath();
        int slash = path.indexOf('/');
        return h.id().getNamespace() + ":" + (slash < 0 ? path : path.substring(0, slash));
    }

    private static String prettyName(String key) {
        String s = key.substring(key.indexOf(':') + 1).replace('_', ' ');
        return s.isEmpty() ? key : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static int depth(AdvancementHolder h, Map<String, AdvancementHolder> byId) {
        int d = 0;
        AdvancementHolder cur = h;
        while (d < 50) {
            String parent = cur.value().parent().map(Object::toString).orElse(null);
            if (parent == null || !byId.containsKey(parent)) break;
            cur = byId.get(parent);
            d++;
        }
        return d;
    }

    // ---------------- drawing ----------------

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false));
    }

    private static GuiElementBuilder filler() {
        return new GuiElementBuilder(Items.GRAY_STAINED_GLASS_PANE).hideTooltip();
    }

    private void redraw() {
        for (int i = 0; i < 54; i++) setSlot(i, filler());

        if (groups.isEmpty()) {
            setTitle(Component.literal("Advancements"));
            setSlot(22, new GuiElementBuilder(Items.BARRIER)
                    .setName(line("No advancements found", ChatFormatting.RED)));
            return;
        }

        Group group = groups.get(tab);
        int pages = Math.max(1, (group.entries().size() + PER_PAGE - 1) / PER_PAGE);
        if (page >= pages) page = pages - 1;

        setTitle(Component.literal("Advancements: ").append(group.title()));

        // tabs
        for (int i = 0; i < groups.size(); i++) {
            setSlot(i, tabElement(i));
        }

        // advancements
        int start = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE; i++) {
            int idx = start + i;
            if (idx >= group.entries().size()) break;
            setSlot(FIRST_SLOT + i, entryElement(group.entries().get(idx)));
        }

        // page controls
        if (page > 0) {
            setSlot(45, new GuiElementBuilder(Items.ARROW)
                    .setName(line("Previous page", ChatFormatting.YELLOW))
                    .setCallback(() -> {
                        page--;
                        click();
                        redraw();
                    }));
        }
        if (page < pages - 1) {
            setSlot(53, new GuiElementBuilder(Items.ARROW)
                    .setName(line("Next page", ChatFormatting.YELLOW))
                    .setCallback(() -> {
                        page++;
                        click();
                        redraw();
                    }));
        }
        setSlot(49, summaryElement(page + 1, pages));
    }

    private GuiElementBuilder tabElement(int i) {
        Group g = groups.get(i);
        boolean selected = i == tab;
        GuiElementBuilder b = GuiElementBuilder.from(g.icon().copy())
                .hideDefaultTooltip()
                .setName(g.title().copy().withStyle(s -> s
                        .withColor(selected ? ChatFormatting.YELLOW : ChatFormatting.WHITE).withItalic(false)))
                .addLoreLine(line(g.unlocked() + " / " + g.entries().size() + " unlocked", ChatFormatting.GRAY))
                .addLoreLine(line("Earned " + Cash.fmt(g.earned()) + " of " + Cash.fmt(g.total()), ChatFormatting.GOLD))
                .setCallback(() -> {
                    tab = i;
                    page = 0;
                    click();
                    redraw();
                });
        if (selected) b.glow();
        return b;
    }

    private GuiElementBuilder entryElement(Entry e) {
        DisplayInfo info = e.info();
        String reward = "Reward: " + Cash.fmt(e.cents());
        String kind = switch (info.getType()) {
            case CHALLENGE -> "Challenge";
            case GOAL -> "Goal";
            default -> "Task";
        };

        if (e.done()) {
            return GuiElementBuilder.from(info.getIcon().copy())
                    .hideDefaultTooltip()
                    .glow()
                    .setName(info.getTitle().copy().withStyle(s -> s.withColor(ChatFormatting.GREEN).withItalic(false)))
                    .addLoreLine(info.getDescription().copy().withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)))
                    .addLoreLine(line(kind + " - Unlocked", ChatFormatting.GREEN))
                    .addLoreLine(line(reward, ChatFormatting.GOLD));
        }

        boolean hidden = info.isHidden();
        GuiElementBuilder b = new GuiElementBuilder(Items.BLACK_STAINED_GLASS_PANE);
        if (hidden) {
            b.setName(line("???", ChatFormatting.GRAY));
            b.addLoreLine(line("Hidden advancement", ChatFormatting.DARK_GRAY));
        } else {
            b.setName(info.getTitle().copy().withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)));
            b.addLoreLine(info.getDescription().copy().withStyle(s -> s.withColor(ChatFormatting.DARK_GRAY).withItalic(false)));
        }
        b.addLoreLine(line(kind + " - Locked", ChatFormatting.RED));
        b.addLoreLine(line(reward, ChatFormatting.GOLD));
        return b;
    }

    private GuiElementBuilder summaryElement(int pageNumber, int pages) {
        int unlocked = 0, all = 0;
        long earned = 0, total = 0;
        for (Group g : groups) {
            unlocked += g.unlocked();
            all += g.entries().size();
            earned += g.earned();
            total += g.total();
        }
        return new GuiElementBuilder(Items.EXPERIENCE_BOTTLE)
                .setName(line("Total: " + unlocked + " / " + all + " unlocked", ChatFormatting.AQUA))
                .addLoreLine(line("Earned " + Cash.fmt(earned) + " of " + Cash.fmt(total), ChatFormatting.GOLD))
                .addLoreLine(line("Page " + pageNumber + " / " + pages, ChatFormatting.GRAY));
    }

    private void click() {
        Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.3f, 1.6f);
    }
}