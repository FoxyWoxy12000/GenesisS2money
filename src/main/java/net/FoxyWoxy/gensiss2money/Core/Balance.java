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
        player.setAttached(TYPE, get(player) + cents);
    }
}