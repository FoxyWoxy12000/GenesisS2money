package net.FoxyWoxy.gensiss2money.Core;

import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Small shared helpers: formatting cents, paying cents out as bills/coins, one-player sounds. */
public final class Cash {
    private Cash() {}

    public static String fmt(long cents) {
        return String.format("$%d.%02d", cents / 100, cents % 100);
    }

    /** Pays an amount as items, biggest bills first. Whatever doesn't fit is dropped at the player's feet. */
    public static void pay(ServerPlayer player, long cents) {
        long left = cents;
        Money[] all = Money.values();
        for (int i = all.length - 1; i >= 0; i--) {
            Money money = all[i];
            long count = left / money.cents;
            left -= count * money.cents;
            while (count > 0) {
                int n = (int) Math.min(count, 50); // stack limit
                player.getInventory().placeItemBackInInventory(ModItems.stack(money, n));
                count -= n;
            }
        }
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
        p.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
                p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }
}
