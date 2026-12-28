package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.stardew.craft.manager.FruitTreeGrowthManager;
import com.stardew.craft.sve.tree.SveFruitTreeLightning;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(value = FruitTreeGrowthManager.class, remap = false)
abstract class FruitTreeGrowthManagerMixin {
    // This is after lightning rods and terrain rolls, including when no host trees exist.
    @Inject(method = "strikeRandomMatureTree", cancellable = true,
            at = @At(value = "INVOKE", target = "Ljava/util/List;isEmpty()Z"))
    private void sve$includeMatureTrees(ServerLevel level, RandomSource random, CallbackInfoReturnable<BlockPos> cir,
                                        @Local(ordinal = 0) List<BlockPos> candidates) {
        BlockPos struck = SveFruitTreeLightning.tryStrike(level, random, candidates.size());
        if (struck != null) cir.setReturnValue(struck);
    }
}
