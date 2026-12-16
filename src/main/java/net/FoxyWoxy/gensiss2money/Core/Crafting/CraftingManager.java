package net.FoxyWoxy.gensiss2money.Core.Crafting;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

public final class CraftingManager {
    private static final Logger LOGGER = LoggerFactory.getLogger("genesiss2money");
    private static List<RecipeHolder<?>> added = List.of();

    private CraftingManager() {}

    /** Add new recipes here. */
    private static List<ModRecipe> recipes() {
        return List.of(
                new AtmRecipe(),
                new WalletRecipe()
        );
    }

    public static void init() {
        // unlock our recipes when a player joins
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!added.isEmpty()) handler.getPlayer().awardRecipes(added);
        });

        // and for everyone online after /reload, since reloading rebuilds the recipe list
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            if (added.isEmpty()) return;
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                p.awardRecipes(added);
            }
        });
    }

    /** Called by the mixin: returns the vanilla recipes plus ours. */
    public static RecipeMap addTo(RecipeMap original) {
        if (!DebugToggles.isOn(DebugToggles.Feature.CRAFTING)) {
            added = List.of();
            return original;
        }
        List<RecipeHolder<?>> all = new ArrayList<>(original.values());
        List<RecipeHolder<?>> mine = new ArrayList<>();

        for (ModRecipe recipe : recipes()) {
            try {
                mine.add(recipe.build());
            } catch (RuntimeException e) {
                LOGGER.error("Recipe '{}' was skipped: {}", recipe.id(), e.getMessage());
            }
        }

        all.addAll(mine);
        added = mine;
        return RecipeMap.create(all);
    }
}