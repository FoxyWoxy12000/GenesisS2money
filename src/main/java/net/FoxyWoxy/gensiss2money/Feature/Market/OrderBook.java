package net.FoxyWoxy.gensiss2money.Feature.Market;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.FoxyWoxy.gensiss2money.Core.WorldStorage;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Player-to-player order book, modelled on the Hypixel SkyBlock OrderBook.
 *
 *  BUY ORDER  - "I want N of X at P each". The money (N x P) is held until it fills or you cancel.
 *  SELL OFFER - "I'm selling N of X at P each". The items are held until they sell or you cancel.
 *
 * Orders match by price, then by age. A new order that crosses the book fills straight away at the price of the
 * order that was already waiting (so a buyer who bids high still pays the seller's lower ask).
 * Fills are never delivered automatically: they wait on the order until the owner claims them, so it works
 * while the owner is offline or has a full inventory. Prices are whole cents and must sit between what the void pays
 * and what the void charges (see MarketItem), so the void is always the worst deal.
 *
 * Saved after every change, to <world>/genesiss2money/orders.json (see WorldStorage).
 * Unfilled orders expire after market_order_expiry_hours: the unfilled part is returned to the owner's claim queue (never destroyed).
 */
public final class OrderBook {
    private OrderBook() {}

    public static final class Order {
        public long id;
        public String owner = "";      // uuid
        public String ownerName = "";
        public String item = "";       // item id, e.g. minecraft:iron_ingot
        public boolean buy;            // true = buy order, false = sell offer
        public long price;             // cents per item
        public int amount;             // how many in total
        public int filled;             // how many have traded
        public int itemsToClaim;       // buy order: items bought. sell offer: items returned by a cancel.
        public long centsToClaim;      // sell offer: proceeds after tax. buy order: refunds (price improvement / cancel)
        public long gross;             // sell offer: total value traded so far (tax is worked out on this)
        public long taxPaid;           // sell offer: tax taken so far
        public long created;           // when it was placed (epoch millis), expiry counts from here
        public boolean expired;        // cancelled by the timer or an admin; leftovers are handed over when the owner next claims or joins

        public int remaining() { return amount - filled; }
        public boolean done() { return remaining() <= 0 && itemsToClaim <= 0 && centsToClaim <= 0; }
        public boolean hasClaim() { return itemsToClaim > 0 || centsToClaim > 0; }
    }

    private static final class Data {
        long nextId = 1;
        List<Order> orders = new ArrayList<>();
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data = new Data();

    // ---------------- setup / saving ----------------

    /** Called when a world starts (see WorldStorage). */
    public static void load() {
        data = new Data();
        Path file = WorldStorage.ordersFile();
        try {
            if (file != null && Files.exists(file)) {
                Data d = GSON.fromJson(Files.readString(file), Data.class);
                if (d != null && d.orders != null) data = d;
            }
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
        long now = System.currentTimeMillis();
        for (Order o : data.orders) if (o.created == 0) o.created = now; // orders from before expiry existed
    }

    /** Called when the world stops. */
    public static void unload() {
        data = new Data();
    }

    public static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.getPlayer();
            for (Order o : mine(p.getUUID())) {
                if (o.expired && o.hasClaim()) claim(p, o); // expired orders hand their refund over on login
            }
            int waiting = pendingClaims(p.getUUID());
            if (waiting > 0) {
                p.displayClientMessage(Component.literal("Shop: " + waiting
                                + " order(s) have items or money waiting. Use /shop to claim.")
                        .withStyle(ChatFormatting.GOLD), false);
            }
        });

        ServerTickEvents.END_SERVER_TICK.register(new ServerTickEvents.EndTick() {
            private int ticks = 0;

            @Override
            public void onEndTick(MinecraftServer server) {
                if (++ticks % 1200 == 20 && DebugToggles.isOn(DebugToggles.Feature.ORDER_EXPIRY)) sweepExpired(server); // about once a minute
            }
        });
    }

    private static void save() {
        WorldStorage.write(WorldStorage.ordersFile(), GSON.toJson(data));
    }

    // ---------------- expiry / admin ----------------

    /** Returns the unfilled part of an order to its owner's claim queue and closes the order. */
    private static void refundUnfilled(Order o) {
        int rest = o.remaining();
        if (rest <= 0) return;
        if (o.buy) o.centsToClaim += (long) rest * o.price;
        else o.itemsToClaim += rest;
        o.amount = o.filled;
    }

    private static ServerPlayer online(MinecraftServer server, Order o) {
        if (server == null) return null;
        return server.getPlayerList().getPlayer(UUID.fromString(o.owner));
    }

    /** Cancels every unfilled order older than market_order_expiry_hours. Returns how many expired. */
    public static int sweepExpired(MinecraftServer server) {
        long hours = MoneyConfig.marketOrderExpiryHours;
        if (hours <= 0) return 0;
        long limit = hours * 3_600_000L;
        long now = System.currentTimeMillis();
        int n = 0;
        for (Order o : new ArrayList<>(data.orders)) {
            if (o.expired || o.remaining() <= 0 || now - o.created < limit) continue;
            closeEarly(server, o, "expired");
            n++;
        }
        if (n > 0) save();
        return n;
    }

    /** Debug: closes any order by id, even if its owner is offline. The refund waits for the owner. */
    public static boolean adminCancel(MinecraftServer server, long id) {
        Order o = find(id);
        if (o == null) return false;
        closeEarly(server, o, "was cancelled by an admin");
        save();
        return true;
    }

    private static void closeEarly(MinecraftServer server, Order o, String why) {
        refundUnfilled(o);
        o.expired = true;
        ServerPlayer owner = online(server, o);
        if (owner != null) {
            owner.displayClientMessage(Component.literal("Shop: your order for "
                    + new ItemStack(itemOf(o.item)).getHoverName().getString() + " " + why
                    + ". What was left has been returned.").withStyle(ChatFormatting.GOLD), false);
            claim(owner, o);
        }
    }

    /** "Expires in 2d 5h", or "" if this order doesn't expire. */
    public static String expiresIn(Order o) {
        if (MoneyConfig.marketOrderExpiryHours <= 0 || o.expired || o.remaining() <= 0) return "";
        long left = o.created + MoneyConfig.marketOrderExpiryHours * 3_600_000L - System.currentTimeMillis();
        if (left <= 0) return "Expires any moment now";
        long mins = left / 60_000L;
        long d = mins / 1440, h = (mins % 1440) / 60, m = mins % 60;
        if (d > 0) return "Expires in " + d + "d " + h + "h";
        if (h > 0) return "Expires in " + h + "h " + m + "m";
        return "Expires in " + m + "m";
    }

    /** Debug: merges orders from a legacy (config folder) file into this world. Ids are reassigned. Returns how many were added. */
    public static int importLegacy(Path legacy) throws IOException {
        Data old = GSON.fromJson(Files.readString(legacy), Data.class);
        if (old == null || old.orders == null) return 0;
        long now = System.currentTimeMillis();
        for (Order o : old.orders) {
            o.id = data.nextId++;
            if (o.created == 0) o.created = now;
            data.orders.add(o);
        }
        save();
        return old.orders.size();
    }

    /** Money tied up in this player's orders: held by buy orders + waiting to be claimed. */
    public static long heldCents(UUID owner) {
        String id = owner.toString();
        long total = 0;
        for (Order o : data.orders) {
            if (!o.owner.equals(id)) continue;
            if (o.buy) total += (long) o.remaining() * o.price;
            total += o.centsToClaim;
        }
        return total;
    }

    // ---------------- reading ----------------

    public static List<Order> mine(UUID owner) {
        String id = owner.toString();
        List<Order> out = new ArrayList<>();
        for (Order o : data.orders) if (o.owner.equals(id)) out.add(o);
        out.sort(Comparator.comparingLong(o -> o.id));
        return out;
    }

    /** Every order, oldest first (debug). */
    public static List<Order> all() {
        List<Order> out = new ArrayList<>(data.orders);
        out.sort(Comparator.comparingLong(o -> o.id));
        return out;
    }

    public static int pendingClaims(UUID owner) {
        int n = 0;
        for (Order o : mine(owner)) if (o.hasClaim()) n++;
        return n;
    }

    /** Highest price a buyer is waiting to pay, or 0 if there are no buy orders. */
    public static long bestBuy(String item) {
        long best = 0;
        for (Order o : data.orders) if (o.buy && o.remaining() > 0 && o.item.equals(item)) best = Math.max(best, o.price);
        return best;
    }

    /** Lowest price a seller is asking, or 0 if there are no sell offers. */
    public static long bestSell(String item) {
        long best = 0;
        for (Order o : data.orders) {
            if (!o.buy && o.remaining() > 0 && o.item.equals(item) && (best == 0 || o.price < best)) best = o.price;
        }
        return best;
    }

    public record Level(long price, int qty, int orders) {}

    /** The book for one side, one row per price: buy orders highest first, sell offers lowest first. */
    public static List<Level> depth(String item, boolean buy, int limit) {
        Map<Long, int[]> rows = new TreeMap<>(buy ? Comparator.<Long>reverseOrder() : Comparator.<Long>naturalOrder());
        for (Order o : data.orders) {
            if (o.buy != buy || o.remaining() <= 0 || !o.item.equals(item)) continue;
            int[] a = rows.computeIfAbsent(o.price, k -> new int[2]);
            a[0] += o.remaining();
            a[1]++;
        }
        List<Level> out = new ArrayList<>();
        for (Map.Entry<Long, int[]> e : rows.entrySet()) {
            if (out.size() >= limit) break;
            out.add(new Level(e.getKey(), e.getValue()[0], e.getValue()[1]));
        }
        return out;
    }

    public record Stats(int orders, long escrowCents, long unclaimedCents, long unclaimedItems) {}

    public static Stats stats() {
        long escrow = 0, cents = 0, items = 0;
        for (Order o : data.orders) {
            if (o.buy) escrow += (long) o.remaining() * o.price;
            cents += o.centsToClaim;
            items += o.itemsToClaim;
        }
        return new Stats(data.orders.size(), escrow, cents, items);
    }

    // ---------------- placing orders ----------------

    private static String validate(ServerPlayer p, MarketItem mi, int qty, long price) {
        if (!mi.canOrder()) return "There's no room for player prices on this item.";
        if (qty < 1) return "Amount must be at least 1.";
        if (qty > MoneyConfig.marketMaxAmount) return "Most you can put in one order is " + MoneyConfig.marketMaxAmount + ".";
        if (price < mi.minOrder() || price > mi.maxOrder()) {
            return "Price must be between " + Cash.fmt(mi.minOrder()) + " and " + Cash.fmt(mi.maxOrder()) + ".";
        }
        if (mine(p.getUUID()).size() >= MoneyConfig.marketMaxOrders) {
            return "You already have " + MoneyConfig.marketMaxOrders + " orders. Claim or cancel one first.";
        }
        return null;
    }

    private static Order create(ServerPlayer p, MarketItem mi, boolean buy, long price, int qty) {
        Order o = new Order();
        o.id = data.nextId++;
        o.owner = p.getUUID().toString();
        o.ownerName = p.getName().getString();
        o.item = mi.id();
        o.buy = buy;
        o.price = price;
        o.amount = qty;
        o.created = System.currentTimeMillis();
        return o;
    }

    public static MarketResult placeBuy(ServerPlayer p, MarketItem mi, int qty, long price) {
        for (DebugToggles.Feature f : List.of(DebugToggles.Feature.SHOP, DebugToggles.Feature.ORDERS)) {
            if (!DebugToggles.allowed(p, f)) return MarketResult.fail(DebugToggles.disabledText(f));
        }
        String error = validate(p, mi, qty, price);
        if (error != null) return MarketResult.fail(error);

        long escrow = (long) qty * price;
        if (!Cash.charge(p, escrow)) return MarketResult.fail("You need " + Cash.fmt(escrow) + " for this order.");

        Order o = create(p, mi, true, price, qty);
        MinecraftServer server = p.level().getServer();

        // cheapest sell offers first, oldest first; fills at THEIR price
        List<Order> offers = new ArrayList<>();
        for (Order s : data.orders) {
            if (!s.buy && s.remaining() > 0 && s.item.equals(mi.id()) && s.price <= price) offers.add(s);
        }
        offers.sort(Comparator.<Order>comparingLong(s -> s.price).thenComparingLong(s -> s.id));

        int left = qty;
        for (Order s : offers) {
            if (left <= 0) break;
            int q = Math.min(left, s.remaining());
            fillSeller(s, q);
            tell(server, s, q);
            o.filled += q;
            o.itemsToClaim += q;
            o.centsToClaim += (long) q * (price - s.price); // price improvement comes back to the buyer
            left -= q;
        }

        data.orders.add(o);
        int instant = o.filled;
        claim(p, o);
        save();
        return MarketResult.ok("Buy order placed: " + qty + "x " + mi.plainName() + " at " + Cash.fmt(price) + " each"
                + (instant > 0 ? " (" + instant + " filled right away)" : "") + ".");
    }

    public static MarketResult placeSell(ServerPlayer p, MarketItem mi, int qty, long price) {
        for (DebugToggles.Feature f : List.of(DebugToggles.Feature.SHOP, DebugToggles.Feature.ORDERS)) {
            if (!DebugToggles.allowed(p, f)) return MarketResult.fail(DebugToggles.disabledText(f));
        }
        String error = validate(p, mi, qty, price);
        if (error != null) return MarketResult.fail(error);
        if (ItemUtil.count(p, mi.item()) < qty) {
            return MarketResult.fail("You only have " + ItemUtil.count(p, mi.item()) + " " + mi.plainName() + ".");
        }

        ItemUtil.remove(p, mi.item(), qty); // the items are held by the order from now on
        Order o = create(p, mi, false, price, qty);
        MinecraftServer server = p.level().getServer();

        // highest buy orders first, oldest first; fills at THEIR price
        List<Order> bids = new ArrayList<>();
        for (Order b : data.orders) {
            if (b.buy && b.remaining() > 0 && b.item.equals(mi.id()) && b.price >= price) bids.add(b);
        }
        bids.sort(Comparator.<Order>comparingLong(b -> -b.price).thenComparingLong(b -> b.id));

        int left = qty;
        for (Order b : bids) {
            if (left <= 0) break;
            int q = Math.min(left, b.remaining());
            b.filled += q;
            b.itemsToClaim += q; // their money was already held; the items go to them
            tell(server, b, q);
            o.filled += q;
            o.gross += (long) q * b.price;
            left -= q;
        }
        if (o.gross > 0) { // tax once on everything traded now
            long tax = taxOn(o.gross);
            o.taxPaid = tax;
            o.centsToClaim += o.gross - tax;
        }

        data.orders.add(o);
        int instant = o.filled;
        claim(p, o);
        save();
        return MarketResult.ok("Sell offer placed: " + qty + "x " + mi.plainName() + " at " + Cash.fmt(price) + " each"
                + (instant > 0 ? " (" + instant + " sold right away)" : "") + ".");
    }

    private static long taxOn(long gross) {
        return (long) Math.floor(gross * MoneyConfig.marketTaxPercent / 100.0);
    }

    /** A waiting sell offer just sold q items at its own price. Tax is on the running total, so many tiny fills can't dodge it. */
    private static void fillSeller(Order s, int q) {
        s.filled += q;
        long g = (long) q * s.price;
        s.gross += g;
        long taxTotal = taxOn(s.gross);
        long tax = taxTotal - s.taxPaid;
        s.taxPaid = taxTotal;
        s.centsToClaim += g - tax;
    }

    private static void tell(MinecraftServer server, Order o, int q) {
        if (server == null) return;
        ServerPlayer owner = server.getPlayerList().getPlayer(UUID.fromString(o.owner));
        if (owner == null) return;
        Item item = itemOf(o.item);
        owner.displayClientMessage(Component.literal("Shop: " + q + "x " + new ItemStack(item).getHoverName().getString()
                        + " " + (o.buy ? "bought" : "sold") + " at " + Cash.fmt(o.price) + " (/shop to claim)")
                .withStyle(ChatFormatting.GOLD), false);
    }

    public static Item itemOf(String id) {
        Identifier ident = Identifier.tryParse(id);
        if (ident == null) return Items.AIR;
        return BuiltInRegistries.ITEM.getOptional(ident).orElse(Items.AIR);
    }

    // ---------------- claiming / cancelling ----------------

    /** Hands over what's waiting on this order (as many items as fit) and removes the order once nothing is left. */
    public static MarketResult claim(ServerPlayer p, Order o) {
        if (!o.owner.equals(p.getUUID().toString())) return MarketResult.fail("That isn't your order.");
        Item item = itemOf(o.item);
        int gaveItems = 0;
        long gaveCents = 0;

        if (o.itemsToClaim > 0 && item != Items.AIR) {
            int give = Math.min(o.itemsToClaim, ItemUtil.roomFor(p, item));
            if (give > 0) {
                ItemUtil.give(p, item, give);
                o.itemsToClaim -= give;
                gaveItems = give;
            }
        }
        if (o.centsToClaim > 0) {
            gaveCents = o.centsToClaim;
            o.centsToClaim = 0;
            Cash.payout(p, gaveCents);
        }
        if (o.done()) data.orders.remove(o);
        save();

        if (gaveItems == 0 && gaveCents == 0) {
            return MarketResult.fail(o.itemsToClaim > 0 ? "Your inventory is full." : "Nothing to claim yet.");
        }
        StringBuilder sb = new StringBuilder("Claimed");
        if (gaveItems > 0) sb.append(' ').append(gaveItems).append(" item(s)");
        if (gaveItems > 0 && gaveCents > 0) sb.append(" and");
        if (gaveCents > 0) sb.append(' ').append(Cash.fmt(gaveCents));
        if (o.itemsToClaim > 0) sb.append(" (").append(o.itemsToClaim).append(" more don't fit, make room and claim again)");
        return MarketResult.ok(sb.append('.').toString());
    }

    /** Claims every order of this player. Returns how many orders gave something. */
    public static int claimAll(ServerPlayer p) {
        int n = 0;
        for (Order o : mine(p.getUUID())) {
            if (o.hasClaim() && claim(p, o).ok()) n++;
        }
        return n;
    }

    /** Stops the rest of the order and hands back the unfilled part (money for a buy order, items for a sell offer). */
    public static MarketResult cancel(ServerPlayer p, Order o) {
        if (!o.owner.equals(p.getUUID().toString())) return MarketResult.fail("That isn't your order.");
        refundUnfilled(o);
        MarketResult r = claim(p, o);
        save();
        return r.ok() ? MarketResult.ok("Order cancelled. " + r.message()) : MarketResult.ok("Order cancelled. Claim your refund from the order list.");
    }

    /** Debug: cancels all of a player's orders. Refunds wait on the orders until claimed. */
    public static int cancelAll(ServerPlayer p) {
        int n = 0;
        for (Order o : mine(p.getUUID())) {
            cancel(p, o);
            n++;
        }
        return n;
    }

    /** Looks an order up again by id (the GUI keeps ids, not objects, because orders get removed). */
    public static Order find(long id) {
        for (Order o : data.orders) if (o.id == id) return o;
        return null;
    }
}