package net.FoxyWoxy.gensiss2money.Core.Items;

import eu.pb4.polymer.core.api.item.PolymerItemGroupUtils;
import net.FoxyWoxy.gensiss2money.Core.Blocks.ModBlocks;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.CreativeModeTab;

public class ModItemGroups {
    public static void register() {
        CreativeModeTab tab = PolymerItemGroupUtils.builder()
                .title(Component.literal("GenesisS2 Money"))
                .icon(() -> ModItems.stack(Money.BILL_100, 1))
                .displayItems((parameters, output) -> {
                    output.accept(ModBlocks.ATM);
                    output.accept(ModItems.WALLET);
                    for (Money money : Money.values()) {
                        output.accept(ModItems.MONEY.get(money));
                    }
                })
                .build();
        PolymerItemGroupUtils.registerPolymerItemGroup(
                Identifier.fromNamespaceAndPath(ModItems.MOD_ID, "money"), tab);
    }
}
