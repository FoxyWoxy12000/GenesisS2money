package net.FoxyWoxy.gensiss2money.Core.Items;

import eu.pb4.polymer.core.api.item.PolymerItem;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.FoxyWoxy.gensiss2money.Feature.Texture.MoneyTextures;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import org.jspecify.annotations.Nullable;
import xyz.nucleoid.packettweaker.PacketContext;

public class MoneyItem extends Item implements PolymerItem {
    private final Identifier customModel;
    private final Identifier vanillaModel;
    private final Component displayName;

    public MoneyItem(Properties properties, Identifier customModel, Identifier vanillaModel, String displayName) {
        super(properties);
        this.customModel = customModel;
        this.vanillaModel = vanillaModel;
        this.displayName = Component.literal(displayName).withStyle(s -> s.withItalic(false));
    }

    @Override
    public Item getPolymerItem(ItemStack stack, PacketContext ctx) {
        return Items.RECOVERY_COMPASS;
    }

    @Override
    public @Nullable Identifier getPolymerItemModel(ItemStack stack, PacketContext ctx) {
        if (!PolymerResourcePackUtils.hasMainPack(ctx)) return vanillaModel;
        return Identifier.fromNamespaceAndPath(customModel.getNamespace(),
                customModel.getPath() + "_" + MoneyTextures.get().id);
    }

    @Override
    public ItemStack getPolymerItemStack(ItemStack stack, TooltipFlag flag, PacketContext ctx) {
        ItemStack out = PolymerItem.super.getPolymerItemStack(stack, flag, ctx);
        out.set(DataComponents.MAX_STACK_SIZE, 50);
        out.set(DataComponents.CUSTOM_NAME, displayName);
        if (!PolymerResourcePackUtils.hasMainPack(ctx)) {
            out.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        }
        return out;
    }
}