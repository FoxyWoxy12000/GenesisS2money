package net.FoxyWoxy.gensiss2money.Feature.GUI;

import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Balance;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.FoxyWoxy.gensiss2money.Core.Items.MoneyItem;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class MoneyConvertGUI extends SimpleGui {
    // same order as the Money enum
    private static final int[] SLOTS = {4, 5, 6, 7, 8, 14, 15, 16, 17, 23, 24, 25, 26};
    private static final int DEPOSIT_SLOT = 10;

    private final SimpleContainer deposit = new SimpleContainer(1);
    private final String name;

    public MoneyConvertGUI(ServerPlayer player, String name) {
        super(MenuType.GENERIC_9x3, player, false);
        this.name = name;

        for (int i = 0; i < 27; i++) {
            setSlot(i, new GuiElementBuilder(Items.LIGHT_GRAY_STAINED_GLASS).hideTooltip());
        }

        setSlotRedirect(DEPOSIT_SLOT, new Slot(deposit, 0, 0, 0) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof MoneyItem;
            }
        });

        redraw();
    }

    private void redraw() {
        long balance = Balance.get(getPlayer());
        setTitle(Component.literal(String.format("%s: $%d.%02d", name, balance / 100, balance % 100)));

        for (Money money : Money.values()) {
            int slot = SLOTS[money.ordinal()];
            if (balance >= money.cents) {
                setSlot(slot, GuiElementBuilder.from(ModItems.stack(money, 1))
                        .setCallback(click -> withdraw(money, click.shift)));
            } else {
                setSlot(slot, new GuiElementBuilder(Items.GRAY_STAINED_GLASS).hideTooltip());
            }
        }
    }

    private void withdraw(Money money, boolean shift) {
        if (Balance.get(getPlayer()) < money.cents) return;
        ItemStack item = ModItems.stack(money, 1);

        if (shift) { // straight to inventory
            if (!getPlayer().getInventory().add(item)) return;
        } else {     // onto the mouse cursor
            ItemStack held = getPlayer().containerMenu.getCarried();
            if (held.isEmpty()) {
                getPlayer().containerMenu.setCarried(item);
            } else if (ItemStack.isSameItemSameComponents(held, item) && held.getCount() < held.getMaxStackSize()) {
                held.grow(1);
            } else {
                return;
            }
        }

        Balance.add(getPlayer(), -money.cents); // only after they got it
        redraw();
    }

    @Override
    public void onTick() {
        ItemStack stack = deposit.getItem(0);
        for (Money money : Money.values()) {
            if (stack.is(ModItems.MONEY.get(money))) {
                Balance.add(getPlayer(), (long) money.cents * stack.getCount());
                deposit.setItem(0, ItemStack.EMPTY);
                redraw();
                return;
            }
        }
    }

    @Override
    public void onClose() {
        // anything not converted goes back
        getPlayer().getInventory().placeItemBackInInventory(deposit.removeItemNoUpdate(0));
    }
}