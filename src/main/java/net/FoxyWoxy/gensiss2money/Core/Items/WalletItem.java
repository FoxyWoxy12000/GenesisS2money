package net.FoxyWoxy.gensiss2money.Core.Items;

import eu.pb4.polymer.core.api.item.PolymerItem;
import eu.pb4.polymer.resourcepack.api.PolymerResourcePackUtils;
import net.FoxyWoxy.gensiss2money.Core.Balance;
import net.FoxyWoxy.gensiss2money.Core.MoneyConfig;
import net.FoxyWoxy.gensiss2money.Feature.GUI.MoneyConvertGUI;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import xyz.nucleoid.packettweaker.PacketContext;

public class WalletItem extends Item implements PolymerItem {
    private final Component displayName;
    public static final String itemDisplayName = "Wallet";

    public WalletItem(String displayName, Properties properties) {
        super(properties);
        this.displayName = Component.literal(displayName).withStyle(s -> s.withItalic(false));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            new MoneyConvertGUI(serverPlayer, "Wallet", MoneyConfig.keepBalanceWallet, null).open();
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public Item getPolymerItem(ItemStack stack, PacketContext context) {
        return Items.RECOVERY_COMPASS;
    }

    @Override
    public Identifier getPolymerItemModel(ItemStack stack, PacketContext context) {
        if (!PolymerResourcePackUtils.hasMainPack(context)) {
            return Identifier.withDefaultNamespace("book"); // no pack: book
        }
        ServerPlayer player = context.getPlayer();
        boolean hasMoney = player != null && Balance.get(player) > 0;
        return Identifier.fromNamespaceAndPath(ModItems.MOD_ID, hasMoney ? "wallet" : "wallet_empty");
    }
    @Override
    public ItemStack getPolymerItemStack(ItemStack stack, TooltipFlag flag, PacketContext ctx) {
        ItemStack out = PolymerItem.super.getPolymerItemStack(stack, flag, ctx);
        out.set(DataComponents.CUSTOM_NAME, displayName);
        return out;
    }
}