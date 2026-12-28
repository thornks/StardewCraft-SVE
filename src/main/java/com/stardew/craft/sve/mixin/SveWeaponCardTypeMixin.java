package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.stardew.craft.client.tooltip.WeaponClientTooltipComponent;
import com.stardew.craft.sve.SveWeaponData;
import com.stardew.craft.tooltip.WeaponTooltipComponent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** The host's four combat classes do not describe a wand, shield or greatsword on the card. */
@Mixin(value = WeaponClientTooltipComponent.class, remap = false)
public abstract class SveWeaponCardTypeMixin {
    @Shadow @Final private WeaponTooltipComponent model;

    @ModifyExpressionValue(method = "measure", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/combat/WeaponType;getTranslationKey()Ljava/lang/String;"),
            require = 1, allow = 1)
    private String stardewcraftsve$displayType(String fallback) {
        return SveWeaponData.displayType(model.stack(), fallback);
    }
}
