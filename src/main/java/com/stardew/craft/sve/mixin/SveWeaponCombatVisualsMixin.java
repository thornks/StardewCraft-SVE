package com.stardew.craft.sve.mixin;

import com.stardew.craft.client.weapon.MeleeWeaponVisuals;
import com.stardew.craft.combat.network.MeleeImpactPayload;
import com.stardew.craft.combat.network.HeavyHammerFxPayload;
import com.stardew.craft.combat.network.WeaponSkillAnimPayload;
import com.stardew.craft.sve.client.weapon.SveWeaponPresentation;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Presentation dispatch only. The host still owns every attack, skill and damage calculation. */
@Mixin(value = MeleeWeaponVisuals.class, remap = false)
public abstract class SveWeaponCombatVisualsMixin {
    @Inject(method = "action", at = @At("HEAD"), cancellable = true)
    private static void stardewcraftsve$ownAction(LivingEntity entity, float partial,
                                                CallbackInfoReturnable<MeleeWeaponVisuals.Action> cir) {
        if (SveWeaponPresentation.owns(entity)) cir.setReturnValue(null);
    }

    @Inject(method = "impact", at = @At("HEAD"), cancellable = true)
    private static void stardewcraftsve$confirmedHit(MeleeImpactPayload payload, CallbackInfo ci) {
        if (SveWeaponPresentation.impact(payload)) ci.cancel();
    }

    @Inject(method = "heavyHammerContact", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void stardewcraftsve$confirmedHammerHit(HeavyHammerFxPayload payload, CallbackInfo ci) {
        if (SveWeaponPresentation.heavyImpact(payload)) ci.cancel();
    }

    @Inject(method = "startSkill", at = @At("HEAD"), cancellable = true)
    private static void stardewcraftsve$confirmedSkill(WeaponSkillAnimPayload payload,
                                                    CallbackInfoReturnable<Boolean> cir) {
        if (SveWeaponPresentation.skill(payload)) cir.setReturnValue(true);
    }
}
