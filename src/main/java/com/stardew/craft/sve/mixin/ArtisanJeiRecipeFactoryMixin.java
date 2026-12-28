package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.stardew.craft.integration.jei.ArtisanJeiRecipeFactory;
import com.stardew.craft.integration.jei.MachineJeiRegistry;
import com.stardew.craft.item.ModItems;
import com.stardew.craft.item.artisan.ArtisanRecipeDataManager;
import com.stardew.craft.sve.StardewcraftsveMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** FishSmokerBlockEntity consumes Stardew coal; the 0.7.1 display factory uses Minecraft coal. */
@Mixin(value = ArtisanJeiRecipeFactory.class, remap = false)
public abstract class ArtisanJeiRecipeFactoryMixin {
    @ModifyExpressionValue(
            method = "buildForItem",
            at = @At(value = "FIELD", target = "Lnet/minecraft/world/item/Items;COAL:Lnet/minecraft/world/item/Item;"),
            require = 0
    )
    private static Item stardewcraftsve$smokerFuel(Item original, MachineJeiRegistry.Machine machine,
            ArtisanRecipeDataManager.Recipe definition, Item input) {
        return StardewcraftsveMod.MODID.equals(BuiltInRegistries.ITEM.getKey(input).getNamespace())
                ? ModItems.COAL.get() : original;
    }
}
