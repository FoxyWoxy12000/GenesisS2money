package net.FoxyWoxy.gensiss2money.mixin;

import net.FoxyWoxy.gensiss2money.Feature.Rewards.AdvancementRewards;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
public abstract class AdvancementTrackerMixin {
    @Shadow private ServerPlayer player;

    @Shadow public abstract AdvancementProgress getOrStartProgress(AdvancementHolder holder);

    @Inject(method = "award", at = @At("RETURN"))
    private void genesiss2$reward(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ()
                && holder.value().display().isPresent()
                && getOrStartProgress(holder).isDone()) {
            AdvancementRewards.onComplete(player, holder);
        }
    }
    @Inject(method = "revoke", at = @At("RETURN"))
    private void genesiss2$unreward(AdvancementHolder holder, String criterion, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() && !getOrStartProgress(holder).isDone()) {
            AdvancementRewards.onRevoke(player, holder);
        }
    }
}