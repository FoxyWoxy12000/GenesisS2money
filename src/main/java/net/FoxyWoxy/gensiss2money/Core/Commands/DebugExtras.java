package net.FoxyWoxy.gensiss2money.Core.Commands;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.FoxyWoxy.gensiss2money.Core.Balance;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import net.FoxyWoxy.gensiss2money.Core.DebugToggles.Feature;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.FoxyWoxy.gensiss2money.Feature.GUI.DailyLoginGUI;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketCatalog;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketItem;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketResult;
import net.FoxyWoxy.gensiss2money.Feature.Market.OrderBook;
import net.FoxyWoxy.gensiss2money.Feature.Market.VoidMarket;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.AdvancementRewards;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.Leaderboard;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.MoneyRewards;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * More of /genesis debug money:
 *  status | selftest | player <players>
 *  toggle list | <feature> [on|off] | all on|off | reset
 *  block <players> <feature|all> | unblock <players> <feature|all> | blocked
 *  set <option> <value>
 *  test sell|buy <players> <item> [amount] | mobdrop <players> | advancement <players> <id>
 *       | popup <players> | close <players> | breakdown <cents> | rain <players> [count]
 */
final class DebugExtras {
    private DebugExtras() {}

    static LiteralArgumentBuilder<CommandSourceStack> statusTree() {
        return Commands.literal("status").executes(ctx -> {
            CommandSourceStack s = ctx.getSource();
            List<String> on = new ArrayList<>(), off = new ArrayList<>();
            for (Feature f : Feature.values()) (DebugToggles.isOn(f) ? on : off).add(f.id());
            say(s, "ON: " + String.join(", ", on));
            say(s, "OFF: " + (off.isEmpty() ? "nothing" : String.join(", ", off)));
            say(s, "Blocked players: " + DebugToggles.blocks().size() + ", market items: " + MarketCatalog.all().size()
                    + ", open orders: " + OrderBook.stats().orders());
            return 1;
        });
    }

    static LiteralArgumentBuilder<CommandSourceStack> toggleTree() {
        LiteralArgumentBuilder<CommandSourceStack> tree = Commands.literal("toggle")
                .then(Commands.literal("list").executes(ctx -> {
                    for (Feature f : Feature.values()) show(ctx.getSource(), f);
                    return 1;
                }))
                .then(Commands.literal("reset").executes(ctx -> {
                    DebugToggles.reset();
                    say(ctx.getSource(), "All switches back to default and all blocks removed");
                    return 1;
                }))
                .then(Commands.literal("all")
                        .then(Commands.literal("on").executes(ctx -> setAll(ctx.getSource(), true)))
                        .then(Commands.literal("off").executes(ctx -> setAll(ctx.getSource(), false))));
        for (Feature f : Feature.values()) {
            tree.then(Commands.literal(f.id())
                    .executes(ctx -> show(ctx.getSource(), f))
                    .then(Commands.literal("on").executes(ctx -> set(ctx.getSource(), f, true)))
                    .then(Commands.literal("off").executes(ctx -> set(ctx.getSource(), f, false))));
        }
        return tree;
    }

    private static int show(CommandSourceStack s, Feature f) {
        say(s, f.id() + ": " + (DebugToggles.isOn(f) ? "ON" : "OFF") + " (" + f.about + ")");
        return 1;
    }

    private static int set(CommandSourceStack s, Feature f, boolean value) {
        DebugToggles.set(f, value);
        show(s, f);
        if (f == Feature.CRAFTING) say(s, "Run /reload to apply");
        return 1;
    }

    private static int setAll(CommandSourceStack s, boolean value) {
        for (Feature f : Feature.values()) if (f.isGameFeature()) DebugToggles.set(f, value);
        say(s, "Every feature is now " + (value ? "ON" : "OFF") + " (run /reload for the recipes)");
        return 1;
    }

    static LiteralArgumentBuilder<CommandSourceStack> blockTree(boolean block) {
        LiteralArgumentBuilder<CommandSourceStack> all = Commands.literal("all")
                .executes(ctx -> applyBlock(ctx, null, block));
        var targets = Commands.argument("targets", EntityArgument.players()).then(all);
        for (Feature f : Feature.values()) {
            // these act on the whole server, so they can't be blocked for one player
            if (!f.isGameFeature() || f == Feature.CRAFTING || f == Feature.ORDER_EXPIRY || f == Feature.SOUNDS) continue;
            targets.then(Commands.literal(f.id()).executes(ctx -> applyBlock(ctx, f, block)));
        }
        return Commands.literal(block ? "block" : "unblock").then(targets);
    }

