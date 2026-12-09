package net.FoxyWoxy.gensiss2money.Feature.Rewards;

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
 * (modded ones) pay by type: task 50, goal 200, challenge 500.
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
        // $0.50 - first steps
        put(50, "story/mine_stone", "story/upgrade_tools", "story/smelt_iron", "story/obtain_armor",
                "story/lava_bucket", "story/iron_tools",
                "husbandry/plant_seed", "husbandry/breed_an_animal", "husbandry/safely_harvest_honey",
                "adventure/sleep_in_bed", "adventure/shoot_arrow");

        // $1.00 - easy
        put(100, "story/deflect_arrow", "story/form_obsidian",
                "husbandry/tame_an_animal", "husbandry/fishy_business", "husbandry/make_a_sign_glow",
                "husbandry/wax_on", "husbandry/wax_off", "husbandry/axolotl_in_a_bucket",
                "husbandry/tadpole_in_a_bucket", "husbandry/ride_a_boat_with_a_goat", "husbandry/silk_touch_nest",
                "adventure/trade", "adventure/honey_block_slide", "adventure/ol_betsy",
                "adventure/walk_on_powder_snow_with_leather_boots");

        // $2.00 - Monster Hunter and friends
        put(200, "adventure/kill_a_mob", "story/mine_diamond", "story/enter_the_nether", "story/enchant_item",
                "adventure/summon_iron_golem", "adventure/lightning_rod_with_villager_no_fire",
                "adventure/throw_trident", "adventure/spyglass_at_parrot",
                "husbandry/allay_deliver_item_to_player", "husbandry/allay_deliver_cake_to_note_block",
                "husbandry/kill_axolotl_target", "husbandry/tactical_fishing",
                "nether/obtain_crying_obsidian", "nether/distract_piglin", "nether/ride_strider");

        // $3.00 - takes some effort
        put(300, "adventure/trade_at_world_height", "adventure/spyglass_at_ghast", "adventure/totem_of_undying",
                "adventure/fall_from_world_height", "adventure/avoid_vibration", "adventure/salvage_sherd",
                "adventure/read_power_of_chiseled_bookshelf", "adventure/brush_armadillo",
                "adventure/trim_with_any_armor_pattern", "adventure/play_jukebox_in_meadows",
                "adventure/kill_mob_near_sculk_catalyst",
                "nether/obtain_ancient_debris", "nether/fast_travel", "nether/find_bastion", "nether/find_fortress",
                "nether/return_to_sender", "nether/use_lodestone", "nether/loot_bastion",
                "nether/get_wither_skull", "nether/obtain_blaze_rod", "nether/brew_potion",
                "husbandry/obtain_sniffer_egg", "husbandry/feed_snifflet", "husbandry/plant_any_sniffer_seed",
                "husbandry/repair_wolf_armor");

        // $5.00 - big milestones
        put(500, "story/shiny_gear", "story/cure_zombie_villager", "story/follow_ender_eye", "story/enter_the_end",
                "adventure/spyglass_at_dragon", "adventure/voluntary_exile", "adventure/who_needs_rockets",
                "adventure/lighten_up", "adventure/under_lock_and_key", "adventure/revaulting",
                "adventure/craft_decorated_pot_using_only_sherds", "adventure/crafters_crafting_crafters",
                "adventure/minecraft_trials_edition", "adventure/whos_the_pillager_now",
                "adventure/very_very_frightening",
                "nether/charge_respawn_anchor", "nether/ride_strider_in_overworld_lava", "nether/uneasy_alliance",
                "end/find_end_city", "end/enter_end_gateway", "end/dragon_breath",
                "husbandry/froglights", "husbandry/whole_pack", "husbandry/leash_all_frog_variants");

        // $10.00 - hard
        put(1000, "adventure/hero_of_the_village", "adventure/sniper_duel", "adventure/bullseye",
                "adventure/blowback", "adventure/arbalistic", "adventure/overoverkill",
                "adventure/trim_with_all_exclusive_armor_patterns",
                "nether/netherite_armor", "nether/explore_nether", "nether/create_beacon",
                "end/respawn_dragon", "end/levitate",
                "husbandry/balanced_diet", "husbandry/obtain_netherite_hoe",
                "husbandry/bred_all_animals", "husbandry/complete_catalogue");

        // $15.00 - boss fights
        put(1500, "nether/summon_wither", "end/kill_dragon");

        // $20-30 - very hard
        put(2000, "nether/all_potions", "end/dragon_egg");
        put(3000, "nether/create_full_beacon", "adventure/kill_all_mobs", "adventure/adventuring_time");

        // $50.00 - the limit
        put(5000, "end/elytra", "nether/all_effects");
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
            case CHALLENGE -> 500;
            case GOAL -> 200;
            default -> 50;
        };
    }

    /** Called by the mixin the moment an advancement is completed. */
    public static void onComplete(ServerPlayer player, AdvancementHolder holder) {
        if (holder.value().parent().isEmpty()) return; // tab roots aren't real advancements
        DisplayInfo info = holder.value().display().orElse(null);
        if (info == null) return; // recipe unlocks etc.

        int cents = cents(holder, info);
        if (cents <= 0) return;

        Cash.pay(player, cents);
        Cash.play(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 0.6f, 1.0f);
        player.displayClientMessage(Component.literal("+" + Cash.fmt(cents) + " for ")
                .append(info.getTitle()).withStyle(ChatFormatting.GOLD), true); // action bar
    }
}
