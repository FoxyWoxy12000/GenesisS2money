package net.FoxyWoxy.gensiss2money.Feature.GUI;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import eu.pb4.sgui.api.elements.GuiElementBuilder;
import eu.pb4.sgui.api.gui.SimpleGui;
import net.FoxyWoxy.gensiss2money.Core.Balance;
import net.FoxyWoxy.gensiss2money.Core.Blocks.AtmHolder;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.FoxyWoxy.gensiss2money.Core.Items.MoneyItem;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

public class MoneyConvertGUI extends SimpleGui {
    // same order as the Money enum
    private static final int[] SLOTS = {4, 5, 6, 7, 8, 14, 15, 16, 17, 23, 24, 25, 26};
    private static final int DEPOSIT_SLOT = 10;
    private static final int FLASH_TICKS = 60; // 3 seconds

    private final SimpleContainer deposit = new SimpleContainer(1);
    private final String name;
    private final boolean keepBalance;
    private final @Nullable AtmHolder screen; // null for the wallet
    private int flashLeft = 0;

    private DebugToggles.Feature feature() {
        return "ATM".equals(name) ? DebugToggles.Feature.ATM : DebugToggles.Feature.WALLET;
    }

    @Override
    public boolean open() {
        if (DebugToggles.check(getPlayer(), feature())) return super.open();
        if (screen != null) screen.show(AtmHolder.IDLE);
        return false;
    }

    public MoneyConvertGUI(ServerPlayer player, String name, boolean keepBalance, @Nullable AtmHolder screen) {
        super(MenuType.GENERIC_9x3, player, false);
        this.name = name;
        this.keepBalance = keepBalance;
        this.screen = screen;

        for (int i = 0; i < 27; i++) {
            setSlot(i, new GuiElementBuilder(Items.GRAY_STAINED_GLASS_PANE).hideTooltip());
        }

        setSlotRedirect(DEPOSIT_SLOT, new Slot(deposit, 0, 0, 0) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof MoneyItem;
            }
        });

        redraw();
    }

    private static String fmt(long cents) {
        return String.format("$%d.%02d", cents / 100, cents % 100);
    }

    private void play(SoundEvent sound, float volume, float pitch) {
        ServerPlayer p = getPlayer();
        if (!DebugToggles.isOn(DebugToggles.Feature.SOUNDS)) return;
        p.connection.send(new ClientboundSoundPacket(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.PLAYERS,
                p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }

    // ---- ATM screen text ----

    private Component restingText() {
        return Component.literal(getPlayer().getName().getString() + "\n" + fmt(Balance.get(getPlayer())));
    }

    private void flash(String text) {
        if (screen == null) return;
        screen.show(Component.literal(text));
        flashLeft = FLASH_TICKS;
    }

    // ---- drawing ----

    private void redraw() {
        long balance = Balance.get(getPlayer());
        setTitle(Component.literal(name + ": " + fmt(balance)));
        if (screen != null && flashLeft == 0) screen.show(restingText());

        for (Money money : Money.values()) {
            int slot = SLOTS[money.ordinal()];
            if (balance >= money.cents) {
                setSlot(slot, GuiElementBuilder.from(ModItems.stack(money, 1))
                        .setCallback(click -> withdraw(money, click.shift)));
            } else {
                // locked: black pane, still named
                setSlot(slot, new GuiElementBuilder(Items.BLACK_STAINED_GLASS_PANE)
                        .setName(Component.literal(money.displayName).withStyle(s -> s.withItalic(false)))
                        .addLoreLine(Component.literal("Not enough balance")
                                .withStyle(s -> s.withColor(ChatFormatting.GRAY).withItalic(false)))
                        .setCallback(() -> play(SoundEvents.VILLAGER_NO, 0.6f, 1.0f)));
            }
        }
    }

    // ---- money logic ----

    private void withdraw(Money money, boolean shift) {
        long available = Balance.get(getPlayer()) / money.cents; // how many we can afford
        if (available < 1) return;

        long taken = 0;

        if (shift) { // as many as we can afford AND fit
            ItemStack template = ModItems.stack(money, 1);
            long toTake = Math.min(available, roomFor(template));
            while (taken < toTake) {
                int n = (int) Math.min(toTake - taken, template.getMaxStackSize());
                getPlayer().getInventory().add(ModItems.stack(money, n));
                taken += n;
            }
        } else {     // one onto the mouse cursor
            ItemStack item = ModItems.stack(money, 1);
            ItemStack held = getPlayer().containerMenu.getCarried();
            if (held.isEmpty()) {
                getPlayer().containerMenu.setCarried(item);
                taken = 1;
            } else if (ItemStack.isSameItemSameComponents(held, item) && held.getCount() < held.getMaxStackSize()) {
                held.grow(1);
                taken = 1;
            }
        }

        if (taken == 0) { // nothing fit
            play(SoundEvents.VILLAGER_NO, 0.6f, 1.0f);
            return;
        }

        Balance.add(getPlayer(), -taken * money.cents); // only what they actually got
        play(SoundEvents.ITEM_PICKUP, 0.6f, 1.2f);
        redraw();
        flash("Withdrew\n" + fmt(taken * money.cents));
    }

    private void payOut() {
        long total = Balance.get(getPlayer());
        if (total <= 0) return;

        long left = total;
        Money[] all = Money.values();
        for (int i = all.length - 1; i >= 0; i--) { // biggest first
            Money money = all[i];
            long count = left / money.cents;
            left -= count * money.cents;
            while (count > 0) {
                int n = (int) Math.min(count, 50); // stack limit
                getPlayer().getInventory().placeItemBackInInventory(ModItems.stack(money, n));
                count -= n;
            }
        }
        Balance.add(getPlayer(), -total); // back to zero
        play(SoundEvents.ITEM_PICKUP, 0.8f, 1.0f);
    }

    // ---- sgui callbacks ----

    @Override
    public void onOpen() {
        play(SoundEvents.CHEST_OPEN, 0.5f, 1.2f);
    }

    @Override
    public void onTick() {
        if (!DebugToggles.allowed(getPlayer(), feature())) {
            close(); // switched off while open
            return;
        }
        if (flashLeft > 0 && --flashLeft == 0 && screen != null) {
            screen.show(restingText());
        }

        ItemStack stack = deposit.getItem(0);
        for (Money money : Money.values()) {
            if (stack.is(ModItems.MONEY.get(money))) {
                long value = (long) money.cents * stack.getCount();
                Balance.add(getPlayer(), value);
                deposit.setItem(0, ItemStack.EMPTY);
                play(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.4f);
                redraw();
                flash("Deposited\n" + fmt(value));
                return;
            }
        }
    }

    @Override
    public void onClose() {
        // anything not converted goes back
        getPlayer().getInventory().placeItemBackInInventory(deposit.removeItemNoUpdate(0));
        if (!keepBalance) payOut();
        if (screen != null) screen.show(AtmHolder.IDLE);
        play(SoundEvents.CHEST_CLOSE, 0.5f, 1.2f);
    }

    private int roomFor(ItemStack template) {
        int room = 0;
        var inv = getPlayer().getInventory();
        for (int i = 0; i < 36; i++) { // main inventory + hotbar
            ItemStack slot = inv.getItem(i);
            if (slot.isEmpty()) {
                room += template.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(slot, template)) {
                room += template.getMaxStackSize() - slot.getCount();
            }
        }
        return room;
    }
}