package com.stardew.craft.sve.animal;

import com.stardew.craft.api.v1.agriculture.StardewAnimalIncubation;
import com.stardew.craft.api.v1.agriculture.StardewAnimalDailyContext;
import com.stardew.craft.api.v1.agriculture.StardewAnimalDailyHandlers;
import com.stardew.craft.api.v1.agriculture.StardewAnimalQueryDefinition;
import com.stardew.craft.api.v1.agriculture.StardewAnimalQueryDefinitions;
import com.stardew.craft.api.v1.agriculture.StardewAnimalShopEntries;
import com.stardew.craft.api.v1.agriculture.StardewAnimalShopEntry;
import com.stardew.craft.api.v1.agriculture.StardewAnimalTypes;
import com.stardew.craft.sve.ModItems;
import com.stardew.craft.sve.StardewcraftsveMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import com.stardew.craft.item.quality.QualityHelper;
import net.minecraft.util.RandomSource;

/**
 * Registers SVE farm animals on StardewCraft's public agriculture registries.
 *
 * <p>0.6 replaced the internal {@code AnimalShopService.SHOP_RULES} lookup with
 * registries that must agree with each other:
 *
 * <ul>
 *   <li>{@link StardewAnimalTypes} is the only source of truth for
 *       {@code LivestockSpecies.known()} and {@code entityType()}. An animal
 *       missing here is rejected by the incubator, by the livestock building
 *       checks and by entity projection.</li>
 *   <li>{@link StardewAnimalShopEntries} decides Marnie's listing together with
 *       its tier requirement and price.</li>
 *   <li>{@link StardewAnimalIncubation} maps an incubation input to the animal
 *       type that will hatch.</li>
 *   <li>{@link StardewAnimalQueryDefinitions} supplies the sell price and the
 *       reproduction toggle used by the animal query menu. Without it
 *       {@code LivestockSpecies.sellPrice} falls back to zero for addon
 *       animals.</li>
 * </ul>
 *
 * <p>SVE previously only patched the legacy {@code SHOP_RULES} map and the
 * {@code AnimalTypeCatalog} mixin. That kept the purchase list working, but left
 * the goose and the camel unknown to the rewritten livestock runtime, so their
 * eggs could not incubate and their animals sold for nothing.
 *
 * <p>The legacy provider and catalog mixin are intentionally retained: existing
 * saved animals keep resolving through them, and these registrations reuse the
 * same IDs so both views agree.
 */
public final class SveAnimalRegistrations {
    private static boolean registered;

    private SveAnimalRegistrations() {
    }

    /** Idempotent; safe to call from mod construction. */
    public static synchronized void register() {
        if (registered) return;
        registered = true;

        for (SveAnimalRules.Definition definition : SveAnimalRules.definitions()) {
            StardewAnimalTypes.register(
                    id("animal_type/" + definition.id()),
                    definition.id(),
                    definition.buildingFamily(),
                    definition.daysToMature(),
                    () -> switch (definition.id()) {
                        case SveAnimalRules.GOOSE_ID -> SveAnimalEntities.GOOSE.get();
                        case SveAnimalRules.CAMEL_ID -> SveAnimalEntities.CAMEL.get();
                        default -> null;
                    }
            );

            StardewAnimalShopEntries.register(new StardewAnimalShopEntry(
                    id("animal_shop/" + definition.id()),
                    definition.id(),
                    definition.buildingFamily(),
                    definition.requiredBuildingTier(),
                    definition.purchasePrice(),
                    definition.displayName(),
                    "entity." + StardewcraftsveMod.MODID + "." + definition.id(),
                    definition.descriptionKey(),
                    definition.lockReasonKey(),
                    1_000 + definition.variantIndex()
            ));

            StardewAnimalQueryDefinitions.register(new StardewAnimalQueryDefinition(
                    id("animal_query/" + definition.id()),
                    definition.id(),
                    definition.sellBasePrice(),
                    definition.maxSellPrice(),
                    definition.canReproduce()
            ));
        }

        // Goose eggs hatch geese. The camel has no incubation item and cannot breed.
        StardewAnimalIncubation.register(
                id("incubation"),
                100,
                SveAnimalRegistrations::resolveIncubation
        );

        // The livestock reducer invokes addon handlers after it advances the
        // produce cooldown.  SVE animals must use this boundary instead of the
        // legacy AnimalGrowthManager hook so that newly purchased and incubated
        // animals also produce in the rewritten runtime.  Returning SKIP keeps
        // the host's mood/feeding/growth transition while replacing its random
        // vanilla production roll with SVE's every-other-day rule.
        StardewAnimalDailyHandlers.register(
                id("daily/goose"),
                SveAnimalRules.GOOSE_ID,
                100,
                context -> produceEveryOtherDay(context, SveAnimalRules.GOOSE_ID)
        );
        StardewAnimalDailyHandlers.register(
                id("daily/camel"),
                SveAnimalRules.CAMEL_ID,
                100,
                context -> produceEveryOtherDay(context, SveAnimalRules.CAMEL_ID)
        );
    }

