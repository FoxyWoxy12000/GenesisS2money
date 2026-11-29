package net.FoxyWoxy.genesiss2.money;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;

public class MoneyCommand {

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("genesis")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("debug")
                                .then(Commands.literal("money")
                                        .then(Commands.literal("giveall")
                                                // /genesis debug money giveall
                                                .executes(ctx -> giveAll(ctx.getSource(),
                                                        List.of(ctx.getSource().getPlayerOrException()), 1))
                                                // /genesis debug money giveall <players>
                                                .then(Commands.argument("targets", EntityArgument.players())
                                                        .executes(ctx -> giveAll(ctx.getSource(),
                                                                EntityArgument.getPlayers(ctx, "targets"), 1))
                                                        // /genesis debug money giveall <players> <amount>
                                                        .then(Commands.argument("amount", IntegerArgumentType.integer(1, 99))
                                                                .executes(ctx -> giveAll(ctx.getSource(),
                                                                        EntityArgument.getPlayers(ctx, "targets"),
                                                                        IntegerArgumentType.getInteger(ctx, "amount"))))))))));
    }

    private static int giveAll(CommandSourceStack source, Collection<ServerPlayer> players, int amount) {
        for (ServerPlayer p : players) {
            for (Money m : Money.values()) {
                MoneyRewards.give(p, m, amount);
            }
        }
        source.sendSuccess(() -> Component.literal(
                "Gave " + amount + " of every money type to " + players.size() + " player(s)"), true);
        return players.size();
    }
}