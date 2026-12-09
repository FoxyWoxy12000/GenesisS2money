package net.FoxyWoxy.gensiss2money.Core.Items;

import eu.pb4.polymer.core.api.item.PolymerItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import xyz.nucleoid.packettweaker.PacketContext;

public class AtmItem extends BlockItem implements PolymerItem {
    private Component displayName;

    public AtmItem(Block block, Properties properties, String displayName) {
        super(block, properties);
        this.displayName = Component.literal(displayName).withStyle(s -> s.withItalic(false));
    }

    @Override
    public Item getPolymerItem(ItemStack stack, PacketContext context) {
        return Items.RECOVERY_COMPASS;
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack stack, TooltipFlag flag, PacketContext ctx) {
        ItemStack out = PolymerItem.super.getPolymerItemStack(stack, flag, ctx);
        out.set(DataComponents.CUSTOM_NAME, displayName);
        return out;
    }

    @Override
    public Identifier getPolymerItemModel(ItemStack stack, PacketContext context) {
        return Identifier.fromNamespaceAndPath("genesiss2money", "atm");
    }
}
