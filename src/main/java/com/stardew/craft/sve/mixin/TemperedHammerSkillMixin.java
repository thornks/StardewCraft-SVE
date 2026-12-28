package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.stardew.craft.combat.ResolvedWeaponHit;
import com.stardew.craft.combat.skill.handler.HeavyHammerSkillHandler;
import com.stardew.craft.combat.skill.runtime.SkillExecutionContext;
import com.stardew.craft.sve.SveWeaponData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The host restricts hammer skills and their confirmed impact effects to two built-in IDs. */
@Mixin(value = HeavyHammerSkillHandler.class, remap = false)
public abstract class TemperedHammerSkillMixin {
    @WrapOperation(method = "validate", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/combat/skill/handler/HeavyHammerRules;supports(Ljava/lang/String;Ljava/lang/String;)Z"),
            require = 1, allow = 1)
    private boolean stardewcraftsve$checkInheritedSkill(String weapon, String skill, Operation<Boolean> check,
                                                        SkillExecutionContext context) {
        return check.call(SveWeaponData.skillFamily(weapon, context.weapon()), skill);
    }

    @WrapOperation(method = "appliedHit", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/combat/skill/handler/HeavyHammerRules;isWeapon(Ljava/lang/String;)Z"),
            require = 1, allow = 1)
    private static boolean stardewcraftsve$matchReleasedHammer(String weapon, Operation<Boolean> check,
                                                               ResolvedWeaponHit hit) {
        if (!"tempered_galaxy_hammer".equals(weapon)) return check.call(weapon);
        return check.call(SveWeaponData.skillFamily(weapon, hit.weapon()));
    }
}
