package net.FoxyWoxy.gensiss2money.Core.Commands;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.FoxyWoxy.gensiss2money.Feature.GUI.ShopGUI;
import net.FoxyWoxy.gensiss2money.Feature.GUI.VoidMarketGUI;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

/**
 * Open to everyone (no op). Every command also exists under /genesis.
 *   /sell   sell items to the void (instant, cheap)         /genesis sell
 *   /buy    buy items from the void (instant, expensive)     /genesis buy
 *   /shop   the player shop: buy orders and sell offers      /genesis shop
 */
public final class MarketCommand {
    private MarketCommand() {}

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> register(dispatcher));
    }

    private static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("sell").executes(ctx -> openSell(ctx.getSource())));
        d.register(Commands.literal("buy").executes(ctx -> openBuy(ctx.getSource())));
        d.register(Commands.literal("shop").executes(ctx -> openShop(ctx.getSource())));
        d.register(Commands.literal("genesis")
                .then(Commands.literal("sell").executes(ctx -> openSell(ctx.getSource())))
                .then(Commands.literal("buy").executes(ctx -> openBuy(ctx.getSource())))
                .then(Commands.literal("shop").executes(ctx -> openShop(ctx.getSource()))));
    }

    private static int openSell(CommandSourceStack source) throws CommandSyntaxException {
        new VoidMarketGUI(source.getPlayerOrException(), VoidMarketGUI.Mode.SELL).open();
        return 1;
    }

    private static int openBuy(CommandSourceStack source) throws CommandSyntaxException {
        new VoidMarketGUI(source.getPlayerOrException(), VoidMarketGUI.Mode.BUY).open();
        return 1;
    }

    private static int openShop(CommandSourceStack source) throws CommandSyntaxException {
        new ShopGUI(source.getPlayerOrException()).open();
        return 1;
    }
}