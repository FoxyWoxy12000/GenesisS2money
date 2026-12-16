package net.FoxyWoxy.gensiss2money.Core;

import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Small shared helpers: formatting cents, paying cents out as bills/coins, one-player sounds. */
public final class Cash {
    private Cash() {}

    public static String fmt(long cents) {
        return String.format("$%d.%02d", cents / 100, cents % 100);
    }

    /** Pays an amount as items, biggest bills first. See deliver() for what happens when the inventory is full. */
    public static void pay(ServerPlayer player, long cents) {
        Money[] all = Money.values();
        int[] counts = new int[all.length];
        long left = cents;
        for (int i = all.length - 1; i >= 0; i--) {
            counts[i] = (int) (left / all[i].cents);
            left -= (long) counts[i] * all[i].cents;
        }
        deliver(player, counts);
    }

    /**
     * Market payouts. When balances are kept (and market_pay_to_balance is on) the money goes straight to the
     * balance, otherwise it is paid out as bills like everything else.
     */
    public static void payout(ServerPlayer player, long cents) {
        if (cents <= 0) return;
        if (MoneyConfig.marketPayToBalance && (MoneyConfig.keepBalanceWallet || MoneyConfig.keepBalanceAtm)) {
            Balance.add(player, cents);
        } else {
            pay(player, cents);
        }
    }

    /** Gives a fixed number of one bill/coin (mob drops, debug commands). */
    public static void give(ServerPlayer player, Money money, int count) {
        int[] counts = new int[Money.values().length];
        counts[money.ordinal()] = count;
        deliver(player, counts);
    }

    /** counts[i] = how many of Money.values()[i] to hand over. */
    private static void deliver(ServerPlayer player, int[] counts) {
        Money[] all = Money.values();
        int[] rest = new int[all.length]; // what did not fit in the inventory
        if (DebugToggles.isOn(DebugToggles.Feature.LOG_MONEY)) {
            long total = 0;
            for (int i = 0; i < all.length; i++) total += (long) counts[i] * all[i].cents;
            System.out.println("[genesiss2money] items " + fmt(total) + " -> " + player.getName().getString());
        }

        for (int i = all.length - 1; i >= 0; i--) {
            int count = counts[i];
            while (count > 0) {
                int n = Math.min(count, 50); // stack limit
                int fits = Math.min(n, roomFor(player, ModItems.stack(all[i], 1)));
                if (fits > 0) player.getInventory().add(ModItems.stack(all[i], fits));
                if (fits < n) { // full: everything left of this kind is overflow
                    rest[i] += count - fits;
                    break;
                }
                count -= n;
            }
        }

        String mode = MoneyConfig.fullInventoryMode;
        if (mode.equals("cursor")) putOnCursor(player, rest);

        long overflow = 0;
        for (int i = 0; i < all.length; i++) overflow += (long) rest[i] * all[i].cents;
        if (overflow <= 0) return;

        if (mode.equals("drop")) {
            for (int i = 0; i < all.length; i++) {
                int n = rest[i];
                while (n > 0) {
                    int s = Math.min(n, 50);
                    player.drop(ModItems.stack(all[i], s), false);
                    n -= s;
                }
            }
        } else { // "balance", and where the cursor ran out of room
            Balance.add(player, overflow);
            player.displayClientMessage(Component.literal("Inventory full: " + fmt(overflow)
                            + " was added to your balance (open your wallet or an ATM).")
                    .withStyle(ChatFormatting.GOLD), false);
        }
    }

    /** Puts leftovers on the mouse cursor. It only holds one kind, so the rest stays in rest[]. */
    private static void putOnCursor(ServerPlayer player, int[] rest) {
        Money[] all = Money.values();
        for (int i = all.length - 1; i >= 0; i--) {
            if (rest[i] <= 0) continue;
            ItemStack held = player.containerMenu.getCarried();
            ItemStack template = ModItems.stack(all[i], 1);
            if (held.isEmpty()) {
                int n = Math.min(rest[i], template.getMaxStackSize());
                player.containerMenu.setCarried(ModItems.stack(all[i], n));
                rest[i] -= n;
            } else if (ItemStack.isSameItemSameComponents(held, template)) {
                int n = Math.min(rest[i], held.getMaxStackSize() - held.getCount());
                if (n > 0) {
                    held.grow(n);
                    rest[i] -= n;
                }
            }
        }
    }

    /** How many more of this item fit in the main inventory + hotbar. */
    private static int roomFor(ServerPlayer player, ItemStack template) {
        int room = 0;
        var inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack slot = inv.getItem(i);
            if (slot.isEmpty()) {
                room += template.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(slot, template)) {
                room += template.getMaxStackSize() - slot.getCount();
            }
        }
        return room;
    }


    /** Like fmt(), but for per-item prices that can be below one cent (e.g. $0.001). */
    public static String fmtUnit(double cents) {
        java.math.BigDecimal d = java.math.BigDecimal.valueOf(cents).movePointLeft(2).stripTrailingZeros();
        if (d.scale() < 2) d = d.setScale(2);
        return "$" + d.toPlainString();
    }

    /** Everything this player can spend: wallet/ATM balance + money items in the inventory. */
    public static long carried(ServerPlayer player) {
        long total = Balance.get(player);
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            for (Money m : Money.values()) {
                if (s.is(ModItems.MONEY.get(m))) {
                    total += (long) m.cents * s.getCount();
                    break;
                }
            }
        }
        return total;
    }

    /**
     * Takes cents from the player: balance first, then money items (smallest first).
     * Change is paid back as items. Returns false (and takes nothing) if they can't afford it.
     */
    public static boolean charge(ServerPlayer player, long cents) {
        if (cents <= 0) return true;
        if (carried(player) < cents) return false;

        long fromBalance = Math.min(Balance.get(player), cents);
        long rest = cents - fromBalance;
        long removed = 0;
        var inv = player.getInventory();

        if (rest > 0) {
            for (Money m : Money.values()) { // enum order = smallest first
                Item item = ModItems.MONEY.get(m);
                for (int i = 0; i < inv.getContainerSize() && removed < rest; i++) {
                    ItemStack s = inv.getItem(i);
                    if (s.isEmpty() || !s.is(item)) continue;
                    long needed = (rest - removed + m.cents - 1) / m.cents; // round up
                    int take = (int) Math.min(s.getCount(), needed);
                    s.shrink(take);
                    if (s.isEmpty()) inv.setItem(i, ItemStack.EMPTY);
                    removed += (long) take * m.cents;
                }
                if (removed >= rest) break;
            }
        }
        if (fromBalance > 0) Balance.add(player, -fromBalance);
        long change = removed - rest;
        if (change > 0) pay(player, change);
        return true;
    }

    /** The biggest single bill/coin that fits in this amount (used as the icon in the daily UI). */
    public static Money biggest(long cents) {
        Money best = Money.CENT;
        for (Money m : Money.values()) {
            if (m.cents <= cents) best = m;
        }
        return best;
    }

    public static void play(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        if (!DebugToggles.isOn(DebugToggles.Feature.SOUNDS)) return;
        p.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
                p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }
}