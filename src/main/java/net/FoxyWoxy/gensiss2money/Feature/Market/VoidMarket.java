package net.FoxyWoxy.gensiss2money.Feature.Market;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.minecraft.server.level.ServerPlayer;

/**
 * The "instant" market. The void always pays little and always charges a lot, and never runs out.
 * This is where money enters the world (/sell) and where it leaves it (/shop).
 */
public final class VoidMarket {
    private VoidMarket() {}

    /** Sells up to `requested` plain copies from the inventory (Integer.MAX_VALUE = all of them). */
    public static MarketResult sell(ServerPlayer p, MarketItem mi, int requested) {
        if (!DebugToggles.allowed(p, DebugToggles.Feature.SELL)) {
            return MarketResult.fail(DebugToggles.disabledText(DebugToggles.Feature.SELL));
        }
        int have = ItemUtil.count(p, mi.item());
        int qty = Math.min(requested, have);
        if (qty <= 0) return MarketResult.fail("You have no " + mi.plainName() + " to sell.");

        long pay = mi.sellValue(qty);
        if (pay < 1) {
            long needed = (long) Math.ceil(1.0 / mi.sell());
            return MarketResult.fail(qty + " " + mi.plainName() + " is worth less than a cent to the void. "
                    + "Sell at least " + needed + " at once, or use /shop.");
        }
        ItemUtil.remove(p, mi.item(), qty);
        Cash.payout(p, pay);
        return MarketResult.ok("Sold " + qty + "x " + mi.plainName() + " to the void for " + Cash.fmt(pay) + ".");
    }

    /** How many the player can buy right now: limited by what they asked for, inventory room and money. */
    public static int affordableQty(ServerPlayer p, MarketItem mi, int requested) {
        long room = ItemUtil.roomFor(p, mi.item());
        long carried = Cash.carried(p);
        long qty = Math.min(Math.min((long) requested, room), (long) Math.floor(carried / mi.buy()));
        while (qty > 0 && mi.buyCost(qty) > carried) qty--;
        return (int) Math.max(0, qty);
    }

    /** Buys up to `requested` items from the void (Integer.MAX_VALUE = as many as you can afford and carry). */
    public static MarketResult buy(ServerPlayer p, MarketItem mi, int requested) {
        if (!DebugToggles.allowed(p, DebugToggles.Feature.BUY)) {
            return MarketResult.fail(DebugToggles.disabledText(DebugToggles.Feature.BUY));
        }
        if (ItemUtil.roomFor(p, mi.item()) <= 0) return MarketResult.fail("Your inventory is full.");
        int qty = affordableQty(p, mi, requested);
        if (qty <= 0) {
            return MarketResult.fail("You can't afford any " + mi.plainName() + " (the void charges "
                    + Cash.fmtUnit(mi.buy()) + " each).");
        }
        long cost = mi.buyCost(qty);
        if (!Cash.charge(p, cost)) return MarketResult.fail("You need " + Cash.fmt(cost) + ".");
        ItemUtil.give(p, mi.item(), qty);
        return MarketResult.ok("Bought " + qty + "x " + mi.plainName() + " from the void for " + Cash.fmt(cost) + ".");
    }
}