package net.FoxyWoxy.gensiss2money.Core.Commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Balance;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.FoxyWoxy.gensiss2money.Core.WorldStorage;
import net.FoxyWoxy.gensiss2money.Feature.GUI.AdvancementGUI;

import net.FoxyWoxy.gensiss2money.Feature.GUI.ShopGUI;
import net.FoxyWoxy.gensiss2money.Feature.GUI.VoidMarketGUI;
import net.FoxyWoxy.gensiss2money.Feature.Market.OrderBook;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketCatalog;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketItem;
import net.FoxyWoxy.gensiss2money.Feature.GUI.DailyLoginGUI;
import net.FoxyWoxy.gensiss2money.Feature.GUI.LeaderboardGUI;
import net.FoxyWoxy.gensiss2money.Feature.GUI.MoneyConvertGUI;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.AdvancementRewards;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.DailyData;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.Leaderboard;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.MoneyRewards;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.UUID;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Everything under /genesis debug money (op only). <players> = any player selector (@s, @a, a name...)
 *
 *  balance get <players> | list | add <players> <cents> | set <players> <cents>
 *          | transfer <from> <to> <cents> | payout <players>
 *  money worth <players> | clear <players> | deposit <players> | giveall [players] [amount]
 *        | textures [game|accurate]                          (that's /genesis debug money money ...)
 *  pay <players> <cents>
 *  inventory fill <players> | unfill <players>
 *  daily info <players> | set <players> <day> | claim <players> | reset <players> | preview [weeks]
 *  advancements recheck <players> | recount <players> | total | price <id>
 *  leaderboard top <earned|advancements|streak> | set <stat> <players> <value> | reset <players>
 *  market stats | supply | networth [top] | prices | book <item> | orders <players> | all | cancel <players>
 *         | remove <orderId> | expire | catalog reset | reload
 *  storage status | migrate
 *  gui <daily|advancements|leaderboard|wallet|atm|sell|buy|shop> <players>
 *  config show | reload
 *  (status, toggle, block, set, player, selftest and test are in DebugExtras)
 */
public final class DebugCommands {
    private DebugCommands() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("genesis")
                        .then(Commands.literal("debug")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(Commands.literal("money")
                                        .then(balanceTree())
                                        .then(moneyTree())
                                        .then(payTree())
                                        .then(inventoryTree())
                                        .then(dailyTree())
                                        .then(advancementTree())
                                        .then(leaderboardTree())
                                        .then(marketTree())
                                        .then(storageTree())
                                        .then(guiTree())
                                        .then(configTree())
                                        .then(DebugExtras.statusTree())
                                        .then(DebugExtras.toggleTree())
                                        .then(DebugExtras.blockTree(true))
                                        .then(DebugExtras.blockTree(false))
                                        .then(DebugExtras.blockedTree())
                                        .then(DebugExtras.setTree())
                                        .then(DebugExtras.playerTree())
                                        .then(DebugExtras.selfTestTree())
                                        .then(DebugExtras.testTree())))));
    }

    // ================= balance =================

    private static LiteralArgumentBuilder<CommandSourceStack> balanceTree() {
        return Commands.literal("balance")
                .then(Commands.literal("get")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                                        say(ctx.getSource(), p.getName().getString() + ": " + Cash.fmt(Balance.get(p)));
                                    }
                                    return 1;
                                })))
                // everyone we know about, richest first (offline players = as of when they left)
                .then(Commands.literal("list").executes(ctx -> balanceList(ctx.getSource())))
                .then(Commands.literal("add") // negative takes money away (never below $0)
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("cents", LongArgumentType.longArg())
                                        .executes(ctx -> {
                                            long cents = LongArgumentType.getLong(ctx, "cents");
                                            String sign = cents < 0 ? "-" : "+";
                                            return run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                                    p -> Balance.add(p, Math.max(cents, -Balance.get(p))),
                                                    "Balance " + sign + Cash.fmt(Math.abs(cents)));
                                        }))))
                .then(Commands.literal("set")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("cents", LongArgumentType.longArg(0))
                                        .executes(ctx -> {
                                            long cents = LongArgumentType.getLong(ctx, "cents");
                                            return run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                                    p -> Balance.add(p, cents - Balance.get(p)),
                                                    "Balance set to " + Cash.fmt(cents));
                                        }))))
                .then(Commands.literal("transfer")
                        .then(Commands.argument("from", EntityArgument.player())
                                .then(Commands.argument("to", EntityArgument.player())
                                        .then(Commands.argument("cents", LongArgumentType.longArg(1))
                                                .executes(ctx -> {
                                                    ServerPlayer from = EntityArgument.getPlayer(ctx, "from");
                                                    ServerPlayer to = EntityArgument.getPlayer(ctx, "to");
                                                    long cents = LongArgumentType.getLong(ctx, "cents");
                                                    if (Balance.get(from) < cents) {
                                                        ctx.getSource().sendFailure(Component.literal(
                                                                from.getName().getString() + " only has " + Cash.fmt(Balance.get(from))));
                                                        return 0;
                                                    }
                                                    Balance.add(from, -cents);
                                                    Balance.add(to, cents);
                                                    say(ctx.getSource(), "Moved " + Cash.fmt(cents) + " from "
                                                            + from.getName().getString() + " to " + to.getName().getString());
                                                    return 1;
                                                })))))
                // turns the balance into items right now, like closing the wallet with keep_balance off
                .then(Commands.literal("payout")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), p -> {
                                    long total = Balance.get(p);
                                    Balance.add(p, -total);
                                    Cash.pay(p, total);
                                }, "Paid balance out as items"))));
    }

    private static int balanceList(CommandSourceStack source) {
        List<Leaderboard.Known> known = Leaderboard.knownBalances(source.getServer());
        long total = 0, held = 0;
        for (Leaderboard.Known k : known) {
            total += k.balance();
            held += heldOf(k.uuid());
        }

        int rank = 0;
        for (Leaderboard.Known k : known) {
            if (++rank > 25) break; // keep chat readable
            long h = heldOf(k.uuid());
            say(source, rank + ". " + k.name() + ": " + Cash.fmt(k.balance())
                    + (h > 0 ? " (+" + Cash.fmt(h) + " in shop orders)" : "") + (k.online() ? "" : " (offline)"));
        }
        say(source, "Total in balances: " + Cash.fmt(total) + " + " + Cash.fmt(held) + " held in shop orders, across "
                + known.size() + " player(s)");
        return known.size();
    }

    /** Money tied up in a player's shop orders (held by buy orders + waiting to be claimed). */
    private static long heldOf(String uuid) {
        try {
            return OrderBook.heldCents(UUID.fromString(uuid));
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    // ================= money items =================

    private static LiteralArgumentBuilder<CommandSourceStack> moneyTree() {
        return Commands.literal("money")
                .then(MoneyCommand.giveAllTree())
                .then(MoneyCommand.texturesTree())
                // balance + the money items they're carrying
                .then(Commands.literal("worth")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                                        long items = itemsValue(p);
                                        long bal = Balance.get(p);
                                        say(ctx.getSource(), p.getName().getString() + ": " + Cash.fmt(items) + " in items + "
                                                + Cash.fmt(bal) + " balance = " + Cash.fmt(items + bal));
                                    }
                                    return 1;
                                })))
                // deletes every money item from the inventory
                .then(Commands.literal("clear")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                        p -> takeItems(p), "Removed all money items"))))
                // moves every money item in the inventory into the balance
                .then(Commands.literal("deposit")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                        p -> Balance.add(p, takeItems(p)), "Deposited all money items"))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> payTree() {
        return Commands.literal("pay")
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.argument("cents", LongArgumentType.longArg(1, 100_000_000L))
                                .executes(ctx -> {
                                    long cents = LongArgumentType.getLong(ctx, "cents");
                                    return run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                            p -> Cash.pay(p, cents), "Paid " + Cash.fmt(cents));
                                })));
    }

    // ================= inventory (for testing the full-inventory setting) =================

    private static LiteralArgumentBuilder<CommandSourceStack> inventoryTree() {
        return Commands.literal("inventory")
                .then(Commands.literal("fill") // every empty main slot gets 64 dirt
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), p -> {
                                    var inv = p.getInventory();
                                    for (int i = 0; i < 36; i++) {
                                        if (inv.getItem(i).isEmpty()) inv.setItem(i, new ItemStack(Items.DIRT, 64));
                                    }
                                }, "Filled empty slots with dirt"))))
                .then(Commands.literal("unfill") // removes the dirt again
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"), p -> {
                                    var inv = p.getInventory();
                                    for (int i = 0; i < 36; i++) {
                                        if (inv.getItem(i).is(Items.DIRT)) inv.setItem(i, ItemStack.EMPTY);
                                    }
                                }, "Removed dirt"))));
    }

    private static long stackValue(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        for (Money m : Money.values()) {
            if (stack.is(ModItems.MONEY.get(m))) return (long) m.cents * stack.getCount();
        }
        return 0;
    }

    private static long itemsValue(ServerPlayer p) {
        long total = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) total += stackValue(inv.getItem(i));
        return total;
    }

    /** Removes every money item from the inventory and returns what they were worth. */
    private static long takeItems(ServerPlayer p) {
        long total = 0;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            long v = stackValue(inv.getItem(i));
            if (v > 0) {
                total += v;
                inv.setItem(i, ItemStack.EMPTY);
            }
        }
        return total;
    }

    // ================= daily =================

    private static LiteralArgumentBuilder<CommandSourceStack> dailyTree() {
        return Commands.literal("daily")
                .then(Commands.literal("info")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                                        DailyData d = MoneyRewards.data(p);
                                        int day = MoneyRewards.currentStreak(p);
                                        say(ctx.getSource(), p.getName().getString()
                                                + ": last claim " + (d.lastClaim().isEmpty() ? "never" : d.lastClaim())
                                                + ", saved streak " + d.streak()
                                                + ", claimed today: " + MoneyRewards.claimedToday(p)
                                                + ", today is day " + day + " (" + Cash.fmt(MoneyRewards.dailyCents(day)) + ")");
                                    }
                                    return 1;
                                })))
                // makes your NEXT claim be streak day <day> (and un-claims today)
                .then(Commands.literal("set")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("day", IntegerArgumentType.integer(1, 1000))
                                        .executes(ctx -> {
                                            int day = IntegerArgumentType.getInteger(ctx, "day");
                                            return run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                                    p -> MoneyRewards.debugSetNextDay(p, day),
                                                    "Next daily is streak day " + day + " (use /daily to claim)");
                                        }))))
                .then(Commands.literal("claim")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    int paid = 0;
                                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                                        if (MoneyRewards.claim(p)) paid++;
                                    }
                                    say(ctx.getSource(), "Claimed for " + paid + " player(s), the rest already claimed today or have daily off");
                                    return paid;
                                })))
                .then(Commands.literal("reset")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                        MoneyRewards::debugClear, "Daily streak wiped"))))
                // prints the reward table so you can tune the formula without waiting weeks
                .then(Commands.literal("preview")
                        .executes(ctx -> preview(ctx.getSource(), 4))
                        .then(Commands.argument("weeks", IntegerArgumentType.integer(1, 52))
                                .executes(ctx -> preview(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "weeks")))));
    }

    private static int preview(CommandSourceStack source, int weeks) {
        for (int w = 0; w < weeks; w++) {
            StringBuilder line = new StringBuilder("Week " + (w + 1) + ":");
            for (int d = 1; d <= 7; d++) {
                int day = w * 7 + d;
                line.append(' ').append(Cash.fmt(MoneyRewards.dailyCents(day)));
                if (MoneyRewards.isBonusDay(day)) line.append('*');
            }
            say(source, line.toString());
        }
        say(source, "* = day 7 bonus");
        return weeks;
    }

    // ================= advancements =================

    private static LiteralArgumentBuilder<CommandSourceStack> advancementTree() {
        return Commands.literal("advancements")
                // checks the leaderboard's credit against real progress and takes back revoked ones
                .then(Commands.literal("recheck")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                                        int removed = Leaderboard.syncAdvancements(p);
                                        say(ctx.getSource(), p.getName().getString() + ": took back " + removed
                                                + ", now " + Leaderboard.summary(p));
                                    }
                                    return 1;
                                })))
                // rebuilds the advancement part of the stats from scratch
                .then(Commands.literal("recount")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                                        Leaderboard.recount(p);
                                        say(ctx.getSource(), p.getName().getString() + ": recounted, now " + Leaderboard.summary(p));
                                    }
                                    return 1;
                                })))
                // what ALL advancements pay together (handy for balancing)
                .then(Commands.literal("total")
                        .executes(ctx -> {
                            long total = 0;
                            int count = 0;
                            for (AdvancementHolder h : ctx.getSource().getServer().getAdvancements().getAllAdvancements()) {
                                int c = AdvancementRewards.centsFor(h);
                                if (c > 0) {
                                    total += c;
                                    count++;
                                }
                            }
                            say(ctx.getSource(), count + " advancements pay " + Cash.fmt(total) + " in total");
                            return count;
                        }))
                .then(Commands.literal("price")
                        .then(Commands.argument("id", StringArgumentType.greedyString())
                                .executes(ctx -> {
                                    String text = StringArgumentType.getString(ctx, "id").trim();
                                    Identifier id = Identifier.tryParse(text);
                                    AdvancementHolder h = id == null ? null
                                            : ctx.getSource().getServer().getAdvancements().get(id);
                                    if (h == null) {
                                        ctx.getSource().sendFailure(Component.literal("No advancement called " + text));
                                        return 0;
                                    }
                                    say(ctx.getSource(), h.id() + " pays " + Cash.fmt(AdvancementRewards.centsFor(h)));
                                    return 1;
                                })));
    }

    // ================= leaderboard =================

    private static LiteralArgumentBuilder<CommandSourceStack> leaderboardTree() {
        LiteralArgumentBuilder<CommandSourceStack> top = Commands.literal("top");
        LiteralArgumentBuilder<CommandSourceStack> set = Commands.literal("set");
        for (Leaderboard.Sort s : Leaderboard.Sort.values()) {
            String name = s.name().toLowerCase();
            top.then(Commands.literal(name).executes(ctx -> showTop(ctx.getSource(), s)));
            set.then(Commands.literal(name) // earned is in cents
                    .then(Commands.argument("targets", EntityArgument.players())
                            .then(Commands.argument("value", LongArgumentType.longArg(0))
                                    .executes(ctx -> {
                                        long v = LongArgumentType.getLong(ctx, "value");
                                        return run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                                p -> Leaderboard.set(p, s, v), "Set " + name + " to " + v);
                                    }))));
        }
        return Commands.literal("leaderboard")
                .then(top)
                .then(set)
                .then(Commands.literal("reset")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                        Leaderboard::reset, "Leaderboard entry cleared"))));
    }

    private static int showTop(CommandSourceStack source, Leaderboard.Sort sort) {
        List<Leaderboard.Ranked> ranked = Leaderboard.ranked(sort, source.getServer());
        int rank = 0;
        for (Leaderboard.Ranked r : ranked) {
            if (++rank > 10) break;
            long v = Leaderboard.value(sort, r);
            say(source, rank + ". " + r.entry().name + ": " + (sort == Leaderboard.Sort.EARNED ? Cash.fmt(v) : String.valueOf(v)));
        }
        if (ranked.isEmpty()) say(source, "Nobody has a score yet");
        return ranked.size();
    }

    // ================= market =================

    private static LiteralArgumentBuilder<CommandSourceStack> marketTree() {
        return Commands.literal("market")
                // money parked in the order book (it is not in any balance or inventory)
                .then(Commands.literal("stats")
                        .executes(ctx -> {
                            OrderBook.Stats st = OrderBook.stats();
                            say(ctx.getSource(), st.orders() + " open order(s). Held in buy orders: " + Cash.fmt(st.escrowCents())
                                    + ". Waiting to be claimed: " + Cash.fmt(st.unclaimedCents()) + " and " + st.unclaimedItems() + " item(s)");
                            return st.orders();
                        }))
                // every cent we can account for: balances + the order book (bills lying in inventories/chests are not tracked)
                .then(Commands.literal("supply")
                        .executes(ctx -> {
                            long balances = 0;
                            for (Leaderboard.Known k : Leaderboard.knownBalances(ctx.getSource().getServer())) balances += k.balance();
                            OrderBook.Stats st = OrderBook.stats();
                            long inBook = st.escrowCents() + st.unclaimedCents();
                            say(ctx.getSource(), "Balances: " + Cash.fmt(balances) + ", order book: " + Cash.fmt(inBook)
                                    + " (" + Cash.fmt(st.escrowCents()) + " held + " + Cash.fmt(st.unclaimedCents()) + " to claim)"
                                    + ", tracked total: " + Cash.fmt(balances + inBook));
                            say(ctx.getSource(), "Bills in inventories and containers are not counted.");
                            return 1;
                        }))
                // balance + money held in orders, for the players you name or for everyone known
                .then(Commands.literal("networth")
                        .executes(ctx -> netWorth(ctx.getSource(), null))
                        .then(Commands.literal("top").executes(ctx -> netWorth(ctx.getSource(), null)))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> netWorth(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets")))))
                .then(Commands.literal("prices")
                        .executes(ctx -> {
                            for (MarketItem mi : MarketCatalog.all()) {
                                say(ctx.getSource(), mi.id() + ": void pays " + Cash.fmtUnit(mi.sell()) + ", charges " + Cash.fmtUnit(mi.buy())
                                        + (mi.canOrder() ? ", orders " + Cash.fmt(mi.minOrder()) + "-" + Cash.fmt(mi.maxOrder()) : ", no orders"));
                            }
                            return MarketCatalog.all().size();
                        }))
                // the order book for one item
                .then(Commands.literal("book")
                        .then(Commands.argument("item", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> {
                                    List<String> ids = new java.util.ArrayList<>();
                                    for (MarketItem mi : MarketCatalog.all()) ids.add(mi.id());
                                    return SharedSuggestionProvider.suggest(ids, builder);
                                })
                                .executes(ctx -> {
                                    String text = StringArgumentType.getString(ctx, "item").trim();
                                    MarketItem mi = MarketCatalog.byId(text.contains(":") ? text : "minecraft:" + text);
                                    if (mi == null) {
                                        ctx.getSource().sendFailure(Component.literal("Not in the market: " + text));
                                        return 0;
                                    }
                                    say(ctx.getSource(), mi.id() + " (void pays " + Cash.fmtUnit(mi.sell()) + ", charges " + Cash.fmtUnit(mi.buy()) + ")");
                                    for (OrderBook.Level l : OrderBook.depth(mi.id(), true, 10)) {
                                        say(ctx.getSource(), "  BUY  " + Cash.fmt(l.price()) + " x" + l.qty() + " (" + l.orders() + " order(s))");
                                    }
                                    for (OrderBook.Level l : OrderBook.depth(mi.id(), false, 10)) {
                                        say(ctx.getSource(), "  SELL " + Cash.fmt(l.price()) + " x" + l.qty() + " (" + l.orders() + " order(s))");
                                    }
                                    return 1;
                                })))
                .then(Commands.literal("orders")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> {
                                    int n = 0;
                                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                                        for (OrderBook.Order o : OrderBook.mine(p.getUUID())) {
                                            n++;
                                            say(ctx.getSource(), p.getName().getString() + " " + describe(o));
                                        }
                                    }
                                    if (n == 0) say(ctx.getSource(), "No orders");
                                    return n;
                                })))
                // every order on the server, offline players included (first 40)
                .then(Commands.literal("all")
                        .executes(ctx -> {
                            int n = 0;
                            for (OrderBook.Order o : OrderBook.all()) {
                                if (++n > 40) {
                                    say(ctx.getSource(), "... and " + (OrderBook.all().size() - 40) + " more");
                                    break;
                                }
                                say(ctx.getSource(), o.ownerName + " " + describe(o));
                            }
                            if (n == 0) say(ctx.getSource(), "No orders");
                            return n;
                        }))
                // cancels everything for online players; refunds wait on the orders until claimed
                .then(Commands.literal("cancel")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                        OrderBook::cancelAll, "Cancelled all shop orders"))))
                // closes one order by its id (see "all"), works for offline owners too
                .then(Commands.literal("remove")
                        .then(Commands.argument("id", LongArgumentType.longArg(1))
                                .executes(ctx -> {
                                    long id = LongArgumentType.getLong(ctx, "id");
                                    if (!OrderBook.adminCancel(ctx.getSource().getServer(), id)) {
                                        ctx.getSource().sendFailure(Component.literal("No order #" + id));
                                        return 0;
                                    }
                                    say(ctx.getSource(), "Closed order #" + id + ". The owner gets the rest back when they claim or log in.");
                                    return 1;
                                })))
                // runs the expiry check now instead of waiting for the timer
                .then(Commands.literal("expire")
                        .executes(ctx -> {
                            int n = OrderBook.sweepExpired(ctx.getSource().getServer());
                            say(ctx.getSource(), n + " order(s) expired (limit: " + MoneyConfig.marketOrderExpiryHours + "h)");
                            return n;
                        }))
                .then(Commands.literal("catalog")
                        .then(Commands.literal("reset")
                                .executes(ctx -> {
                                    MarketCatalog.resetToDefaults();
                                    say(ctx.getSource(), "genesiss2_market.json rewritten with the defaults (old one saved as .bak), "
                                            + MarketCatalog.all().size() + " items");
                                    return 1;
                                })))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            MarketCatalog.load();
                            say(ctx.getSource(), "Reloaded genesiss2_market.json (" + MarketCatalog.all().size() + " items)");
                            return 1;
                        }));
    }

    private static String describe(OrderBook.Order o) {
        return "#" + o.id + " " + (o.buy ? "BUY " : "SELL ") + o.filled + "/" + o.amount + " " + o.item + " @ " + Cash.fmt(o.price)
                + " (to claim: " + o.itemsToClaim + " items, " + Cash.fmt(o.centsToClaim) + ")" + (o.expired ? " [closed]" : "");
    }

    /** Balance + money in orders. players == null: everyone we know, richest first. */
    private static int netWorth(CommandSourceStack source, Collection<ServerPlayer> players) {
        if (players != null) {
            for (ServerPlayer p : players) {
                long bal = Balance.get(p);
                long held = OrderBook.heldCents(p.getUUID());
                say(source, p.getName().getString() + ": " + Cash.fmt(bal) + " balance + " + Cash.fmt(held)
                        + " in orders = " + Cash.fmt(bal + held));
            }
            return players.size();
        }
        List<Leaderboard.Known> known = new java.util.ArrayList<>(Leaderboard.knownBalances(source.getServer()));
        known.sort(java.util.Comparator.comparingLong((Leaderboard.Known k) -> k.balance() + heldOf(k.uuid())).reversed());
        int rank = 0;
        for (Leaderboard.Known k : known) {
            if (++rank > 25) break;
            long h = heldOf(k.uuid());
            say(source, rank + ". " + k.name() + ": " + Cash.fmt(k.balance() + h) + " (" + Cash.fmt(k.balance()) + " + " + Cash.fmt(h) + " in orders)"
                    + (k.online() ? "" : " (offline)"));
        }
        return known.size();
    }

    // ================= storage =================

    private static LiteralArgumentBuilder<CommandSourceStack> storageTree() {
        return Commands.literal("storage")
                .then(Commands.literal("status")
                        .executes(ctx -> {
                            CommandSourceStack s = ctx.getSource();
                            say(s, "storage_in_world=" + MoneyConfig.storageInWorld + " (changing it needs a restart)");
                            say(s, "leaderboard: " + WorldStorage.leaderboardFile());
                            say(s, "orders: " + WorldStorage.ordersFile());
                            say(s, "old config-folder files still waiting to be moved: "
                                    + (Files.exists(WorldStorage.legacyLeaderboard()) ? "genesiss2_leaderboard.json " : "")
                                    + (Files.exists(WorldStorage.legacyOrders()) ? "genesiss2_bazaar.json" : "")
                                    + (!Files.exists(WorldStorage.legacyLeaderboard()) && !Files.exists(WorldStorage.legacyOrders()) ? "none" : ""));
                            return 1;
                        }))
                // moves the old config-folder data into THIS world. Merges (never overwrites a player who has more),
                // then renames the old files to *.migrated so they can't be imported into a second world by accident.
                .then(Commands.literal("migrate")
                        .executes(ctx -> {
                            CommandSourceStack s = ctx.getSource();
                            if (!WorldStorage.inWorld()) {
                                s.sendFailure(Component.literal("storage_in_world is false, so there is nothing to move to. Set it to true and restart."));
                                return 0;
                            }
                            int moved = 0;
                            try {
                                Path lb = WorldStorage.legacyLeaderboard();
                                if (Files.exists(lb)) {
                                    int n = Leaderboard.importLegacy(lb);
                                    WorldStorage.retire(lb);
                                    say(s, "Leaderboard: " + n + " player entr(ies) moved into this world");
                                    moved++;
                                }
                                Path ob = WorldStorage.legacyOrders();
                                if (Files.exists(ob)) {
                                    int n = OrderBook.importLegacy(ob);
                                    WorldStorage.retire(ob);
                                    say(s, "Orders: " + n + " order(s) moved into this world (they get new ids)");
                                    moved++;
                                }
                            } catch (IOException | RuntimeException e) {
                                e.printStackTrace();
                                s.sendFailure(Component.literal("Migration failed, see the server log: " + e.getMessage()));
                                return 0;
                            }
                            if (moved == 0) say(s, "Nothing to move: no old files in the config folder");
                            else say(s, "Done. Old files were renamed to *.migrated (kept as a backup).");
                            return moved;
                        }));
    }

    // ================= open menus for someone =================

    private static LiteralArgumentBuilder<CommandSourceStack> guiTree() {
        return Commands.literal("gui")
                .then(guiOf("daily", DailyLoginGUI::new))
                .then(guiOf("advancements", AdvancementGUI::new))
                .then(guiOf("leaderboard", LeaderboardGUI::new))
                .then(guiOf("wallet", p -> new MoneyConvertGUI(p, "Wallet", MoneyConfig.keepBalanceWallet, null)))
                .then(guiOf("atm", p -> new MoneyConvertGUI(p, "ATM", MoneyConfig.keepBalanceAtm, null)))
                .then(guiOf("sell", p -> new VoidMarketGUI(p, VoidMarketGUI.Mode.SELL)))
                .then(guiOf("buy", p -> new VoidMarketGUI(p, VoidMarketGUI.Mode.BUY)))
                .then(guiOf("shop", ShopGUI::new));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> guiOf(String name, Function<ServerPlayer, SimpleGui> factory) {
        return Commands.literal(name)
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> {
                            var players = EntityArgument.getPlayers(ctx, "targets");
                            int opened = 0;
                            for (ServerPlayer p : players) if (factory.apply(p).open()) opened++;
                            say(ctx.getSource(), "Opened " + name + " for " + opened + " of " + players.size()
                                    + " player(s)" + (opened < players.size() ? " (the rest have it disabled)" : ""));
                            return opened;
                        }));
    }

    // ================= config =================

    private static LiteralArgumentBuilder<CommandSourceStack> configTree() {
        return Commands.literal("config")
                .then(Commands.literal("show")
                        .executes(ctx -> {
                            CommandSourceStack s = ctx.getSource();
                            say(s, "keep_balance_wallet=" + MoneyConfig.keepBalanceWallet
                                    + ", keep_balance_atm=" + MoneyConfig.keepBalanceAtm
                                    + ", full_inventory_mode=" + MoneyConfig.fullInventoryMode);
                            say(s, "daily: base=" + MoneyConfig.dailyBaseCents + ", growth=" + MoneyConfig.dailyGrowthCents
                                    + ", week_bonuses=" + MoneyConfig.dailyWeekBonuses
                                    + ", week_scale=" + MoneyConfig.dailyWeekScale
                                    + ", day7_bonus=" + MoneyConfig.dailyWeekBonus
                                    + ", max=" + MoneyConfig.dailyMaxCents);
                            say(s, "market: tax=" + MoneyConfig.marketTaxPercent + "%, max_orders=" + MoneyConfig.marketMaxOrders
                                    + ", max_amount=" + MoneyConfig.marketMaxAmount + ", expiry_hours=" + MoneyConfig.marketOrderExpiryHours
                                    + ", pay_to_balance=" + MoneyConfig.marketPayToBalance + ", items=" + MarketCatalog.all().size());
                            say(s, "storage_in_world=" + MoneyConfig.storageInWorld);
                            return 1;
                        }))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            MoneyConfig.load();
                            AdvancementRewards.load();
                            MarketCatalog.load();
                            say(ctx.getSource(), "Reloaded genesiss2_money.properties, genesiss2_advancements.json and genesiss2_market.json");
                            return 1;
                        }));
    }

    // ================= helpers =================

    private static void say(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private static int run(CommandSourceStack source, Collection<ServerPlayer> targets,
                           Consumer<ServerPlayer> action, String message) {
        for (ServerPlayer p : targets) action.accept(p);
        source.sendSuccess(() -> Component.literal(message + " (" + targets.size() + " player(s))"), true);
        return targets.size();
    }
}