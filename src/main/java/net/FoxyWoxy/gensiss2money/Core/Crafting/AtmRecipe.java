package net.FoxyWoxy.gensiss2money.Core.Crafting;

import net.FoxyWoxy.gensiss2money.Core.Blocks.ModBlocks;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.minecraft.world.item.Items;

public class AtmRecipe extends ModRecipe {
    public AtmRecipe() {
        super("atm");

        layout("b,g,b",
                     "d,B,d",
                     "r,p,r");

       key('b', Items.STONE_BUTTON);
       key('B', Items.REDSTONE_BLOCK);
       key('r', Items.REDSTONE);
       key('p', Items.PAPER);
       key('d', Items.IRON_DOOR);
       key('g', Items.GLASS);

        result(ModBlocks.ATM, 1);
    }
}