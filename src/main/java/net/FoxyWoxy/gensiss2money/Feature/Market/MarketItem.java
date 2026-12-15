package net.FoxyWoxy.gensiss2money.Feature.Market;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * One tradable item.
 *  sell = what the VOID PAYS you per item (cents, can be below 1)
 *  buy  = what the VOID CHARGES you per item (cents, can be below 1)
 * Shop orders must sit strictly between the two, so players always beat the void.
 */
public record MarketItem(String id, Item item, double sell, double buy, Category category) {

    /** Lowest price (whole cents) an order may use: just above what the void pays. */
    public long minOrder() { return (long) Math.floor(sell) + 1; }

    /** Highest price (whole cents) an order may use: just below what the void charges. */
    public long maxOrder() { return (long) Math.ceil(buy) - 1; }

    /** False when the void's two prices are so close that no whole-cent price fits between them. */
    public boolean canOrder() { return minOrder() <= maxOrder(); }

    public Component name() { return new ItemStack(item).getHoverName(); }

    public String plainName() { return name().getString(); }

    /** What the void pays for qty items, rounded DOWN to whole cents. */
    public long sellValue(long qty) { return (long) Math.floor(qty * sell + 1e-9); }

    /** What the void charges for qty items, rounded UP to whole cents. */
    public long buyCost(long qty) { return (long) Math.ceil(qty * buy - 1e-9); }
}