    private static int applyBlock(CommandContext<CommandSourceStack> ctx, Feature only, boolean block)
            throws CommandSyntaxException {
        var players = EntityArgument.getPlayers(ctx, "targets");
        for (ServerPlayer p : players) {
            for (Feature f : Feature.values()) {
                if (only != null ? f != only : !f.isGameFeature()) continue;
                if (block) DebugToggles.block(p.getUUID(), f);
                else DebugToggles.unblock(p.getUUID(), f);
            }
        }
        say(ctx.getSource(), (block ? "Blocked " : "Unblocked ") + (only == null ? "everything" : only.id())
                + " for " + players.size() + " player(s)");
        return players.size();
    }

    static LiteralArgumentBuilder<CommandSourceStack> blockedTree() {
        return Commands.literal("blocked").executes(ctx -> {
            var server = ctx.getSource().getServer();
            DebugToggles.blocks().forEach((uuid, set) -> {
                ServerPlayer p = server.getPlayerList().getPlayer(uuid);
                say(ctx.getSource(), (p != null ? p.getName().getString() : uuid.toString()) + ": "
                        + String.join(", ", set.stream().map(Feature::id).toList()));
            });
            if (DebugToggles.blocks().isEmpty()) say(ctx.getSource(), "Nobody is blocked");
            return DebugToggles.blocks().size();
        });
    }

    static LiteralArgumentBuilder<CommandSourceStack> setTree() {
        return Commands.literal("set")
                .then(Commands.argument("option", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(
                                MoneyConfig.options().stringPropertyNames(), b))
                        .then(Commands.argument("value", StringArgumentType.word())
                                .executes(ctx -> {
                                    String key = StringArgumentType.getString(ctx, "option");
                                    String error = MoneyConfig.set(key, StringArgumentType.getString(ctx, "value"));
                                    if (error != null) return fail(ctx.getSource(), error);
                                    say(ctx.getSource(), key + " = " + MoneyConfig.options().getProperty(key));
                                    return 1;
                                })));
    }

