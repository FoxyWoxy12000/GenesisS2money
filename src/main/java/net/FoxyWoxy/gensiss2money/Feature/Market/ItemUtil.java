package net.FoxyWoxy.gensiss2money.Feature.Market;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Inventory helpers for the market. Only "plain" stacks count: same item AND same components as a fresh one,
 * so renamed, enchanted, damaged or container items are never sold or swallowed by accident.
 */
public final class ItemUtil {
    private ItemUtil() {}

    private static boolean plain(ItemStack slot, ItemStack template) {
        return !slot.isEmpty() && ItemStack.isSameItemSameComponents(slot, template);
    }

    /** How many plain copies are in the main inventory + hotbar. */
    public static int count(ServerPlayer p, Item item) {
        ItemStack template = new ItemStack(item);
        var inv = p.getInventory();
        long n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (plain(s, template)) n += s.getCount();
        }
        return (int) Math.min(n, Integer.MAX_VALUE);
    }

    /** Removes up to n plain copies, returns how many were actually removed. */
    public static int remove(ServerPlayer p, Item item, int n) {
        ItemStack template = new ItemStack(item);
        var inv = p.getInventory();
        int removed = 0;
        for (int i = 0; i < 36 && removed < n; i++) {
            ItemStack s = inv.getItem(i);
            if (!plain(s, template)) continue;
            int take = Math.min(n - removed, s.getCount());
            s.shrink(take);
            if (s.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
            removed += take;
        }
        return removed;
    }

    /** How many more fit in the main inventory + hotbar. */
    public static int roomFor(ServerPlayer p, Item item) {
        ItemStack template = new ItemStack(item);
        int max = template.getMaxStackSize();
        var inv = p.getInventory();
        long room = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) room += max;
            else if (ItemStack.isSameItemSameComponents(s, template)) room += max - s.getCount();
        }
        return (int) Math.min(room, Integer.MAX_VALUE);
    }

    /** Hands over n items (callers check roomFor first; anything that still doesn't fit is dropped at the feet). */
    public static void give(ServerPlayer p, Item item, int n) {
        int max = new ItemStack(item).getMaxStackSize();
        while (n > 0) {
            int c = Math.min(n, max);
            p.getInventory().placeItemBackInInventory(new ItemStack(item, c));
            n -= c;
        }
    }
}