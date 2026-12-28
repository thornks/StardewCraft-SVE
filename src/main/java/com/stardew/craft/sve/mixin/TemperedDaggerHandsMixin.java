package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.stardew.craft.client.weapon.firstperson.GalaxyDaggerHands;
import com.stardew.craft.sve.SveWeaponData;
import com.stardew.craft.sve.client.weapon.SveWeaponRig;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Let the native dagger hand pass draw its authored motion, star trails and first-person contact layers. */
@Mixin(value = GalaxyDaggerHands.class, remap = false)
public abstract class TemperedDaggerHandsMixin {
    @Inject(method = "isDagger", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void stardewcraftsve$acceptTempered(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if ("galaxy_dagger".equals(SveWeaponData.skillFamily("tempered_galaxy_dagger", stack))) cir.setReturnValue(true);
    }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/client/weapon/firstperson/BladeRig;mirrored(Lorg/joml/Matrix4f;)Lorg/joml/Matrix4f;",
            ordinal = 1), require = 1, allow = 1)
    private static Matrix4f stardewcraftsve$mirrorItem(Matrix4f right, Operation<Matrix4f> original, RenderHandEvent event) {
        return "galaxy_dagger".equals(SveWeaponData.skillFamily("tempered_galaxy_dagger", event.getItemStack()))
                ? SveWeaponRig.leftItem(right) : original.call(right);
    }
}
