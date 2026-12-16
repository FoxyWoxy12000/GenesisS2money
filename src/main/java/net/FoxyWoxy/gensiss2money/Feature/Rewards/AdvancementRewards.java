package net.FoxyWoxy.gensiss2money.Feature.Rewards;

import net.FoxyWoxy.gensiss2money.Core.DebugToggles;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.FoxyWoxy.gensiss2money.Core.Cash;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/**
 * How much each advancement pays, in cents.
 * The defaults below are written to config/genesiss2_advancements.json the first time the game runs.
 * Edit any number in that file (0 = pays nothing). Advancements that aren't in the file
 * (modded ones) pay by type: task 100, goal 500, challenge 2000.
 */
public final class AdvancementRewards {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type TYPE = new TypeToken<Map<String, Integer>>() {}.getType();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_advancements.json");

    private static final Map<String, Integer> DEFAULTS = new TreeMap<>();
    private static Map<String, Integer> table = new TreeMap<>(DEFAULTS);

    private static void put(int cents, String... paths) {
        for (String p : paths) DEFAULTS.put("minecraft:" + p, cents);
    }

    static {
        // $1.00 - first steps
        put(100, "story/mine_stone", "story/upgrade_tools", "story/smelt_iron", "story/obtain_armor",
                "story/lava_bucket", "story/iron_tools",
                "husbandry/plant_seed", "husbandry/breed_an_animal", "husbandry/safely_harvest_honey",
                "adventure/sleep_in_bed", "adventure/shoot_arrow");

        // $2.50 - easy (Monster Hunter lives here)
        put(250, "adventure/kill_a_mob", "story/deflect_arrow", "story/form_obsidian",
                "husbandry/tame_an_animal", "husbandry/fishy_business", "husbandry/make_a_sign_glow",
                "husbandry/wax_on", "husbandry/wax_off", "husbandry/axolotl_in_a_bucket",
                "husbandry/tadpole_in_a_bucket", "husbandry/ride_a_boat_with_a_goat", "husbandry/silk_touch_nest",
                "adventure/trade", "adventure/honey_block_slide", "adventure/ol_betsy",
                "adventure/walk_on_powder_snow_with_leather_boots");

        // $5.00 - mid game
        put(500, "story/mine_diamond", "story/enter_the_nether", "story/enchant_item",
                "adventure/summon_iron_golem", "adventure/lightning_rod_with_villager_no_fire",
                "adventure/throw_trident", "adventure/spyglass_at_parrot",
                "husbandry/allay_deliver_item_to_player", "husbandry/allay_deliver_cake_to_note_block",
                "husbandry/kill_axolotl_target", "husbandry/tactical_fishing",
                "nether/obtain_crying_obsidian", "nether/distract_piglin", "nether/ride_strider");

        // $10.00 - takes some effort
        put(1000, "adventure/trade_at_world_height", "adventure/spyglass_at_ghast", "adventure/totem_of_undying",
                "adventure/fall_from_world_height", "adventure/avoid_vibration", "adventure/salvage_sherd",
                "adventure/read_power_of_chiseled_bookshelf", "adventure/brush_armadillo",
                "adventure/trim_with_any_armor_pattern", "adventure/play_jukebox_in_meadows",
                "adventure/kill_mob_near_sculk_catalyst",
                "nether/obtain_ancient_debris", "nether/fast_travel", "nether/find_bastion", "nether/find_fortress",
                "nether/return_to_sender", "nether/use_lodestone", "nether/loot_bastion",
                "nether/get_wither_skull", "nether/obtain_blaze_rod", "nether/brew_potion",
                "husbandry/obtain_sniffer_egg", "husbandry/feed_snifflet", "husbandry/plant_any_sniffer_seed",
                "husbandry/repair_wolf_armor");

        // $20.00 - big milestones
        put(2000, "story/shiny_gear", "story/cure_zombie_villager", "story/follow_ender_eye", "story/enter_the_end",
                "adventure/spyglass_at_dragon", "adventure/voluntary_exile", "adventure/who_needs_rockets",
                "adventure/lighten_up", "adventure/under_lock_and_key", "adventure/revaulting",
                "adventure/craft_decorated_pot_using_only_sherds", "adventure/crafters_crafting_crafters",
                "adventure/minecraft_trials_edition", "adventure/whos_the_pillager_now",
                "adventure/very_very_frightening",
                "nether/charge_respawn_anchor", "nether/ride_strider_in_overworld_lava", "nether/uneasy_alliance",
                "end/find_end_city", "end/enter_end_gateway", "end/dragon_breath",
                "husbandry/froglights", "husbandry/whole_pack", "husbandry/leash_all_frog_variants");

        // $50.00 - hard
        put(5000, "adventure/hero_of_the_village", "adventure/sniper_duel", "adventure/bullseye",
                "adventure/blowback", "adventure/arbalistic",
                "adventure/trim_with_all_exclusive_armor_patterns",
                "nether/explore_nether", "nether/create_beacon",
                "end/levitate",
                "husbandry/balanced_diet", "husbandry/bred_all_animals");

        // $75 and up - endgame
        put(7500, "end/respawn_dragon", "husbandry/complete_catalogue", "husbandry/obtain_netherite_hoe");
        put(10000, "nether/netherite_armor", "adventure/overoverkill");   // $100
        put(15000, "nether/summon_wither", "nether/all_potions");          // $150
        put(20000, "end/dragon_egg");                                      // $200
        put(25000, "end/elytra", "adventure/kill_all_mobs");               // $250
        put(30000, "nether/create_full_beacon", "adventure/adventuring_time"); // $300
        put(50000, "end/kill_dragon", "nether/all_effects");               // $500
    }

