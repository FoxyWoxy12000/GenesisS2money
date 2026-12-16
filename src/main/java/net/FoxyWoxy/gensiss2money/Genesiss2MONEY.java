package net.FoxyWoxy.gensiss2money;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import net.FoxyWoxy.gensiss2money.Core.Balance;
import net.FoxyWoxy.gensiss2money.Core.Commands.DebugCommands;
import net.FoxyWoxy.gensiss2money.Core.Crafting.CraftingManager;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.FoxyWoxy.gensiss2money.Core.WorldStorage;
import net.FoxyWoxy.gensiss2money.Core.Blocks.ModBlocks;
import net.FoxyWoxy.gensiss2money.Core.Commands.MarketCommand;
import net.FoxyWoxy.gensiss2money.Core.Commands.MoneyCommand;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItemGroups;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Feature.Market.OrderBook;
import net.FoxyWoxy.gensiss2money.Feature.Market.MarketCatalog;
import net.FoxyWoxy.gensiss2money.Feature.Texture.MoneyTextures;
import net.fabricmc.api.ModInitializer;
import net.FoxyWoxy.gensiss2money.Feature.Rewards.*;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;

public class Genesiss2MONEY implements ModInitializer {

    @Override
    public void onInitialize() {
        ModItems.register();
        PolymerResourcePackUtils.addModAssets(ModItems.MOD_ID);
        MoneyConfig.load();
        DebugToggles.load();
        AdvancementRewards.load();
        MoneyRewards.init();
        MoneyCommand.init();
        MoneyTextures.load();
        ModBlocks.register();
        ModItemGroups.register();
        Balance.init();
        CraftingManager.init();
        DebugCommands.init();
        MarketCatalog.load();
        OrderBook.init();
        WorldStorage.init(); // loads the leaderboard + order book when a world starts
        MarketCommand.init();
    }
}