    static LiteralArgumentBuilder<CommandSourceStack> playerTree() {
        return Commands.literal("player")
                .then(Commands.argument("targets", EntityArgument.players()).executes(ctx -> {
                    for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
                        CommandSourceStack s = ctx.getSource();
                        List<String> no = new ArrayList<>();
                        for (Feature f : Feature.values()) {
                            if (f.isGameFeature() && !DebugToggles.allowed(p, f)) no.add(f.id());
                        }
                        say(s, "== " + p.getName().getString() + " ==");
                        say(s, "balance " + Cash.fmt(Balance.get(p)) + ", spendable " + Cash.fmt(Cash.carried(p))
                                + ", held in orders " + Cash.fmt(OrderBook.heldCents(p.getUUID())));
                        say(s, "orders " + OrderBook.mine(p.getUUID()).size() + " (" + OrderBook.pendingClaims(p.getUUID())
                                + " to claim), streak day " + MoneyRewards.currentStreak(p)
                                + ", claimed today " + MoneyRewards.claimedToday(p));
                        say(s, Leaderboard.summary(p));
                        say(s, "can't use: " + (no.isEmpty() ? "nothing" : String.join(", ", no)));
                    }
                    return 1;
                }));
    }

    static LiteralArgumentBuilder<CommandSourceStack> selfTestTree() {
        return Commands.literal("selftest").executes(ctx -> {
            CommandSourceStack s = ctx.getSource();
            var server = s.getServer();
            int bad = 0;

            for (String id : List.of("wallet", "atm")) {
                boolean found = server.getRecipeManager().getRecipes().stream()
                        .anyMatch(r -> r.id().identifier().toString().equals("genesiss2money:" + id));
                boolean wanted = DebugToggles.isOn(Feature.CRAFTING);
                if (found != wanted) bad++;
                say(s, (found == wanted ? "OK   " : "FAIL ") + id + " recipe " + (found ? "loaded" : "not loaded"));
            }

            int empty = 0;
            for (MarketItem mi : MarketCatalog.all()) if (mi.sell() > mi.buy()) empty++;
            if (MarketCatalog.all().isEmpty() || empty > 0) bad++;
            say(s, (MarketCatalog.all().isEmpty() || empty > 0 ? "FAIL " : "OK   ") + MarketCatalog.all().size()
                    + " market items, " + empty + " where the void pays more than it charges");

            int paying = 0;
            for (AdvancementHolder h : server.getAdvancements().getAllAdvancements()) {
                if (AdvancementRewards.centsFor(h) > 0) paying++;
            }
            if (paying == 0) bad++;
            say(s, (paying > 0 ? "OK   " : "FAIL ") + paying + " advancements pay money");

            say(s, bad == 0 ? "All checks passed" : bad + " check(s) failed");
            return bad == 0 ? 1 : 0;
        });
    }

    static LiteralArgumentBuilder<CommandSourceStack> testTree() {
        return Commands.literal("test")
                .then(trade("sell", true))
                .then(trade("buy", false))
                .then(Commands.literal("mobdrop")
                        .then(Commands.argument("targets", EntityArgument.players()).executes(ctx -> {
                            var players = EntityArgument.getPlayers(ctx, "targets");
                            players.forEach(MoneyRewards::mobDrop);
                            say(ctx.getSource(), "Rolled a mob drop for " + players.size() + " player(s)");
                            return players.size();
                        })))
                // pays the reward without granting the advancement
                .then(Commands.literal("advancement")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("id", StringArgumentType.greedyString()).executes(ctx -> {
                                    Identifier id = Identifier.tryParse(StringArgumentType.getString(ctx, "id").trim());
                                    AdvancementHolder h = id == null ? null
                                            : ctx.getSource().getServer().getAdvancements().get(id);
                                    if (h == null) return fail(ctx.getSource(), "No such advancement");
                                    if (!DebugToggles.isOn(Feature.ADVANCEMENT_REWARDS)) {
                                        return fail(ctx.getSource(), "advancement_rewards is off");
                                    }
                                    var players = EntityArgument.getPlayers(ctx, "targets");
                                    int cents = AdvancementRewards.centsFor(h);
                                    for (ServerPlayer p : players) {
                                        if (DebugToggles.allowed(p, Feature.ADVANCEMENT_REWARDS)) Cash.pay(p, cents);
                                    }
                                    say(ctx.getSource(), "Test paid " + Cash.fmt(cents) + " (not recorded on the leaderboard)");
                                    return players.size();
                                }))))
                .then(Commands.literal("popup")
                        .then(Commands.argument("targets", EntityArgument.players()).executes(ctx -> {
                            var players = EntityArgument.getPlayers(ctx, "targets");
                            players.forEach(p -> new DailyLoginGUI(p).open());
                            return players.size();
                        })))
                .then(Commands.literal("close")
                        .then(Commands.argument("targets", EntityArgument.players()).executes(ctx -> {
                            var players = EntityArgument.getPlayers(ctx, "targets");
                            players.forEach(ServerPlayer::closeContainer);
                            say(ctx.getSource(), "Closed menus for " + players.size() + " player(s)");
                            return players.size();
                        })))
                // which bills and coins an amount turns into
                .then(Commands.literal("breakdown")
                        .then(Commands.argument("cents", LongArgumentType.longArg(1, 100_000_000L)).executes(ctx -> {
                            long left = LongArgumentType.getLong(ctx, "cents");
                            Money[] all = Money.values();
                            for (int i = all.length - 1; i >= 0; i--) {
                                long n = left / all[i].cents;
                                left -= n * all[i].cents;
                                if (n > 0) say(ctx.getSource(), n + "x " + all[i].displayName);
                            }
                            return 1;
                        })))
                // money rain: random coins and bills. This creates real money.
                .then(Commands.literal("rain")
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> rain(ctx, 10))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 200))
                                        .executes(ctx -> rain(ctx, IntegerArgumentType.getInteger(ctx, "count"))))));
    }

    private static int rain(CommandContext<CommandSourceStack> ctx, int count) throws CommandSyntaxException {
        var players = EntityArgument.getPlayers(ctx, "targets");
        Money[] all = Money.values();
        for (ServerPlayer p : players) {
            for (int i = 0; i < count; i++) Cash.give(p, all[p.getRandom().nextInt(all.length)], 1);
        }
        say(ctx.getSource(), "Made it rain on " + players.size() + " player(s)");
        return players.size();
    }

    private static LiteralArgumentBuilder<CommandSourceStack> trade(String name, boolean sell) {
        return Commands.literal(name)
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.argument("item", StringArgumentType.word())
                                .suggests((ctx, b) -> SharedSuggestionProvider.suggest(MarketCatalog.all().stream()
                                        .map(mi -> mi.id().replace("minecraft:", "")).filter(id -> !id.contains(":")), b))
                                .executes(ctx -> doTrade(ctx, sell, 1))
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1))
                                        .executes(ctx -> doTrade(ctx, sell, IntegerArgumentType.getInteger(ctx, "amount"))))));
    }

    private static int doTrade(CommandContext<CommandSourceStack> ctx, boolean sell, int amount)
            throws CommandSyntaxException {
        String text = StringArgumentType.getString(ctx, "item");
        MarketItem mi = MarketCatalog.byId("minecraft:" + text);
        if (mi == null) return fail(ctx.getSource(), "Not in the market: " + text);
        int ok = 0;
        for (ServerPlayer p : EntityArgument.getPlayers(ctx, "targets")) {
            MarketResult r = sell ? VoidMarket.sell(p, mi, amount) : VoidMarket.buy(p, mi, amount);
            if (r.ok()) ok++;
            say(ctx.getSource(), p.getName().getString() + ": " + r.message());
        }
        return ok;
    }

    private static void say(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
    }

    private static int fail(CommandSourceStack source, String text) {
        source.sendFailure(Component.literal(text));
        return 0;
    }
}