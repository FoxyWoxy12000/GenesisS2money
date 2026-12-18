package net.FoxyWoxy.gensiss2money.Feature.Market;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The list of items /sell, /buy and /shop deal in, with the void's prices.
 * Saved to config/genesiss2_market.json (created with defaults the first time) so you can tune it.
 * "sell" = what the void pays the player, "buy" = what the void charges, both in CENTS per item
 * (decimals allowed: 0.1 = a tenth of a cent). sell must be lower than buy.
 */
public final class MarketCatalog {
    private MarketCatalog() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_market.json");
    private static final Type TYPE = new TypeToken<List<Row>>() {}.getType();

    private static final class Row {
        String item;
        double sell;
        double buy;
        String category; // ORES, WOOD, STONE, EARTH, CRAFTED, DROPS or OTHER
        Row(String item, double sell, double buy, String category) {
            this.item = item; this.sell = sell; this.buy = buy; this.category = category;
        }
    }

    private static Map<String, MarketItem> items = new LinkedHashMap<>();

    public static void load() {
        List<Row> rows = null;
        try {
            if (Files.exists(FILE)) rows = GSON.fromJson(Files.readString(FILE), TYPE);
        } catch (IOException | RuntimeException e) {
            e.printStackTrace();
        }
        if (rows == null) {
            rows = defaults();
            try {
                Files.writeString(FILE, GSON.toJson(rows));
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        Map<String, MarketItem> loaded = new LinkedHashMap<>();
        for (Row r : rows) {
            if (r == null || r.item == null) continue;
            Identifier id = Identifier.tryParse(r.item.trim());
            Optional<Item> item = id == null ? Optional.empty() : BuiltInRegistries.ITEM.getOptional(id);
            if (item.isEmpty() || item.get() == Items.AIR) {
                System.err.println("[GenesisS2Money] market: unknown item '" + r.item + "', skipped");
                continue;
            }
            if (r.sell < 0 || r.buy <= r.sell) {
                System.err.println("[GenesisS2Money] market: " + r.item + " needs 0 <= sell < buy, skipped");
                continue;
            }
            Category cat = Category.parse(r.category);
            if (cat == null) cat = defaultCategory(id.toString()); // older files have no category column
            MarketItem mi = new MarketItem(id.toString(), item.get(), r.sell, r.buy, cat);
            if (!mi.canOrder()) {
                System.err.println("[GenesisS2Money] market: " + r.item + " sell/buy are too close for shop orders"
                        + " (needs a whole cent between them). It still works in /sell and /buy.");
            }
            loaded.put(mi.id(), mi);
        }
        items = loaded;
    }

    private static Category defaultCategory(String id) {
        for (Row d : defaults()) {
            if (d.item.equals(id)) return Category.parse(d.category);
        }
        return Category.OTHER;
    }

    public static Collection<MarketItem> all() { return items.values(); }

    public static MarketItem byId(String id) { return items.get(id); }

    public static MarketItem byItem(Item item) {
        return items.get(BuiltInRegistries.ITEM.getKey(item).toString());
    }

    // ---------------- defaults ----------------
    // Prices are cents per item. Rules the defaults follow, keep them if you edit the file:
    //  * infinite/farmable stuff (iron, emeralds, wood, stone, sand...) pays almost nothing but costs a lot
    //  * raw ore is 90% of the ingot, on both sides
    //  * a storage block is exactly 9x its ingot/gem (quartz block 4x), planks are 1/4 of a log
    //  * anything crafted from other listed items costs at least as much as its ingredients, so buying
    //    from the void and crafting/smelting/uncrafting can never turn a profit
    // Shapes (stairs, slabs, doors...), dyed blocks and rare blocks are left to player shops.

    /** Rewrites the file with the defaults (the old file is kept as genesiss2_market.json.bak) and reloads. */
    public static void resetToDefaults() {
        try {
            if (Files.exists(FILE)) {
                Files.copy(FILE, FILE.resolveSibling(FILE.getFileName() + ".bak"),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(FILE, GSON.toJson(defaults()));
        } catch (IOException e) {
            e.printStackTrace();
        }
        load();
    }

    private static List<Row> defaults() {
        List<Row> r = new ArrayList<>();

        // ---- ores & gems (ingot/gem, its block, block multiplier, raw ore + raw block)
        ore(r, "coal",         "coal_block",     9, null,         null,              3,   60);
        ore(r, "copper_ingot", "copper_block",   9, "raw_copper", "raw_copper_block", 2,   50);
        ore(r, "iron_ingot",   "iron_block",     9, "raw_iron",   "raw_iron_block",   1,   150);  // iron golem farms
        ore(r, "gold_ingot",   "gold_block",     9, "raw_gold",   "raw_gold_block",   2,   250);  // piglin farms
        ore(r, "redstone",     "redstone_block", 9, null,         null,              0.5, 30);   // witch farms
        ore(r, "lapis_lazuli", "lapis_block",    9, null,         null,              2,   40);
        ore(r, "quartz",       "quartz_block",   4, null,         null,              3,   50);
        ore(r, "diamond",      "diamond_block",  9, null,         null,              60,  1500);
        ore(r, "emerald",      "emerald_block",  9, null,         null,              2,   800);  // villager trading

        // ---- wood: logs, planks (1/4 of a log)
        for (String w : new String[]{"oak", "spruce", "birch", "jungle", "acacia", "dark_oak", "mangrove", "cherry", "pale_oak"}) {
            add(r, w + "_log", 0.5, 30);
            add(r, w + "_planks", 0.125, 7.5);
        }
        add(r, "crimson_stem", 0.5, 30);
        add(r, "crimson_planks", 0.125, 7.5);
        add(r, "warped_stem", 0.5, 30);
        add(r, "warped_planks", 0.125, 7.5);
        add(r, "bamboo_block", 0.5, 30);
        add(r, "bamboo_planks", 0.25, 15); // 1 block makes 2 planks

        // ---- stone
        add(r, "cobblestone", 0.1, 12);
        add(r, "stone", 0.15, 16);
        add(r, "stone_bricks", 0.2, 18);
        add(r, "granite", 0.1, 14);
        add(r, "diorite", 0.1, 14);
        add(r, "andesite", 0.1, 14);
        add(r, "cobbled_deepslate", 0.1, 15);
        add(r, "deepslate", 0.1, 15);
        add(r, "deepslate_bricks", 0.2, 20);
        add(r, "tuff", 0.1, 14);
        add(r, "calcite", 0.1, 14);
        add(r, "blackstone", 0.1, 14);
        add(r, "netherrack", 0.1, 8);
        add(r, "end_stone", 0.5, 40);
        add(r, "obsidian", 5, 300);

        // ---- earth, sand, clay, glass
        add(r, "dirt", 0.05, 4);
        add(r, "gravel", 0.2, 10);
        add(r, "sand", 0.2, 10);
        add(r, "red_sand", 0.2, 10);
        add(r, "sandstone", 0.8, 40);     // 4 sand
        add(r, "red_sandstone", 0.8, 40);
        add(r, "clay_ball", 0.25, 10);
        add(r, "clay", 1, 40);            // 4 clay balls
        add(r, "brick", 0.5, 12);
        add(r, "bricks", 2, 48);          // 4 bricks
        add(r, "glass", 0.3, 20);
        add(r, "white_wool", 1, 40);

        // ---- common drops
        add(r, "flint", 0.3, 10);
        add(r, "string", 0.3, 15);
        add(r, "feather", 0.2, 10);
        add(r, "bone", 0.3, 10);
        add(r, "leather", 1, 30);
        add(r, "gunpowder", 1, 40);
        add(r, "slime_ball", 0.33, 100);
        add(r, "slime_block", 2.7, 900);
        return r;
    }

    private static double round(double v) { return Math.round(v * 10000.0) / 10000.0; }

    private static final java.util.Set<String> STONE = java.util.Set.of("cobblestone", "stone", "stone_bricks", "granite",
            "diorite", "andesite", "cobbled_deepslate", "deepslate", "deepslate_bricks", "tuff","calcite", "blackstone",
            "netherrack", "end_stone", "obsidian");
    private static final java.util.Set<String> EARTH = java.util.Set.of("dirt", "gravel", "sand", "red_sand", "sandstone",
            "red_sandstone", "clay_ball", "clay");
    private static final java.util.Set<String> CRAFTED = java.util.Set.of("brick", "bricks", "glass", "white_wool");
    private static final java.util.Set<String> DROPS = java.util.Set.of("flint", "string", "feather", "bone", "leather", "gunpowder","slime_ball","slime_block");

    /** Category for the built-in defaults (anything not listed here is an ore/gem or one of its blocks). */
    private static Category guess(String id) {
        if (id.endsWith("_log") || id.endsWith("_stem") || id.endsWith("_planks") || id.equals("bamboo_block")) return Category.WOOD;
        if (STONE.contains(id)) return Category.STONE;
        if (EARTH.contains(id)) return Category.EARTH;
        if (CRAFTED.contains(id)) return Category.CRAFTED;
        if (DROPS.contains(id)) return Category.DROPS;
        return Category.ORES;
    }

    private static void add(List<Row> rows, String id, double sell, double buy) {
        rows.add(new Row(id.contains(":") ? id : "minecraft:" + id, round(sell), round(buy), guess(id).name()));
    }

    /** An ingot/gem, its storage block (x multiplier), and optionally the raw ore (90%) with its block. */
    private static void ore(List<Row> rows, String item, String block, int blockMul,
                            String raw, String rawBlock, double sell, double buy) {
        add(rows, item, sell, buy);
        add(rows, block, sell * blockMul, buy * blockMul);
        if (raw != null) {
            add(rows, raw, sell * 0.9, buy * 0.9);
            add(rows, rawBlock, sell * 0.9 * 9, buy * 0.9 * 9);
        }
    }
}