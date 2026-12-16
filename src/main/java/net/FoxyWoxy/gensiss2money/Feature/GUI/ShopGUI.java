package net.FoxyWoxy.gensiss2money.Feature.GUI;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.FoxyWoxy.gensiss2money.Feature.Market.OrderBook;
import net.FoxyWoxy.gensiss2money.Feature.Market.Category;
import net.FoxyWoxy.gensiss2money.Feature.Market.ItemUtil;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketCatalog;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketItem;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketResult;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/**
 * /shop: the player market. Four screens in one menu:
 *  BROWSE  every tradable item with its best prices
 *  ITEM    the order book for one item, plus "create buy order" / "create sell offer"
 *  SETUP   pick amount and price with the +/- buttons or by typing them in an anvil, then confirm
 *  ORDERS  your open orders: click to claim, shift-click to cancel
 */
public class ShopGUI extends SimpleGui {
    private enum View { BROWSE, ITEM, SETUP, ORDERS }

    private static final int PER_PAGE = 36; // slots 9..44

    private final List<MarketItem> list = new ArrayList<>(MarketCatalog.all());
    private View view = View.BROWSE;
    private Category cat = null; // null = every category
    private int page = 0;
    private MarketItem selected;
    private boolean setupBuy;
    private int setupQty = 1;
    private long setupPrice = 1;
    private String status = null;
    private boolean statusOk = true;

    private DebugToggles.Feature feature() {
        return DebugToggles.Feature.SHOP;
    }

    @Override
    public boolean open() {
        return DebugToggles.check(getPlayer(), feature()) && super.open();
    }

    public ShopGUI(ServerPlayer player) {
        super(MenuType.GENERIC_9x6, player, false);
        redraw();
    }

    /** Re-opens with the same state (used after the anvil closes). */
    private ShopGUI(ServerPlayer player, ShopGUI from) {
        super(MenuType.GENERIC_9x6, player, false);
        this.view = from.view;
        this.cat = from.cat;
        this.page = from.page;
        this.selected = from.selected;
        this.setupBuy = from.setupBuy;
        this.setupQty = from.setupQty;
        this.setupPrice = from.setupPrice;
        this.status = from.status;
        this.statusOk = from.statusOk;
        redraw();
    }

