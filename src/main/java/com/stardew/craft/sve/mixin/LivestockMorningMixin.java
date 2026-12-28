package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.stardew.craft.animal.runtime.LivestockRecord;
import com.stardew.craft.sve.animal.GooseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Match SC's duck rule when players go to bed during a crossing, before the next AI tick. */
@Mixin(targets = "com.stardew.craft.animal.runtime.LivestockMorning", remap = false)
abstract class LivestockMorningMixin {
    @WrapOperation(method = "settle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/PathfinderMob;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private static BlockPos sve$lastLanding(PathfinderMob entity, Operation<BlockPos> position,
                                           @Local LivestockRecord animal) {
        if (entity instanceof GooseEntity goose && goose.isAfloat(animal) && animal.location() != null) {
            return animal.location().position();
        }
        return position.call(entity);
    }
}
