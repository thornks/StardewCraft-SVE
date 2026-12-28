package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.stardew.craft.aquarium.AquariumRules;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.SveFishData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The host's aquarium species list is a private table of vanilla object IDs. */
@Mixin(value = AquariumRules.class, remap = false)
public abstract class AquariumRulesMixin {
    @ModifyReturnValue(method = "movement", at = @At("RETURN"))
    private static String stardewcraftsve$movement(String movement, ItemStack stack) {
        if (!movement.isEmpty() || stack.isEmpty()) return movement;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(StardewcraftsveMod.MODID)
                ? SveFishData.aquariumMovement(id.getPath()) : movement;
    }
}
