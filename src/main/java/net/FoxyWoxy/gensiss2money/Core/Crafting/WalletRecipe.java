package net.FoxyWoxy.gensiss2money.Core.Crafting;

import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.minecraft.world.item.Items;

public class WalletRecipe extends ModRecipe {
    public WalletRecipe() {
        super("wallet");

        layout("x,x,x",
                "z,y,z",
                "z,z,z");

        key('x', Items.GOLD_NUGGET);      // x = leather
        key('y', Items.PAPER);       // y = $1 bill
        key('z', Items.LEATHER);

        result(ModItems.WALLET, 1);
    }
}