package com.stardew.craft.sve.client;

import com.stardew.craft.api.v1.agriculture.StardewAnimalPurchaseDisplays;
import com.stardew.craft.api.v1.agriculture.StardewAnimalPurchaseDisplay;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.animal.SveAnimalRules;
import net.minecraft.resources.ResourceLocation;

/**
 * Contributes SVE animal icons to StardewCraft's animal purchase screen.
 *
 * <p>StardewCraft 0.6.2 rebuilt the animal shop ({@code AnimalPurchaseScreen} now
 * extends {@code LivestockShopScreen}) and removed the static
 * {@code ANIMAL_TEXTURES} map that the previous mixin patched, which made the
 * old mixin fail at class-load time. The host now exposes a first-class registry
 * for addon purchase icons, so SVE registers through that instead of injecting
 * into the screen class.
 */
public final class SveAnimalClientCompatibility {
    private static boolean registered;

    private SveAnimalClientCompatibility() {
    }

    /** Registers SVE purchase icons. Client-only; safe to call multiple times. */
    public static synchronized void register() {
        if (registered) return;
        registered = true;
        for (SveAnimalRules.Definition definition : SveAnimalRules.definitions()) {
            StardewAnimalPurchaseDisplays.register(new StardewAnimalPurchaseDisplay(
                    ResourceLocation.fromNamespaceAndPath(
                            StardewcraftsveMod.MODID,
                            "animal_purchase_display/" + definition.id()),
                    definition.id(),
                    texture(definition.id()),
                    32,
                    16
            ));
        }
    }

    private static ResourceLocation texture(String animalTypeId) {
        return ResourceLocation.fromNamespaceAndPath(
                StardewcraftsveMod.MODID,
                "textures/gui/animal_query/icon_" + animalTypeId + ".png"
        );
    }
}
