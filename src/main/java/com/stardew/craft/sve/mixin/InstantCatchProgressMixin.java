package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.stardew.craft.fishing.server.FishingCatchProgress;
import com.stardew.craft.fishing.server.FishingSessionManager;
import com.stardew.craft.sve.ModItems;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Instant catches bypass the host's normal fishing completion path. Only
 * a delivered rod catch counts; beach forage, festival games and walnuts do not. */
@Mixin(value = FishingSessionManager.class, remap = false)
public abstract class InstantCatchProgressMixin {
    @WrapOperation(method = "finishInstantCatch", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/fishing/server/FishingSessionManager;giveOrDrop(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1, allow = 1)
    private void stardewcraftsve$recordDulse(ServerPlayer player, ItemStack stack, Operation<Void> give) {
        give.call(player, stack);
        if (stack.is(ModItems.DULSE_SEAWEED.get())) FishingCatchProgress.record(player, stack, stack.getCount());
    }
}
