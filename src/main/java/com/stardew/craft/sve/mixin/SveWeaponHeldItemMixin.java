package com.stardew.craft.sve.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.stardew.craft.sve.client.weapon.SveWeaponPresentation;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemInHandLayer.class, priority = 1100)
public abstract class SveWeaponHeldItemMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void stardewcraftsve$holdByGrip(LivingEntity entity, ItemStack stack, ItemDisplayContext context,
                                           HumanoidArm arm, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (SveWeaponPresentation.drawThirdPerson(entity, stack, arm, pose, buffers, light)) ci.cancel();
    }
}
