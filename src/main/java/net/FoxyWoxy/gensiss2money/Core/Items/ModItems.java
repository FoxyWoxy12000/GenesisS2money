package net.FoxyWoxy.gensiss2money.Core.Items;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.Map;

public class ModItems {
    // must match "id" in fabric.mod.json and the folder name under assets/
    public static final String MOD_ID = "genesiss2money";

    public static final Map<Money, Item> MONEY = new EnumMap<>(Money.class);
    public static Item WALLET;

    public static void register() {
        for (Money m : Money.values()) {
            Identifier id = Identifier.fromNamespaceAndPath(MOD_ID, m.id);
            ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);

            Item.Properties props = new Item.Properties()
                    .setId(key)
                    .stacksTo(50)
                    .component(DataComponents.ITEM_NAME, Component.literal(m.displayName));

            Item item = new MoneyItem(props, id, Identifier.withDefaultNamespace(m.vanillaModel), m.displayName);
            Registry.register(BuiltInRegistries.ITEM, key, item);
            MONEY.put(m, item);
        }

        ResourceKey<Item> walletKey = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(MOD_ID, "wallet"));
        WALLET = Registry.register(BuiltInRegistries.ITEM, walletKey, new WalletItem(WalletItem.itemDisplayName,new Item.Properties()
                .setId(walletKey)
                .stacksTo(1)
                .component(DataComponents.ITEM_NAME, Component.literal(WalletItem.itemDisplayName))));
    }

    public static ItemStack stack(Money m, int count) {
        return new ItemStack(MONEY.get(m), count);
    }
}