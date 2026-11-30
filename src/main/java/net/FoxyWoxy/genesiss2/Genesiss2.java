package net.FoxyWoxy.genesiss2;

import net.fabricmc.api.ModInitializer;
import net.FoxyWoxy.genesiss2.money.*;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;

public class Genesiss2 implements ModInitializer {

    @Override
    public void onInitialize() {
        ModItems.register();
        PolymerResourcePackUtils.addModAssets(ModItems.MOD_ID);
        MoneyRewards.init();
        MoneyCommand.init();
        MoneyTextures.load();
    }
}
