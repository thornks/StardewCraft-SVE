package com.stardew.craft.sve.mixin;

import com.stardew.craft.client.weapon.animation.WeaponSkillThirdPersonAnimator;
import com.stardew.craft.sve.client.weapon.SveWeaponPresentation;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WeaponSkillThirdPersonAnimator.class, remap = false)
public abstract class SveWeaponPoseMixin {
    @Inject(method = "apply", at = @At("HEAD"), cancellable = true)
    private static void stardewcraftsve$poseGrip(HumanoidModel<?> model, LivingEntity entity, float partial, CallbackInfo ci) {
        if (SveWeaponPresentation.applyBody(model, entity, partial)) ci.cancel();
    }
}
