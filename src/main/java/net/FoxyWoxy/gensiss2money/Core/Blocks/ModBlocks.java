package net.FoxyWoxy.gensiss2money.Core.Blocks;

import net.FoxyWoxy.gensiss2money.Core.Items.AtmItem;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;

public class ModBlocks {
    public static Block ATM;
    public static String displayName = "ATM";

    public static void register() {
        Identifier id = Identifier.fromNamespaceAndPath(ModItems.MOD_ID, "atm");
        ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
        ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);

        ATM = Registry.register(BuiltInRegistries.BLOCK, blockKey, new AtmBlock(BlockBehaviour.Properties.of()
                .setId(blockKey)
                .strength(5.0f, 6.0f)
                .requiresCorrectToolForDrops()
                .sound(Blocks.IRON_BLOCK.defaultBlockState().getSoundType())
                .noOcclusion()
                .pushReaction(PushReaction.BLOCK)));

        Registry.register(BuiltInRegistries.ITEM, itemKey, new AtmItem(ATM, new Item.Properties()
                .setId(itemKey)
                .useBlockDescriptionPrefix()
                .component(DataComponents.ITEM_NAME, Component.literal("ATM")),
                "ATM"));
    }
}
