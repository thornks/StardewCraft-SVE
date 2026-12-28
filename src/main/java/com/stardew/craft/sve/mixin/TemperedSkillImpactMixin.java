package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.stardew.craft.combat.ResolvedWeaponHit;
import com.stardew.craft.combat.network.MeleeImpactPayload;
import com.stardew.craft.sve.SveWeaponData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The host's skill-impact selector recognizes the source sword and dagger only. */
@Mixin(targets = "com.stardew.craft.combat.MeleeHitPresentation", remap = false)
public abstract class TemperedSkillImpactMixin {
    @WrapOperation(method = "emit", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/combat/MeleeHitPresentation;select(Ljava/lang/String;Ljava/lang/String;ZZ)Lcom/stardew/craft/combat/network/MeleeImpactPayload$Kind;"),
            require = 1, allow = 1)
    private static MeleeImpactPayload.Kind stardewcraftsve$impactKind(
            String weapon, String skill, boolean applied, boolean critical,
            Operation<MeleeImpactPayload.Kind> select, ResolvedWeaponHit hit) {
        if (applied && !"normal".equals(skill)
                && ("tempered_galaxy_sword".equals(weapon) || "tempered_galaxy_dagger".equals(weapon))) {
            weapon = SveWeaponData.skillFamily(weapon, hit.weapon());
        }
        return select.call(weapon, skill, applied, critical);
    }
}
