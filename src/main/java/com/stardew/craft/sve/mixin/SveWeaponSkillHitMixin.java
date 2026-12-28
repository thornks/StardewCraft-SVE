package com.stardew.craft.sve.mixin;

import com.stardew.craft.combat.ResolvedWeaponHit;
import com.stardew.craft.sve.combat.SveWeaponSkills;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Exact positive contacts cover native entities and the host's separately managed monster health. */
@Mixin(targets = "com.stardew.craft.combat.WeaponAppliedHitCoordinator", remap = false)
public abstract class SveWeaponSkillHitMixin {
    @Inject(method = "apply", at = @At("TAIL"), require = 1, allow = 1)
    private static void stardewcraftsve$confirmedSkillHit(ResolvedWeaponHit hit, CallbackInfo ci) {
        SveWeaponSkills.appliedHit(hit);
    }
}