    private static String resolveIncubation(ItemStack stack) {
        return SveAnimalCompatibility.animalTypeForIncubatorInput(stack);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, path);
    }

    private static StardewAnimalDailyHandlers.Result produceEveryOtherDay(
            StardewAnimalDailyContext context,
            String animalTypeId
    ) {
        if (context.isBaby()
                || context.daysSinceLastProduce() < SveAnimalRules.produceIntervalDays(animalTypeId)) {
            return StardewAnimalDailyHandlers.Result.SKIP_DEFAULT_PRODUCTION;
        }

        RandomSource random = RandomSource.create(seed(context.animalId(), context.absoluteDaysPlayed()));
        int quality = rollQuality(context.friendship(), context.happiness(), random);
        ItemStack primary = new ItemStack(
                SveAnimalRules.GOOSE_ID.equals(animalTypeId)
                        ? ModItems.GOOSE_EGG.get()
                        : ModItems.CAMEL_WOOL.get());
        QualityHelper.setQuality(primary, quality);
        if (!context.placeOvernightProduce(primary, true)) {
            // Keep the cooldown pending if the building ledger is unavailable or full;
            // the next daily pass will retry the same production opportunity.
            return StardewAnimalDailyHandlers.Result.SKIP_DEFAULT_PRODUCTION;
        }
        context.resetProduceCooldown();

        if (SveAnimalRules.GOOSE_ID.equals(animalTypeId)
                && random.nextDouble() < SveAnimalRules.GOLDEN_GOOSE_EGG_CHANCE) {
            ItemStack golden = new ItemStack(ModItems.GOLDEN_GOOSE_EGG.get());
            QualityHelper.setQuality(golden, quality);
            context.placeOvernightProduce(golden, true);
        }
        return StardewAnimalDailyHandlers.Result.SKIP_DEFAULT_PRODUCTION;
    }

    private static int rollQuality(int friendship, int happiness, RandomSource random) {
        double chance = friendship / 1000.0D - (1.0D - happiness / 225.0D);
        chance = Math.max(0.0D, Math.min(1.0D, chance));
        double roll = random.nextDouble();
        if (roll < chance * 0.25D) return QualityHelper.IRIDIUM;
        if (roll < chance * 0.5D) return QualityHelper.GOLD;
        if (roll < chance) return QualityHelper.SILVER;
        return QualityHelper.NORMAL;
    }

    private static long seed(long animalId, int absoluteDay) {
        long seed = 0x9E3779B97F4A7C15L;
        seed ^= animalId * 0xBF58476D1CE4E5B9L;
        seed ^= (long) absoluteDay * 0x94D049BB133111EBL;
        return seed;
    }
}