    private static Component line(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withColor(color).withItalic(false));
    }

    private static GuiElementBuilder filler() {
        return new GuiElementBuilder(Items.GRAY_STAINED_GLASS_PANE).hideTooltip();
    }

    @Override
    public void onTick() {
        if (!DebugToggles.allowed(getPlayer(), feature())) close(); // switched off while open
    }

    // ---------------- drawing ----------------

    private void redraw() {
        for (int i = 0; i < 54; i++) setSlot(i, filler());
        switch (view) {
            case BROWSE -> drawBrowse();
            case ITEM -> drawItem();
            case SETUP -> drawSetup();
            case ORDERS -> drawOrders();
        }
    }

    private GuiElementBuilder header(Item icon, String title, String... lore) {
        GuiElementBuilder b = new GuiElementBuilder(icon).setName(line(title, ChatFormatting.GOLD));
        for (String l : lore) b.addLoreLine(line(l, ChatFormatting.GRAY));
        b.addLoreLine(line("You have " + Cash.fmt(Cash.carried(getPlayer())), ChatFormatting.WHITE));
        if (status != null) b.addLoreLine(line(status, statusOk ? ChatFormatting.GREEN : ChatFormatting.RED));
        return b;
    }

    private GuiElementBuilder button(Item icon, String name, ChatFormatting color, Runnable action) {
        return new GuiElementBuilder(icon).setName(line(name, color)).setCallback(() -> {
            Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.3f, 1.6f);
            action.run();
        });
    }

    private void go(View v) {
        view = v;
        redraw();
    }

    // ---- BROWSE ----

    private List<MarketItem> visible() {
        if (cat == null) return list;
        List<MarketItem> out = new ArrayList<>();
        for (MarketItem mi : list) if (mi.category() == cat) out.add(mi);
        return out;
    }

    private void drawBrowse() {
        ServerPlayer p = getPlayer();
        setTitle(Component.literal("Shop"));

        // top row: info, category tabs, your orders
        setSlot(0, header(Items.EMERALD, "Player Shop",
                "Players trade here at prices set by players.",
                "The void's prices are always worse."));
        setSlot(1, tab(null, "All items", Items.CHEST));
        int slot = 2;
        for (Category c : Category.values()) {
            boolean any = false;
            for (MarketItem mi : list) if (mi.category() == c) { any = true; break; }
            if (any && slot <= 7) setSlot(slot++, tab(c, c.label, c.icon));
        }
        setSlot(8, ordersButton());

        List<MarketItem> shown = visible();
        int from = page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && from + i < shown.size(); i++) {
            MarketItem mi = shown.get(from + i);
            long bestBuy = OrderBook.bestBuy(mi.id());
            long bestSell = OrderBook.bestSell(mi.id());
            GuiElementBuilder b = GuiElementBuilder.from(new ItemStack(mi.item()))
                    .addLoreLine(line("Void pays " + Cash.fmtUnit(mi.sell()) + ", charges " + Cash.fmtUnit(mi.buy()), ChatFormatting.DARK_GRAY))
                    .addLoreLine(line("Highest buy order: " + (bestBuy > 0 ? Cash.fmt(bestBuy) : "none"), ChatFormatting.GREEN))
                    .addLoreLine(line("Lowest sell offer: " + (bestSell > 0 ? Cash.fmt(bestSell) : "none"), ChatFormatting.GOLD))
                    .addLoreLine(line("Click to open", ChatFormatting.YELLOW))
                    .setCallback(() -> {
                        selected = mi;
                        status = null;
                        go(View.ITEM);
                    });
            setSlot(9 + i, b);
        }

        // bottom row: paging + the instant void screens
        int lastPage = Math.max(0, (shown.size() - 1) / PER_PAGE);
        if (page > 0) setSlot(45, button(Items.ARROW, "Previous page", ChatFormatting.YELLOW, () -> { page--; redraw(); }));
        if (page < lastPage) setSlot(53, button(Items.ARROW, "Next page", ChatFormatting.YELLOW, () -> { page++; redraw(); }));
        setSlot(47, new GuiElementBuilder(Items.ENDER_CHEST).setName(line("Buy from the void (/buy)", ChatFormatting.YELLOW))
                .addLoreLine(line("Instant, but expensive.", ChatFormatting.GRAY))
                .setCallback(() -> new VoidMarketGUI(p, VoidMarketGUI.Mode.BUY).open()));
        setSlot(51, new GuiElementBuilder(Items.HOPPER).setName(line("Sell to the void (/sell)", ChatFormatting.YELLOW))
                .addLoreLine(line("Instant, but cheap.", ChatFormatting.GRAY))
                .setCallback(() -> new VoidMarketGUI(p, VoidMarketGUI.Mode.SELL).open()));
    }

    private GuiElementBuilder tab(Category c, String label, net.minecraft.world.item.Item icon) {
        boolean selected = c == cat;
        GuiElementBuilder b = new GuiElementBuilder(icon)
                .setName(line(label, selected ? ChatFormatting.YELLOW : ChatFormatting.WHITE))
                .setCallback(() -> {
                    cat = c;
                    page = 0;
                    Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.3f, 1.6f);
                    redraw();
                });
        if (selected) b.glow();
        return b;
    }

    private GuiElementBuilder ordersButton() {
        ServerPlayer p = getPlayer();
        int open = OrderBook.mine(p.getUUID()).size();
        int waiting = OrderBook.pendingClaims(p.getUUID());
        GuiElementBuilder b = new GuiElementBuilder(Items.CHEST)
                .setName(line("Your orders (" + open + "/" + MoneyConfig.marketMaxOrders + ")", ChatFormatting.YELLOW))
                .addLoreLine(line(waiting > 0 ? waiting + " order(s) have something to claim!" : "Nothing to claim.",
                        waiting > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY))
                .setCallback(() -> {
                    status = null;
                    go(View.ORDERS);
                });
        if (waiting > 0) b.glow();
        return b;
    }

    // ---- ITEM (order book) ----

    private void drawItem() {
        MarketItem mi = selected;
        setTitle(Component.literal("Shop: " + mi.plainName()));

        setSlot(13, GuiElementBuilder.from(new ItemStack(mi.item()))
                .addLoreLine(line("Void pays " + Cash.fmtUnit(mi.sell()) + " each (instant sell)", ChatFormatting.DARK_GRAY))
                .addLoreLine(line("Void charges " + Cash.fmtUnit(mi.buy()) + " each (instant buy)", ChatFormatting.DARK_GRAY))
                .addLoreLine(line(mi.canOrder() ? "Order prices: " + Cash.fmt(mi.minOrder()) + " to " + Cash.fmt(mi.maxOrder())
                        : "No player orders for this item", ChatFormatting.GRAY)));
        if (status != null) {
            setSlot(4, new GuiElementBuilder(Items.PAPER).setName(line(status, statusOk ? ChatFormatting.GREEN : ChatFormatting.RED)));
        }

        // order book
        setSlot(18, new GuiElementBuilder(Items.LIME_STAINED_GLASS_PANE).setName(line("Buy orders", ChatFormatting.GREEN))
                .addLoreLine(line("Players who want to buy. Highest first.", ChatFormatting.GRAY))
                .addLoreLine(line("Sell an item at or below one of these to sell instantly.", ChatFormatting.GRAY)));
        drawLevels(OrderBook.depth(mi.id(), true, 5), 19, ChatFormatting.GREEN);
        setSlot(27, new GuiElementBuilder(Items.ORANGE_STAINED_GLASS_PANE).setName(line("Sell offers", ChatFormatting.GOLD))
                .addLoreLine(line("Players who want to sell. Lowest first.", ChatFormatting.GRAY))
                .addLoreLine(line("Bid at or above one of these to buy instantly.", ChatFormatting.GRAY)));
        drawLevels(OrderBook.depth(mi.id(), false, 5), 28, ChatFormatting.GOLD);

        if (mi.canOrder()) {
            setSlot(38, new GuiElementBuilder(Items.LIME_DYE).setName(line("Create buy order", ChatFormatting.GREEN))
                    .addLoreLine(line("Pay now, receive items as they sell.", ChatFormatting.GRAY))
                    .addLoreLine(line(expiryNote(), ChatFormatting.DARK_GRAY))
                    .setCallback(() -> startSetup(true)));
            setSlot(42, new GuiElementBuilder(Items.ORANGE_DYE).setName(line("Create sell offer", ChatFormatting.GOLD))
                    .addLoreLine(line("You have " + ItemUtil.count(getPlayer(), mi.item()) + " to sell.", ChatFormatting.GRAY))
                    .addLoreLine(line("Items are held until they sell. " + MoneyConfig.marketTaxPercent + "% tax on sales.", ChatFormatting.GRAY))
                    .setCallback(() -> startSetup(false)));
        } else {
            setSlot(40, new GuiElementBuilder(Items.BARRIER).setName(line("No player orders for this item", ChatFormatting.RED)));
        }

        setSlot(45, button(Items.ARROW, "Back", ChatFormatting.YELLOW, () -> { status = null; go(View.BROWSE); }));
        setSlot(49, ordersButton());
    }

    private static String expiryNote() {
        return MoneyConfig.marketOrderExpiryHours > 0
                ? "Unfilled orders expire after " + MoneyConfig.marketOrderExpiryHours + "h and are refunded."
                : "Orders never expire.";
    }

    private void drawLevels(List<OrderBook.Level> levels, int firstSlot, ChatFormatting color) {
        if (levels.isEmpty()) {
            setSlot(firstSlot, new GuiElementBuilder(Items.BARRIER).setName(line("No orders", ChatFormatting.GRAY)));
            return;
        }
        for (int i = 0; i < levels.size(); i++) {
            OrderBook.Level l = levels.get(i);
            setSlot(firstSlot + i, new GuiElementBuilder(Items.PAPER)
                    .setName(line(Cash.fmt(l.price()) + " each", color))
                    .addLoreLine(line(l.qty() + " item(s) in " + l.orders() + " order(s)", ChatFormatting.GRAY)));
        }
    }

    // ---- SETUP ----

    private void startSetup(boolean buy) {
        MarketItem mi = selected;
        setupBuy = buy;
        setupQty = 1;
        long top = buy ? OrderBook.bestBuy(mi.id()) : OrderBook.bestSell(mi.id());
        setupPrice = clampPrice(top == 0 ? (buy ? mi.minOrder() : mi.maxOrder()) : (buy ? top + 1 : top - 1));
        status = null;
        go(View.SETUP);
    }

    private long clampPrice(long v) {
        return Math.max(selected.minOrder(), Math.min(selected.maxOrder(), v));
    }

    private int maxQty() {
        if (setupBuy) return MoneyConfig.marketMaxAmount;
        return Math.max(1, Math.min(MoneyConfig.marketMaxAmount, ItemUtil.count(getPlayer(), selected.item())));
    }

    private int clampQty(long v) {
        return (int) Math.max(1, Math.min(maxQty(), v));
    }

    private void drawSetup() {
        MarketItem mi = selected;
        setTitle(Component.literal((setupBuy ? "Buy order: " : "Sell offer: ") + mi.plainName()));
        long total = (long) setupQty * setupPrice;

        setSlot(4, GuiElementBuilder.from(new ItemStack(mi.item())).setName(line(
                        (setupBuy ? "Buy " : "Sell ") + setupQty + "x " + mi.plainName(), ChatFormatting.GOLD))
                .addLoreLine(line("at " + Cash.fmt(setupPrice) + " each", ChatFormatting.WHITE)));

        // amount row
        int[] qtyDeltas = {-64, -16, -1, 1, 16, 64};
        int[] qtySlots = {10, 11, 12, 14, 15, 16};
        for (int i = 0; i < qtyDeltas.length; i++) {
            final int d = qtyDeltas[i];
            setSlot(qtySlots[i], step((d > 0 ? "+" : "-") + Math.abs(d), d > 0, () -> setupQty = clampQty((long) setupQty + d)));
        }
        setSlot(13, new GuiElementBuilder(Items.PAPER).setName(line("Amount: " + setupQty, ChatFormatting.YELLOW))
                .addLoreLine(line(setupBuy ? "How many you want to buy" : "You have " + ItemUtil.count(getPlayer(), mi.item()), ChatFormatting.GRAY))
                .addLoreLine(line("Click to type an amount", ChatFormatting.YELLOW))
                .setCallback(() -> typeAmount()));
        setSlot(17, button(Items.NETHER_STAR, "Max", ChatFormatting.YELLOW, () -> {
            if (setupBuy) {
                long afford = setupPrice <= 0 ? 1 : Cash.carried(getPlayer()) / setupPrice;
                setupQty = clampQty(afford);
            } else {
                setupQty = maxQty();
            }
            redraw();
        }));

        // price row
        long[] priceDeltas = {-100, -10, -1, 1, 10, 100};
        int[] priceSlots = {19, 20, 21, 23, 24, 25};
        for (int i = 0; i < priceDeltas.length; i++) {
            final long d = priceDeltas[i];
            setSlot(priceSlots[i], step((d > 0 ? "+" : "-") + Cash.fmt(Math.abs(d)), d > 0, () -> setupPrice = clampPrice(setupPrice + d)));
        }
        setSlot(22, new GuiElementBuilder(Items.GOLD_INGOT).setName(line("Price each: " + Cash.fmt(setupPrice), ChatFormatting.YELLOW))
                .addLoreLine(line("Allowed: " + Cash.fmt(mi.minOrder()) + " to " + Cash.fmt(mi.maxOrder()), ChatFormatting.GRAY))
                .addLoreLine(line("Click to type a price", ChatFormatting.YELLOW))
                .setCallback(() -> typePrice()));

        long top = setupBuy ? OrderBook.bestBuy(mi.id()) : OrderBook.bestSell(mi.id());
        setSlot(29, button(Items.LIME_STAINED_GLASS_PANE, "Top order " + (setupBuy ? "+" : "-") + "1c", ChatFormatting.GREEN, () -> {
            setupPrice = clampPrice(top == 0 ? setupPrice : (setupBuy ? top + 1 : top - 1));
            redraw();
        }));
        setSlot(31, button(Items.PAPER, "Match top order", ChatFormatting.YELLOW, () -> {
            setupPrice = clampPrice(top == 0 ? setupPrice : top);
            redraw();
        }));
        setSlot(33, new GuiElementBuilder(Items.PAPER).setName(line((setupBuy ? "Best buy order: " : "Best sell offer: ") + (top > 0 ? Cash.fmt(top) : "none"),
                ChatFormatting.WHITE)));

        // confirm
        GuiElementBuilder confirm = new GuiElementBuilder(Items.LIME_STAINED_GLASS_PANE)
                .setName(line(setupBuy ? "Confirm buy order" : "Confirm sell offer", ChatFormatting.GREEN));
        if (setupBuy) {
            confirm.addLoreLine(line("Held now: " + Cash.fmt(total), ChatFormatting.GOLD))
                    .addLoreLine(line("Cheaper sell offers fill instantly at THEIR price", ChatFormatting.GRAY))
                    .addLoreLine(line("and the difference is refunded to you.", ChatFormatting.GRAY));
        } else {
            long tax = (long) Math.floor(total * MoneyConfig.marketTaxPercent / 100.0);
            confirm.addLoreLine(line("If it all sells: " + Cash.fmt(total), ChatFormatting.GOLD))
                    .addLoreLine(line("Tax (" + MoneyConfig.marketTaxPercent + "%): -" + Cash.fmt(tax), ChatFormatting.RED))
                    .addLoreLine(line("You receive: " + Cash.fmt(total - tax), ChatFormatting.GREEN))
                    .addLoreLine(line("The items are taken from your inventory now.", ChatFormatting.GRAY));
        }
        if (status != null) confirm.addLoreLine(line(status, statusOk ? ChatFormatting.GREEN : ChatFormatting.RED));
        confirm.setCallback(() -> confirmOrder());
        setSlot(40, confirm);

        setSlot(45, button(Items.ARROW, "Back", ChatFormatting.YELLOW, () -> { status = null; go(View.ITEM); }));
    }

    private void typeAmount() {
        ServerPlayer p = getPlayer();
        int max = maxQty();
        new NumberInputGui(p, "Amount: " + selected.plainName(), String.valueOf(setupQty),
                List.of("1 to " + max, "Examples: 64, 2s (2 stacks), 1k (1000)"),
                text -> NumberInputGui.parseAmount(text, max),
                v -> {
                    ShopGUI next = new ShopGUI(p, this);
                    next.setupQty = (int) (long) v;
                    next.redraw();
                    next.open();
                }).open();
    }

    private void typePrice() {
        ServerPlayer p = getPlayer();
        MarketItem mi = selected;
        new NumberInputGui(p, "Price each: " + mi.plainName(), Cash.fmt(setupPrice).substring(1),
                List.of("Allowed: " + Cash.fmt(mi.minOrder()) + " to " + Cash.fmt(mi.maxOrder()),
                        "Examples: 1.25 or $1.25 (dollars), 75c (cents)"),
                text -> NumberInputGui.parsePrice(text, mi.minOrder(), mi.maxOrder()),
                v -> {
                    ShopGUI next = new ShopGUI(p, this);
                    next.setupPrice = v;
                    next.redraw();
                    next.open();
                }).open();
    }

    private GuiElementBuilder step(String label, boolean plus, Runnable action) {
        return new GuiElementBuilder(plus ? Items.LIME_STAINED_GLASS_PANE : Items.RED_STAINED_GLASS_PANE)
                .setName(line(label, plus ? ChatFormatting.GREEN : ChatFormatting.RED))
                .setCallback(() -> {
                    action.run();
                    Cash.play(getPlayer(), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.2f, plus ? 1.6f : 1.2f);
                    redraw();
                });
    }

    private void confirmOrder() {
        ServerPlayer p = getPlayer();
        MarketResult r = setupBuy
                ? OrderBook.placeBuy(p, selected, setupQty, setupPrice)
                : OrderBook.placeSell(p, selected, setupQty, setupPrice);
        status = r.message();
        statusOk = r.ok();
        p.displayClientMessage(Component.literal(r.message()).withStyle(r.ok() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
        Cash.play(p, r.ok() ? SoundEvents.ITEM_PICKUP : SoundEvents.VILLAGER_NO, 0.6f, r.ok() ? 1.2f : 1.0f);
        if (r.ok()) go(View.ITEM);
        else redraw();
    }

    // ---- ORDERS ----

    private void drawOrders() {
        ServerPlayer p = getPlayer();
        setTitle(Component.literal("Your shop orders"));
        List<OrderBook.Order> orders = OrderBook.mine(p.getUUID());
        setSlot(4, header(Items.CHEST, "Your orders (" + orders.size() + "/" + MoneyConfig.marketMaxOrders + ")",
                "Click an order to claim what it earned.",
                "Shift-click to cancel the unfilled part."));

        if (orders.isEmpty()) {
            setSlot(22, new GuiElementBuilder(Items.BARRIER).setName(line("You have no orders", ChatFormatting.GRAY)));
        }
        for (int i = 0; i < orders.size() && i < PER_PAGE; i++) {
            final long id = orders.get(i).id;
            setSlot(9 + i, orderCell(orders.get(i), id));
        }

        setSlot(6, button(Items.HOPPER, "Claim everything", ChatFormatting.GREEN, () -> {
            if (!DebugToggles.check(p, DebugToggles.Feature.CLAIMS)) return;
            int n = OrderBook.claimAll(p);
            status = n > 0 ? "Claimed from " + n + " order(s)." : "Nothing to claim.";
            statusOk = n > 0;
            redraw();
        }));
        setSlot(45, button(Items.ARROW, "Back", ChatFormatting.YELLOW, () -> { status = null; go(View.BROWSE); }));
    }

    private GuiElementBuilder orderCell(OrderBook.Order o, long id) {
        Item item = OrderBook.itemOf(o.item);
        GuiElementBuilder b = GuiElementBuilder.from(new ItemStack(item == Items.AIR ? Items.BARRIER : item));
        String name = new ItemStack(item).getHoverName().getString();
        b.setName(line((o.buy ? "BUY " : "SELL ") + name, o.buy ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        b.addLoreLine(line(Cash.fmt(o.price) + " each", ChatFormatting.WHITE));
        b.addLoreLine(line("Filled " + o.filled + "/" + o.amount, ChatFormatting.GRAY));
        if (o.itemsToClaim > 0) b.addLoreLine(line("To claim: " + o.itemsToClaim + " item(s)", ChatFormatting.GREEN));
        if (o.centsToClaim > 0) b.addLoreLine(line("To claim: " + Cash.fmt(o.centsToClaim), ChatFormatting.GREEN));
        String expires = OrderBook.expiresIn(o);
        if (!expires.isEmpty()) b.addLoreLine(line(expires + " (unfilled part is returned)", ChatFormatting.DARK_GRAY));
        if (o.expired) b.addLoreLine(line("Closed: claim to get the rest back", ChatFormatting.GRAY));
        if (o.remaining() > 0) b.addLoreLine(line("Shift-click: cancel the unfilled " + o.remaining(), ChatFormatting.RED));
        if (o.hasClaim()) {
            b.addLoreLine(line("Click: claim", ChatFormatting.YELLOW));
            b.glow();
        }
        b.setCallback(click -> {
            if (!DebugToggles.check(getPlayer(), DebugToggles.Feature.CLAIMS)) return;
            OrderBook.Order fresh = OrderBook.find(id); // it may have been removed since this was drawn
            if (fresh != null) {
                MarketResult r = click.shift ? OrderBook.cancel(getPlayer(), fresh) : OrderBook.claim(getPlayer(), fresh);
                status = r.message();
                statusOk = r.ok();
                Cash.play(getPlayer(), r.ok() ? SoundEvents.ITEM_PICKUP : SoundEvents.VILLAGER_NO, 0.6f, r.ok() ? 1.2f : 1.0f);
            }
            redraw();
        });
        return b;
    }
}