package net.FoxyWoxy.gensiss2money.Feature.Rewards;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.FoxyWoxy.gensiss2money.Core.Items.ModItems;
import net.FoxyWoxy.gensiss2money.Core.Items.Money;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class MoneyRewards {
    private static final Gson GSON = new Gson();
    private static final Type TYPE = new TypeToken<Map<UUID, String>>() {}.getType();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("genesiss2_daily.json");
    private static Map<UUID, String> lastClaim = new HashMap<>();

    public static void init() {
        load();

        // daily login
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer p = handler.getPlayer();
            String today = LocalDate.now().toString();
            if (!today.equals(lastClaim.get(p.getUUID()))) {
                lastClaim.put(p.getUUID(), today);
                save();
                give(p, Money.BILL_5, 1);
                give(p, Money.QUARTER, 2);
            }
        });

        // random mob drop example
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof Monster
                    && source.getEntity() instanceof ServerPlayer p
                    && p.getRandom().nextFloat() < 0.05f) {
                give(p, Money.CENT, 1 + p.getRandom().nextInt(5));
            }
        });
    }

    public static void give(ServerPlayer player, Money m, int count) {
        ItemStack stack = ModItems.stack(m, count);
        player.getInventory().add(stack);
        if (!stack.isEmpty()) {
            player.drop(stack, false);
        }
    }

    private static void load() {
        try {
            if (Files.exists(FILE)) {
                Map<UUID, String> m = GSON.fromJson(Files.readString(FILE), TYPE);
                if (m != null) lastClaim = m;
            }
        } catch (IOException ignored) {}
    }

    private static void save() {
        try { Files.writeString(FILE, GSON.toJson(lastClaim)); } catch (IOException ignored) {}
    }
}