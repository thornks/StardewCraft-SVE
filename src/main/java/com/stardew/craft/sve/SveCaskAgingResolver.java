package com.stardew.craft.sve;

import com.stardew.craft.api.v1.machine.StardewArtisanResolvers;
import com.stardew.craft.item.artisan.ArtisanDrinkItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/**
 * Lets SVE quality drinks age in the cask.
 *
 * <p>StardewCraft 0.6.2 replaced the hard-coded cask aging map with the
 * production profile plus the {@code StardewArtisanResolvers} extension point,
 * which removed the {@code Map.get} call the previous Mixin redirected. SVE
 * now registers the documented resolver instead of injecting into the block
 * entity, so the behaviour survives host refactors.
 */
public final class SveCaskAgingResolver {
    private static final ResourceLocation RESOLVER_ID =
            ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "cask_aging");

    private static boolean registered;

    private SveCaskAgingResolver() {
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;
        StardewArtisanResolvers.registerCaskAgingRate(
                RESOLVER_ID,
                1000,
                SveCaskAgingResolver::resolve);
    }

    private static Float resolve(net.minecraft.world.item.ItemStack input) {
        if (!(input.getItem() instanceof ArtisanDrinkItem drink) || !drink.supportsQuality()) {
            return null;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(input.getItem());
        return StardewcraftsveMod.MODID.equals(itemId.getNamespace()) ? 1.0F : null;
    }
}