    /** Call once at startup (after the config folder exists). */
    public static void load() {
        table = new TreeMap<>(DEFAULTS);
        try {
            if (Files.exists(FILE)) {
                Map<String, Integer> edited = GSON.fromJson(Files.readString(FILE), TYPE);
                if (edited != null) table.putAll(edited); // your edits win over defaults
            }
            Files.writeString(FILE, GSON.toJson(table)); // keeps new defaults appearing in the file
        } catch (IOException | RuntimeException e) {
            // a typo in the json shouldn't crash the server; defaults stay and the file is left alone
            e.printStackTrace();
        }
    }

    public static int cents(AdvancementHolder holder, DisplayInfo info) {
        Integer v = table.get(holder.id().toString());
        if (v != null) return v;
        return switch (info.getType()) {
            case CHALLENGE -> 2000;
            case GOAL -> 500;
            default -> 100;
        };
    }

    /** The price of an advancement, or 0 if it doesn't pay (tab roots, recipe unlocks, price 0). */
    public static int centsFor(AdvancementHolder holder) {
        if (holder.value().parent().isEmpty()) return 0;
        DisplayInfo info = holder.value().display().orElse(null);
        if (info == null) return 0;
        return Math.max(0, cents(holder, info));
    }

    /** Called by the mixin the moment an advancement is completed. */
    public static void onComplete(ServerPlayer player, AdvancementHolder holder) {
        Leaderboard.syncAdvancements(player); // recheck first: drop credit for anything revoked since

        int cents = centsFor(holder);
        if (cents <= 0 || !DebugToggles.allowed(player, DebugToggles.Feature.ADVANCEMENT_REWARDS)) return;
        DisplayInfo info = holder.value().display().get();

        Cash.pay(player, cents);
        Leaderboard.recordAdvancement(player, holder.id().toString(), cents);
        Cash.play(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.0f);
        player.displayClientMessage(Component.literal("+" + Cash.fmt(cents) + " for ")
                .append(info.getTitle()).withStyle(ChatFormatting.GOLD), true); // action bar
    }

    /** Called by the mixin when an advancement is revoked. */
    public static void onRevoke(ServerPlayer player, AdvancementHolder holder) {
        Leaderboard.revokeAdvancement(player, holder.id().toString());
    }
}