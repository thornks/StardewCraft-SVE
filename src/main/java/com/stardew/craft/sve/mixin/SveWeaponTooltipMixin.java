package com.stardew.craft.sve.mixin;

import com.stardew.craft.client.tooltip.SdvTooltipEvents;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.SveWeaponData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The host weapon card requires its parchment renderer and measured Stardew font in every screen. */
@Mixin(value = SdvTooltipEvents.class, remap = false)
public abstract class SveWeaponTooltipMixin {
    @Inject(method = "ownsTooltip", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void stardewcraftsve$weaponCard(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.isEmpty()) return;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (StardewcraftsveMod.MODID.equals(id.getNamespace()) && SveWeaponData.paths().contains(id.getPath())) {
            cir.setReturnValue(true);
        }
    }
}
