package net.FoxyWoxy.gensiss2money.Core.Commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.FoxyWoxy.gensiss2money.Feature.Texture.MoneyTextures;
import net.FoxyWoxy.gensiss2money.Feature.GUI.AdvancementGUI;
import net.FoxyWoxy.gensiss2money.Feature.GUI.DailyLoginGUI;
import net.FoxyWoxy.gensiss2money.Feature.GUI.LeaderboardGUI;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.MoneyRewards;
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
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> registerRewards(dispatcher));
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(Commands.literal("genesis")
                        .then(Commands.literal("debug")
                                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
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
                                                                        IntegerArgumentType.getInteger(ctx, "amount"))))))
                                        .then(Commands.literal("textures")
                                                .executes(ctx -> showTextures(ctx.getSource()))
                                                .then(Commands.literal("game")
                                                        .executes(ctx -> setTextures(ctx.getSource(), MoneyTextures.Mode.GAME)))
                                                .then(Commands.literal("accurate")
                                                        .executes(ctx -> setTextures(ctx.getSource(), MoneyTextures.Mode.ACCURATE)))
                                        )
                                )
                        )
                )
        );
    }

    // Open to everyone (no op):
    //   /daily  /leaderboard
    //   /rewards daily|advancements|leaderboard
    //   /genesis rewards daily|advancements|leaderboard   (+ /genesis daily|advancements|leaderboard)
    private static void registerRewards(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("daily").executes(ctx -> openDaily(ctx.getSource())));
        dispatcher.register(Commands.literal("leaderboard").executes(ctx -> openLeaderboard(ctx.getSource())));
        dispatcher.register(rewardsTree());
        dispatcher.register(Commands.literal("genesis")
                .then(Commands.literal("daily").executes(ctx -> openDaily(ctx.getSource())))
                .then(Commands.literal("advancements").executes(ctx -> openAdvancements(ctx.getSource())))
                .then(Commands.literal("leaderboard").executes(ctx -> openLeaderboard(ctx.getSource()))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> rewardsTree() {
        return Commands.literal("rewards")
                .then(Commands.literal("daily").executes(ctx -> openDaily(ctx.getSource())))
                .then(Commands.literal("advancements").executes(ctx -> openAdvancements(ctx.getSource())))
                .then(Commands.literal("leaderboard").executes(ctx -> openLeaderboard(ctx.getSource())));
    }

    private static int openDaily(CommandSourceStack source) throws CommandSyntaxException {
        new DailyLoginGUI(source.getPlayerOrException()).open();
        return 1;
    }

    private static int openAdvancements(CommandSourceStack source) throws CommandSyntaxException {
        new AdvancementGUI(source.getPlayerOrException()).open();
        return 1;
    }

    private static int openLeaderboard(CommandSourceStack source) throws CommandSyntaxException {
        new LeaderboardGUI(source.getPlayerOrException()).open();
        return 1;
    }

    private static int setTextures(CommandSourceStack source, MoneyTextures.Mode mode) {
        MoneyTextures.set(mode);
        for (ServerPlayer p : source.getServer().getPlayerList().getPlayers()) {
            p.inventoryMenu.sendAllDataToRemote();
            p.containerMenu.sendAllDataToRemote();
        }
        source.sendSuccess(() -> Component.literal("Money textures set to " + mode.id), true);
        return 1;
    }

    private static int showTextures(CommandSourceStack source) {
        source.sendSuccess(() -> Component.literal("Money textures: " + MoneyTextures.get().id
                + " (use /genesis money textures game|accurate)"), false);
        return 1;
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