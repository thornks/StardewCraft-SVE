package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.stardew.craft.block.crop.StardewCropBlock;
import com.stardew.craft.core.ModDimensions;
import com.stardew.craft.sve.SveCropBlock;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 0.7.1's core growth reducer still rejects the separate island dimension. */
@Mixin(value = StardewCropBlock.class, remap = false)
public abstract class IslandCropGrowthMixin {
    // Only change the dimension comparison. Keep the real level, calendar, soil,
    // fertilizer, harvest phases and regrowth code. A future removal of this gate is safe.
    @ModifyExpressionValue(
            method = "growCropOneDayInternal",
            at = @At(value = "FIELD", target = "Lcom/stardew/craft/core/ModDimensions;STARDEW_VALLEY:Lnet/minecraft/resources/ResourceKey;"),
            require = 0
    )
    private ResourceKey<Level> stardewcraftsve$allowIslandGrowth(ResourceKey<Level> original, ServerLevel level) {
        return (Object) this instanceof SveCropBlock && ModDimensions.GINGER_ISLAND.equals(level.dimension())
                ? level.dimension() : original;
    }
}
