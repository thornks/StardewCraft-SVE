package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.stardew.craft.item.cooking.PlacedFoodPlacement;
import com.stardew.craft.sve.SvePlacedFoodBlock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Both the Shift-use path and the placeable tooltip call this lookup. */
@Mixin(value = PlacedFoodPlacement.class, remap = false)
public abstract class PlacedFoodPlacementMixin {
    @ModifyReturnValue(method = "blockFor", at = @At("RETURN"))
    private static Block stardewcraftsve$serving(Block original, ItemStack stack) {
        var serving = SvePlacedFoodBlock.forStack(stack);
        return serving != null ? serving : original;
    }
}
