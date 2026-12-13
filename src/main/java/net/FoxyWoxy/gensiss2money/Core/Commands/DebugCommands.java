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
import net.FoxyWoxy.gensiss2money.Feature.GUI.AdvancementGUI;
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
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Collection;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Everything under /genesis debug (op only). <players> = any player selector (@s, @a, a name...)
 *
 *  balance get <players> | list | add <players> <cents> | set <players> <cents>
 *          | transfer <from> <to> <cents> | payout <players>
 *  money worth <players> | clear <players> | deposit <players>
 *  pay <players> <cents>
 *  inventory fill <players> | unfill <players>
 *  daily info <players> | set <players> <day> | claim <players> | reset <players> | preview [weeks]
 *  advancements recheck <players> | recount <players> | total | price <id>
 *  leaderboard top <earned|advancements|streak> | set <stat> <players> <value> | reset <players>
 *  gui <daily|advancements|leaderboard|wallet|atm> <players>
 *  config show | reload
 */
public final class DebugCommands {
    private DebugCommands() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("genesis")
                        .then(Commands.literal("debug")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .then(balanceTree())
                                .then(moneyTree())
                                .then(payTree())
                                .then(inventoryTree())
                                .then(dailyTree())
                                .then(advancementTree())
                                .then(leaderboardTree())
                                .then(guiTree())
                                .then(configTree()))));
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
        long total = 0;
        for (Leaderboard.Known k : known) total += k.balance();

        int rank = 0;
        for (Leaderboard.Known k : known) {
            if (++rank > 25) break; // keep chat readable
            say(source, rank + ". " + k.name() + ": " + Cash.fmt(k.balance()) + (k.online() ? "" : " (offline)"));
        }
        say(source, "Total in balances: " + Cash.fmt(total) + " across " + known.size() + " player(s)");
        return known.size();
    }

    // ================= money items =================

    private static LiteralArgumentBuilder<CommandSourceStack> moneyTree() {
        return Commands.literal("money")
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
                                    say(ctx.getSource(), "Claimed for " + paid + " player(s), the rest already claimed today");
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
        List<Leaderboard.Ranked> ranked = Leaderboard.ranked(sort);
        int rank = 0;
        for (Leaderboard.Ranked r : ranked) {
            if (++rank > 10) break;
            long v = Leaderboard.value(sort, r.entry());
            say(source, rank + ". " + r.entry().name + ": " + (sort == Leaderboard.Sort.EARNED ? Cash.fmt(v) : String.valueOf(v)));
        }
        if (ranked.isEmpty()) say(source, "Nobody has a score yet");
        return ranked.size();
    }

    // ================= open menus for someone =================

    private static LiteralArgumentBuilder<CommandSourceStack> guiTree() {
        return Commands.literal("gui")
                .then(guiOf("daily", DailyLoginGUI::new))
                .then(guiOf("advancements", AdvancementGUI::new))
                .then(guiOf("leaderboard", LeaderboardGUI::new))
                .then(guiOf("wallet", p -> new MoneyConvertGUI(p, "Wallet", MoneyConfig.keepBalanceWallet, null)))
                .then(guiOf("atm", p -> new MoneyConvertGUI(p, "ATM", MoneyConfig.keepBalanceAtm, null)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> guiOf(String name, Function<ServerPlayer, SimpleGui> factory) {
        return Commands.literal(name)
                .then(Commands.argument("targets", EntityArgument.players())
                        .executes(ctx -> run(ctx.getSource(), EntityArgument.getPlayers(ctx, "targets"),
                                p -> factory.apply(p).open(), "Opened " + name)));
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
                            return 1;
                        }))
                .then(Commands.literal("reload")
                        .executes(ctx -> {
                            MoneyConfig.load();
                            AdvancementRewards.load();
                            say(ctx.getSource(), "Reloaded genesiss2_money.properties and genesiss2_advancements.json");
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