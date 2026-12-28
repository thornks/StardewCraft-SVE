package com.stardew.craft.sve.mixin;

import com.stardew.craft.animal.runtime.LivestockBrain;
import com.stardew.craft.animal.runtime.LivestockRecord;
import com.stardew.craft.building.runtime.BuildingRecord;
import com.stardew.craft.farm.FarmInstance;
import com.stardew.craft.sve.animal.CamelEntity;
import com.stardew.craft.sve.animal.GooseEntity;
import com.stardew.craft.sve.animal.SveFarmAnimalEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Let the host own feeding, friendship, buildings, following, and outdoor decisions. */
@Mixin(value = LivestockBrain.class, remap = false)
abstract class LivestockBrainMixin {
    @Shadow @Final private PathfinderMob entity;
    @Shadow protected abstract void clearFollow();

    @Inject(method = "eating", at = @At("HEAD"), cancellable = true)
    private void sve$grazingSignal(boolean active, CallbackInfo ci) {
        if (entity instanceof SveFarmAnimalEntity animal) {
            animal.setGrazing(active);
            ci.cancel();
        }
    }

    @Inject(method = "tickBite", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lcom/stardew/craft/animal/runtime/LivestockWorldData;put(Lcom/stardew/craft/animal/runtime/LivestockRecord;)V"))
    private void sve$biteAccepted(ServerLevel level, boolean asleep, CallbackInfo ci) {
        if (entity instanceof SveFarmAnimalEntity animal) animal.playBiteSound();
    }

    @Inject(method = "canBite", at = @At("RETURN"), cancellable = true)
    private void sve$neckReach(ServerLevel level, BlockPos patch, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue() && entity instanceof CamelEntity camel && camel.canReachGrass(level, patch)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void sve$waterMovement(CallbackInfo ci) {
        if (entity instanceof GooseEntity goose && goose.tickWater()) ci.cancel();
    }

    // This decision point follows feeding and returning home, and is never reached during a bite.
    @Inject(method = "follow", at = @At("HEAD"), cancellable = true)
    private void sve$seekBank(ServerLevel level, FarmInstance farm, BuildingRecord home, LivestockRecord animal,
                              boolean outside, CallbackInfoReturnable<Boolean> cir) {
        if (outside && entity instanceof GooseEntity goose && goose.seekWater(level, farm, home, animal)) {
            clearFollow();
            cir.setReturnValue(true);
        }
    }
}
