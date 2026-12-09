package net.FoxyWoxy.gensiss2money.Core.Items;

import eu.pb4.polymer.core.api.item.PolymerItem;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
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

    @Override
    public boolean isIgnoringBlockInteractionPlaySoundExceptedEntity(BlockState state, ServerPlayer player,
            InteractionHand hand, ItemStack stack, ServerLevel world, BlockHitResult hit) {
        return true;
    }
}
