package net.FoxyWoxy.gensiss2money;

import net.fabricmc.api.ModInitializer;
import net.FoxyWoxy.gensiss2money.money.*;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;

public class Genesiss2MONEY implements ModInitializer {

    @Override
    public void onInitialize() {
        ModItems.register();
        PolymerResourcePackUtils.addModAssets(ModItems.MOD_ID);
        MoneyRewards.init();
        MoneyCommand.init();
        MoneyTextures.load();
    }
}
