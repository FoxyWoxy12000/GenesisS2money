package net.FoxyWoxy.gensiss2money.Feature.GUI;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Feature.Market.Category;
import net.FoxyWoxy.gensiss2money.Feature.Market.ItemUtil;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketCatalog;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketItem;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketResult;
import net.FoxyWoxy.gensiss2money.Feature.Market.OrderBook;
import net.FoxyWoxy.gensiss2money.Feature.Market.VoidMarket;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * /sell and /buy: the instant market. The void pays little and charges a lot (see MarketCatalog).
 *
 * Normal mode: clicking an item opens a page to pick the amount, then Confirm, so nothing is bought or sold by accident.
 * Quick mode (toggle on the main page, remembered per player): the amount buttons on the bottom row are used and
 * a click on an item trades straight away.
 *
 * Main page layout: top row = info (click for /shop), category tabs, switch sell/buy. Middle = items.
 * Bottom row = page arrows, amount buttons (quick mode only), "sell everything", quick mode toggle.
 */
public class VoidMarketGUI extends SimpleGui {
    public enum Mode { SELL, BUY }

    private static final int PER_PAGE = 36; // slots 9..44
    private static final int[] QTY = {1, 16, 64, Integer.MAX_VALUE};
    private static final String[] QTY_LABEL = {"x1", "x16", "x64", "Max"};
    private static final int CUSTOM = 4; // qtyIndex of the typed-in amount
    private static final String QUICK_TAG = "genesis_quick_trade"; // stored on the player, so it is remembered

    private final Mode mode;
    private final List<MarketItem> all = new ArrayList<>(MarketCatalog.all());
    private Category cat = null; // null = every category
    private int qtyIndex = 0;
    private int customQty = 1;
    private int page = 0;
    private MarketItem selected = null; // normal mode: the item whose amount page is open
    private int detailQty = 1;
    private boolean armed = false; // "sell everything" needs a second click
    private String status = null;
    private boolean statusOk = true;

    private DebugToggles.Feature feature() {
        return mode == Mode.SELL ? DebugToggles.Feature.SELL : DebugToggles.Feature.BUY;
    }

    @Override
    public boolean open() {
        return DebugToggles.check(getPlayer(), feature()) && super.open();
    }

    public VoidMarketGUI(ServerPlayer player, Mode mode) {
        super(MenuType.GENERIC_9x6, player, false);
        this.mode = mode;
        redraw();
    }

