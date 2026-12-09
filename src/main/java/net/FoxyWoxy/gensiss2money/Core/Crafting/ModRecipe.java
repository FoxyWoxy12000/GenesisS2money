package net.FoxyWoxy.gensiss2money.Core.Crafting;

import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.minecraft.world.level.ItemLike;

import java.util.HashMap;
import java.util.Map;

public abstract class ModRecipe {
    private final String id;
    private String[] rows = new String[0];
    private final Map<Character, Ingredient> keys = new HashMap<>();
    private ItemStack result = ItemStack.EMPTY;

    /** @param id the recipe's name, e.g. "atm" becomes genesiss2money:atm */
    protected ModRecipe(String id) {
        this.id = id;
    }

    /** Rows of the crafting grid, e.g. "x,v,x". Commas and spaces are ignored, "_" is an empty slot. */
    protected void layout(String... lines) {
        rows = new String[lines.length];
        for (int i = 0; i < lines.length; i++) {
            rows[i] = lines[i].replace(",", "").replace(" ", "").replace('_', ' ');
        }
    }

    /** A letter that can be any one of these items. */
    protected void key(char letter, ItemLike... items) {
        keys.put(letter, Ingredient.of(items));
    }

    /** A letter that is one of your money items, e.g. key('y', Money.BILL_100). */
    protected void key(char letter, Money money) {
        keys.put(letter, Ingredient.of(ModItems.MONEY.get(money)));
    }

    protected void result(ItemLike item, int count) {
        result = new ItemStack(item, count);
    }

    public String id() {
        return id;
    }

    public RecipeHolder<?> build() {
        if (rows.length == 0 || rows.length > 3) {
            throw new IllegalStateException("layout needs 1 to 3 rows, got " + rows.length);
        }
        for (String row : rows) {
            if (row.length() != rows[0].length()) {
                throw new IllegalStateException("every row needs the same number of slots (\"" + row + "\")");
            }
        }
        if (rows[0].length() == 0 || rows[0].length() > 3) {
            throw new IllegalStateException("rows need 1 to 3 slots");
        }
        for (String row : rows) {
            for (char c : row.toCharArray()) {
                if (c != ' ' && !keys.containsKey(c)) {
                    throw new IllegalStateException("letter '" + c + "' is in the layout but has no key(...)");
                }
            }
        }
        if (result.isEmpty()) {
            throw new IllegalStateException("no result(...) set");
        }

        ShapedRecipePattern pattern = ShapedRecipePattern.of(keys, rows);
        ShapedRecipe recipe = new ShapedRecipe("", CraftingBookCategory.MISC, pattern, result.copy());
        ResourceKey<Recipe<?>> key = ResourceKey.create(Registries.RECIPE,
                Identifier.fromNamespaceAndPath(ModItems.MOD_ID, id));
        return new RecipeHolder<>(key, recipe);
    }
}