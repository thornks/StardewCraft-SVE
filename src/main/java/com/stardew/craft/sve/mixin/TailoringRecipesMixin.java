package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.stardew.craft.sve.SveTailoring;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Set;

/** Shared lookup for Emily's dye pots, home/public sewing, previews and server consumption. */
@Mixin(targets = "com.stardew.craft.menu.TailoringRecipes", remap = false)
public abstract class TailoringRecipesMixin {
    @ModifyReturnValue(method = "tags", at = @At("RETURN"), require = 1)
    private static Set<String> stardewcraftsve$material(Set<String> original, ItemStack stack) {
        return SveTailoring.augment(stack, original);
    }
}
