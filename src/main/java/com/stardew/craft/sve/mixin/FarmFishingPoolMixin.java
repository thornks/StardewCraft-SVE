package com.stardew.craft.sve.mixin;

import com.stardew.craft.fishing.data.FishingDataManager;
import com.stardew.craft.sve.SveFarmFishing;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Adds SVE after the host has already resolved a successful farm LOCATION_FISH roll. */
@Mixin(value = FishingDataManager.class, remap = false)
public abstract class FarmFishingPoolMixin {
    @Inject(method = "resolveFishingLookupKeys(ZZLjava/util/List;)Ljava/util/List;", at = @At("TAIL"),
            cancellable = true, require = 1, allow = 1)
    private static void stardewcraftsve$inheritLocation(boolean fair, boolean ice, List<String> regular,
                                                       CallbackInfoReturnable<List<String>> cir) {
        List<String> original = cir.getReturnValue();
        List<String> extended = SveFarmFishing.extendLookupKeys(fair, ice, original);
        if (extended != original) cir.setReturnValue(extended);
    }
}