    /** Re-opens with the same state (used after the anvil closes). */
    private VoidMarketGUI(ServerPlayer player, VoidMarketGUI from) {
        super(MenuType.GENERIC_9x6, player, false);
        this.mode = from.mode;
        this.cat = from.cat;
        this.qtyIndex = from.qtyIndex;
        this.customQty = from.customQty;
        this.page = from.page;
        this.selected = from.selected;
        this.detailQty = from.detailQty;
        this.status = from.status;
        this.statusOk = from.statusOk;
        redraw();
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false));
    }

    private boolean quick() { return getPlayer().getTags().contains(QUICK_TAG); }

    private void toggleQuick() {
        if (quick()) getPlayer().removeTag(QUICK_TAG);
        else getPlayer().addTag(QUICK_TAG);
        armed = false;
        selected = null;
        Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.4f, 1.4f);
        redraw();
    }

    private int requested() { return qtyIndex == CUSTOM ? customQty : QTY[qtyIndex]; }

    private List<MarketItem> visible() {
        if (cat == null) return all;
        List<MarketItem> out = new ArrayList<>();
        for (MarketItem mi : all) if (mi.category() == cat) out.add(mi);
        return out;
    }

    @Override
    public void onTick() {
        if (!DebugToggles.allowed(getPlayer(), feature())) close(); // switched off while open
    }

    // ---------------- drawing ----------------

    private void redraw() {
        for (int i = 0; i < 54; i++) {
            setSlot(i, new GuiElementBuilder(Items.GRAY_STAINED_GLASS_PANE).hideTooltip());
        }
        if (!quick() && selected != null) drawDetail();
        else drawList();
    }

    private void drawList() {
        ServerPlayer p = getPlayer();
        boolean quick = quick();
        setTitle(Component.literal(mode == Mode.SELL ? "Sell to the Void" : "Buy from the Void"));

        // ---- top row: status, tabs, switch
        GuiElementBuilder info = new GuiElementBuilder(mode == Mode.SELL ? Items.HOPPER : Items.ENDER_CHEST)
                .setName(line(mode == Mode.SELL ? "The void buys cheap" : "The void sells dear", ChatFormatting.GOLD))
                .addLoreLine(line("You have " + Cash.fmt(Cash.carried(p)), ChatFormatting.WHITE))
                .addLoreLine(line("Want a fair price? Click here for the player shop (/shop).", ChatFormatting.GRAY))
                .setCallback(() -> new ShopGUI(p).open());
        if (status != null) info.addLoreLine(line(status, statusOk ? ChatFormatting.GREEN : ChatFormatting.RED));
        setSlot(0, info);

        drawTabs();

        setSlot(8, new GuiElementBuilder(mode == Mode.SELL ? Items.ENDER_CHEST : Items.HOPPER)
                .setName(line(mode == Mode.SELL ? "Switch to /buy" : "Switch to /sell", ChatFormatting.YELLOW))
                .setCallback(() -> new VoidMarketGUI(p, mode == Mode.SELL ? Mode.BUY : Mode.SELL).open()));

        // ---- items
        List<MarketItem> list = visible();
        int from = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && from + i < list.size(); i++) {
            setSlot(9 + i, cell(list.get(from + i)));
        }

        // ---- bottom row
        int lastPage = Math.max(0, (list.size() - 1) / PER_PAGE);
        if (page > 0) {
            setSlot(45, new GuiElementBuilder(Items.ARROW).setName(line("Previous page", ChatFormatting.YELLOW))
                    .setCallback(() -> { page--; armed = false; redraw(); }));
        }
        if (page < lastPage) {
            setSlot(53, new GuiElementBuilder(Items.ARROW).setName(line("Next page", ChatFormatting.YELLOW))
                    .setCallback(() -> { page++; armed = false; redraw(); }));
        }

        if (quick) {
            for (int i = 0; i < QTY.length; i++) {
                setSlot(46 + i, qtyButton(QTY_LABEL[i], i));
            }
            setSlot(50, qtyButton(qtyIndex == CUSTOM ? "x" + customQty : "Custom", CUSTOM));
        }

        if (mode == Mode.SELL) drawSellAll();

        GuiElementBuilder toggle = new GuiElementBuilder(Items.LEVER)
                .setName(line("Quick mode: " + (quick ? "ON" : "OFF"), quick ? ChatFormatting.GREEN : ChatFormatting.RED))
                .addLoreLine(line(quick ? "Clicking an item trades straight away." : "Clicking an item opens an amount page with a confirm button.",
                        ChatFormatting.GRAY))
                .addLoreLine(line("Click to switch", ChatFormatting.YELLOW))
                .setCallback(() -> toggleQuick());
        if (quick) toggle.glow();
        setSlot(52, toggle);
    }

    private GuiElementBuilder qtyButton(String label, int index) {
        boolean selected = index == qtyIndex;
        boolean custom = index == CUSTOM;
        GuiElementBuilder b = new GuiElementBuilder(custom ? Items.NAME_TAG : Items.PAPER)
                .setName(line("Amount: " + label, selected ? ChatFormatting.YELLOW : ChatFormatting.WHITE))
                .addLoreLine(line(mode == Mode.SELL ? "Each click sells up to this many." : "Each click buys up to this many.",
                        ChatFormatting.GRAY));
        if (custom) b.addLoreLine(line("Click to type any amount", ChatFormatting.YELLOW));
        b.setCallback(() -> {
            armed = false;
            Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.3f, 1.6f);
            if (custom) {
                typeAmount();
            } else {
                qtyIndex = index;
                redraw();
            }
        });
        if (selected) b.glow();
        return b;
    }

    private void drawTabs() {
        List<Category> present = new ArrayList<>();
        for (Category c : Category.values()) {
            for (MarketItem mi : all) {
                if (mi.category() == c) { present.add(c); break; }
            }
        }
        setSlot(1, tab(null, "All items", Items.CHEST));
        for (int i = 0; i < present.size() && 2 + i <= 7; i++) {
            Category c = present.get(i);
            setSlot(2 + i, tab(c, c.label, c.icon));
        }
    }

    private GuiElementBuilder tab(Category c, String label, net.minecraft.world.item.Item icon) {
        boolean selected = c == cat;
        GuiElementBuilder b = new GuiElementBuilder(icon)
                .setName(line(label, selected ? ChatFormatting.YELLOW : ChatFormatting.WHITE))
                .setCallback(() -> {
                    cat = c;
                    page = 0;
                    armed = false;
                    Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.3f, 1.6f);
                    redraw();
                });
        if (selected) b.glow();
        return b;
    }

    private GuiElementBuilder cell(MarketItem mi) {
        ServerPlayer p = getPlayer();
        GuiElementBuilder b = GuiElementBuilder.from(new ItemStack(mi.item()));
        long bestBuy = OrderBook.bestBuy(mi.id());
        long bestSell = OrderBook.bestSell(mi.id());

        if (mode == Mode.SELL) {
            int have = ItemUtil.count(p, mi.item());
            int qty = Math.min(requested(), have);
            b.addLoreLine(line("The void pays " + Cash.fmtUnit(mi.sell()) + " each", ChatFormatting.GOLD))
                    .addLoreLine(line("You have: " + have, ChatFormatting.WHITE));
            if (!quick()) {
                b.addLoreLine(line("Click: choose how many to sell", ChatFormatting.YELLOW));
            } else if (qty > 0) {
                long pay = mi.sellValue(qty);
                b.addLoreLine(line(pay >= 1 ? "Click: sell " + qty + " for " + Cash.fmt(pay)
                        : "Click: " + qty + " is worth under a cent", ChatFormatting.YELLOW));
            }
            if (bestBuy > 0) {
                b.addLoreLine(line("A player will pay " + Cash.fmt(bestBuy) + " each in /shop", ChatFormatting.GREEN));
            }
            b.setCallback(() -> { if (quick()) doSell(mi); else openDetail(mi); });
        } else {
            int qty = VoidMarket.affordableQty(p, mi, requested());
            b.addLoreLine(line("The void charges " + Cash.fmtUnit(mi.buy()) + " each", ChatFormatting.GOLD));
            if (!quick()) {
                b.addLoreLine(line("Click: choose how many to buy", ChatFormatting.YELLOW));
            } else if (qty > 0) {
                b.addLoreLine(line("Click: buy " + qty + " for " + Cash.fmt(mi.buyCost(qty)), ChatFormatting.YELLOW));
            } else {
                b.addLoreLine(line("You can't afford or carry any", ChatFormatting.RED));
            }
            if (bestSell > 0) {
                b.addLoreLine(line("A player sells for " + Cash.fmt(bestSell) + " each in /shop", ChatFormatting.GREEN));
            }
            b.setCallback(() -> { if (quick()) doBuy(mi); else openDetail(mi); });
        }
        return b;
    }

    private long sellAllTotal() {
        long total = 0;
        for (MarketItem mi : all) {
            int have = ItemUtil.count(getPlayer(), mi.item());
            if (have > 0) total += mi.sellValue(have);
        }
        return total;
    }

    private void drawSellAll() {
        long total = sellAllTotal();
        GuiElementBuilder b = new GuiElementBuilder(armed ? Items.RED_STAINED_GLASS_PANE : Items.LIME_STAINED_GLASS_PANE)
                .setName(line(armed ? "Click again to confirm" : "Sell everything sellable", armed ? ChatFormatting.RED : ChatFormatting.GREEN))
                .addLoreLine(line("Every plain stack in your inventory that the void buys.", ChatFormatting.GRAY))
                .addLoreLine(line("You would get " + Cash.fmt(total), ChatFormatting.GOLD))
                .setCallback(() -> sellAll());
        if (armed) b.glow();
        setSlot(51, b);
    }

    // ---------------- amount page (normal mode) ----------------

    private void openDetail(MarketItem mi) {
        selected = mi;
        detailQty = 1;
        status = null;
        armed = false;
        redraw();
    }

    /** Most that makes sense on the amount page: what you own when selling, what you can afford and carry when buying. */
    private int detailMax() {
        ServerPlayer p = getPlayer();
        if (mode == Mode.SELL) return Math.max(1, ItemUtil.count(p, selected.item()));
        return Math.max(1, VoidMarket.affordableQty(p, selected, Integer.MAX_VALUE));
    }

    private void drawDetail() {
        ServerPlayer p = getPlayer();
        MarketItem mi = selected;
        int max = detailMax();
        detailQty = Math.max(1, Math.min(max, detailQty));
        boolean sell = mode == Mode.SELL;
        setTitle(Component.literal((sell ? "Sell " : "Buy ") + mi.plainName()));

        int have = ItemUtil.count(p, mi.item());
        GuiElementBuilder icon = GuiElementBuilder.from(new ItemStack(mi.item()));
        if (sell) {
            icon.addLoreLine(line("The void pays " + Cash.fmtUnit(mi.sell()) + " each", ChatFormatting.GOLD))
                    .addLoreLine(line("You have: " + have, ChatFormatting.WHITE));
            long bestBuy = OrderBook.bestBuy(mi.id());
            if (bestBuy > 0) icon.addLoreLine(line("A player will pay " + Cash.fmt(bestBuy) + " each in /shop", ChatFormatting.GREEN));
        } else {
            icon.addLoreLine(line("The void charges " + Cash.fmtUnit(mi.buy()) + " each", ChatFormatting.GOLD))
                    .addLoreLine(line("You have " + Cash.fmt(Cash.carried(p)), ChatFormatting.WHITE));
            long bestSell = OrderBook.bestSell(mi.id());
            if (bestSell > 0) icon.addLoreLine(line("A player sells for " + Cash.fmt(bestSell) + " each in /shop", ChatFormatting.GREEN));
        }
        setSlot(4, icon);

        // amount row
        int[] deltas = {-64, -16, -1, 1, 16, 64};
        int[] slots = {10, 11, 12, 14, 15, 16};
        for (int i = 0; i < deltas.length; i++) setSlot(slots[i], step(deltas[i]));
        setSlot(13, new GuiElementBuilder(Items.PAPER)
                .setName(line("Amount: " + detailQty, ChatFormatting.YELLOW))
                .addLoreLine(line("Most: " + max, ChatFormatting.GRAY))
                .addLoreLine(line("Click to type an amount", ChatFormatting.YELLOW))
                .setCallback(() -> typeDetailAmount()));
        setSlot(17, new GuiElementBuilder(Items.NETHER_STAR).setName(line("Max (" + max + ")", ChatFormatting.YELLOW))
                .setCallback(() -> {
                    detailQty = detailMax();
                    Cash.play(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.3f, 1.6f);
                    redraw();
                }));

        // summary + confirm
        boolean possible;
        String summary;
        if (sell) {
            long pay = mi.sellValue(detailQty);
            possible = have > 0 && pay >= 1;
            summary = have <= 0 ? "You have none to sell"
                    : pay < 1 ? detailQty + " is worth under a cent, pick more"
                      : "Sell " + detailQty + " for " + Cash.fmt(pay);
        } else {
            long cost = mi.buyCost(detailQty);
            possible = VoidMarket.affordableQty(p, mi, detailQty) >= detailQty;
            summary = possible ? "Buy " + detailQty + " for " + Cash.fmt(cost)
                    : "You can't afford or carry " + detailQty;
        }
        GuiElementBuilder confirm = new GuiElementBuilder(possible ? Items.LIME_STAINED_GLASS_PANE : Items.BARRIER)
                .setName(line(summary, possible ? ChatFormatting.GREEN : ChatFormatting.RED));
        if (possible) {
            confirm.addLoreLine(line("Click to confirm", ChatFormatting.YELLOW));
            confirm.setCallback(() -> {
                feedback(sell ? VoidMarket.sell(p, mi, detailQty) : VoidMarket.buy(p, mi, detailQty));
                selected = null;
                redraw();
            });
        }
        if (status != null) confirm.addLoreLine(line(status, statusOk ? ChatFormatting.GREEN : ChatFormatting.RED));
        setSlot(31, confirm);

        setSlot(45, new GuiElementBuilder(Items.ARROW).setName(line("Back", ChatFormatting.YELLOW))
                .setCallback(() -> { selected = null; redraw(); }));
    }

    private GuiElementBuilder step(int delta) {
        boolean plus = delta > 0;
        return new GuiElementBuilder(plus ? Items.LIME_STAINED_GLASS_PANE : Items.RED_STAINED_GLASS_PANE)
                .setName(line((plus ? "+" : "-") + Math.abs(delta), plus ? ChatFormatting.GREEN : ChatFormatting.RED))
                .setCallback(() -> {
                    detailQty = (int) Math.max(1, Math.min(detailMax(), (long) detailQty + delta));
                    Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.2f, plus ? 1.6f : 1.2f);
                    redraw();
                });
    }

    private void typeDetailAmount() {
        ServerPlayer p = getPlayer();
        int max = detailMax();
        new NumberInputGui(p, "Amount: " + selected.plainName(), String.valueOf(detailQty),
                List.of("1 to " + max, "Examples: 64, 2s (2 stacks), 1k (1000)"),
                text -> NumberInputGui.parseAmount(text, max),
                v -> {
                    VoidMarketGUI next = new VoidMarketGUI(p, this);
                    next.detailQty = (int) (long) v;
                    next.redraw();
                    next.open();
                }).open();
    }

    // ---------------- actions ----------------

    private void typeAmount() {
        ServerPlayer p = getPlayer();
        new NumberInputGui(p, "Amount to " + (mode == Mode.SELL ? "sell" : "buy"), String.valueOf(customQty),
                List.of("How many per click.", "Examples: 64, 2s (2 stacks), 1k (1000)"),
                text -> NumberInputGui.parseAmount(text, 1_000_000),
                v -> {
                    VoidMarketGUI next = new VoidMarketGUI(p, this);
                    next.customQty = (int) (long) v;
                    next.qtyIndex = CUSTOM;
                    next.redraw();
                    next.open();
                }).open();
    }

    private void feedback(MarketResult r) {
        status = r.message();
        statusOk = r.ok();
        getPlayer().displayClientMessage(Component.literal(r.message())
                .withStyle(r.ok() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
        if (r.ok()) Cash.play(getPlayer(), SoundEvents.ITEM_PICKUP, 0.6f, 1.2f);
        else Cash.play(getPlayer(), SoundEvents.VILLAGER_NO, 0.6f, 1.0f);
    }

    private void doSell(MarketItem mi) {
        armed = false;
        feedback(VoidMarket.sell(getPlayer(), mi, requested()));
        redraw();
    }

    private void doBuy(MarketItem mi) {
        armed = false;
        feedback(VoidMarket.buy(getPlayer(), mi, requested()));
        redraw();
    }

    private void sellAll() {
        if (!DebugToggles.check(getPlayer(), DebugToggles.Feature.SELL)) return;
        if (!armed) {
            armed = true;
            redraw();
            return;
        }
        armed = false;
        ServerPlayer p = getPlayer();
        long total = 0;
        for (MarketItem mi : all) {
            int have = ItemUtil.count(p, mi.item());
            if (have <= 0) continue;
            long pay = mi.sellValue(have);
            if (pay < 1) continue; // not worth a cent yet, keep them
            ItemUtil.remove(p, mi.item(), have);
            total += pay;
        }
        if (total > 0) {
            Cash.payout(p, total);
            feedback(MarketResult.ok("Sold everything for " + Cash.fmt(total) + "."));
        } else {
            feedback(MarketResult.fail("Nothing sellable in your inventory."));
        }
        redraw();
    }
}