package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.stardew.craft.network.JeiCatalogSyncPayload;
import com.stardew.craft.sve.SveFishData;
import com.stardew.craft.sve.StardewcraftsveMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.LinkedHashSet;
import java.util.List;

/** Only expand the pond candidates, not the host's creative tabs or global item catalog. */
@Mixin(value = JeiCatalogSyncPayload.class, remap = false)
public abstract class JeiCatalogSyncPayloadMixin {
    @ModifyExpressionValue(
            method = "buildFishPonds",
            at = @At(value = "INVOKE", target = "Lcom/stardew/craft/item/catalog/StardewItemCatalog;visibleItems()Ljava/util/List;"),
            require = 1
    )
    private static List<Item> stardewcraftsve$includePondFish(List<Item> items) {
        var result = new LinkedHashSet<>(items);
        for (String fish : SveFishData.SVE_FISH) {
            BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath(
                    StardewcraftsveMod.MODID, fish)).ifPresent(result::add);
        }
        return List.copyOf(result);
    }
}
