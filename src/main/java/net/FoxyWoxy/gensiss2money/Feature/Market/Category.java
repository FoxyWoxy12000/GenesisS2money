package net.FoxyWoxy.gensiss2money.Feature.Market;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Tabs in the /sell, /buy and /shop screens. Each item in genesiss2_market.json has a "category" using these names. */
public enum Category {
    ORES("Ores & Gems", Items.DIAMOND),
    WOOD("Wood", Items.OAK_LOG),
    STONE("Stone", Items.COBBLESTONE),
    EARTH("Earth & Clay", Items.GRASS_BLOCK),
    CRAFTED("Bricks, Glass & Wool", Items.BRICKS),
    DROPS("Mob Drops", Items.BONE),
    OTHER("Other", Items.CHEST);

    public final String label;
    public final Item icon;

    Category(String label, Item icon) {
        this.label = label;
        this.icon = icon;
    }

    /** Reads a name like "wood" or "ORES" (any case). Returns null if it isn't a category. */
    public static Category parse(String s) {
        if (s == null) return null;
        for (Category c : values()) if (c.name().equalsIgnoreCase(s.trim())) return c;
        return null;
    }
}