package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.stardew.craft.communitycenter.menu.BundleMenu;
import com.stardew.craft.item.ModItems;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.SveKegData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Extend the final identity check only, after the host has enforced minimum quality. */
@Mixin(value = BundleMenu.class, remap = false)
public abstract class BundleWineMixin {
    @WrapOperation(method = "isItemTypeMatch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isSameItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z"),
            require = 1, allow = 1)
    private static boolean stardewcraftsve$matchKegWine(ItemStack stack, ItemStack required, Operation<Boolean> match) {
        if (required.is(ModItems.WINE.get())) {
            var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (StardewcraftsveMod.MODID.equals(id.getNamespace())) {
                var product = SveKegData.byOutputPath(id.getPath());
                if (product != null && product.type() == SveKegData.ProductType.WINE) return true;
            }
        }
        return match.call(stack, required);
    }
}
