package net.FoxyWoxy.gensiss2money.Core;

import com.mojang.serialization.Codec;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

public class Balance {
    private static final AttachmentType<Long> TYPE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath(ModItems.MOD_ID, "balance"),
            builder -> builder.persistent(Codec.LONG).copyOnDeath());

    public static void init() {} // loads this class, which registers TYPE

    public static long get(ServerPlayer player) {
        return player.getAttachedOrElse(TYPE, 0L);
    }

    public static void add(ServerPlayer player, long cents) {
        boolean hadMoney = get(player) > 0;
        player.setAttached(TYPE, get(player) + cents);
        if (DebugToggles.isOn(DebugToggles.Feature.LOG_MONEY)) {
            System.out.println("[genesiss2money] balance " + player.getName().getString() + " " + (cents < 0 ? "-" : "+")
                    + Cash.fmt(Math.abs(cents)) + " = " + Cash.fmt(get(player)));
        }
        if (hadMoney != (get(player) > 0)) {
            player.inventoryMenu.sendAllDataToRemote(); // re-send items so the wallet model updates
        }
    }
}