package com.stardew.craft.sve;

import com.stardew.craft.api.v1.farm.StardewFarmCaveDailyHandlers;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;

import java.util.List;

/** Extends the host's fruit-tree sub-pool without changing its berry and apple branches. */
public final class SveFarmCaveFruits {
    private static final int HOST_ORCHARD_FRUIT_COUNT = 5;
    private static final int TOTAL_ORCHARD_FRUIT_COUNT = 8;

    private SveFarmCaveFruits() {}

    /** Registers SVE fruit-cave blocks with StardewCraft's daily API. */
    public static void register() {
        StardewFarmCaveDailyHandlers.registerFruitProvider(
                ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "farm_cave_fruits"),
                100,
                () -> List.of(
                        ModBlocks.FORAGE_PEAR.get(),
                        ModBlocks.FORAGE_NECTARINE.get(),
                        ModBlocks.FORAGE_PERSIMMON.get()),
                context -> extendOrchardFruit(context.currentFruit(), context.random()));
    }

    public static Block extendOrchardFruit(Block original, RandomSource random) {
        if (!isHostOrchardFruit(original)) return original;

        return switch (extensionSlot(random.nextInt(TOTAL_ORCHARD_FRUIT_COUNT))) {
            case 0 -> ModBlocks.FORAGE_PEAR.get();
            case 1 -> ModBlocks.FORAGE_NECTARINE.get();
            case 2 -> ModBlocks.FORAGE_PERSIMMON.get();
            default -> original;
        };
    }

    static int extensionSlot(int orchardRoll) {
        if (orchardRoll < 0 || orchardRoll >= TOTAL_ORCHARD_FRUIT_COUNT) {
            throw new IllegalArgumentException("Invalid fruit-cave orchard roll: " + orchardRoll);
        }
        return orchardRoll < HOST_ORCHARD_FRUIT_COUNT ? -1 : orchardRoll - HOST_ORCHARD_FRUIT_COUNT;
    }

    private static boolean isHostOrchardFruit(Block block) {
        return block == com.stardew.craft.block.ModBlocks.FORAGE_APRICOT.get()
                || block == com.stardew.craft.block.ModBlocks.FORAGE_ORANGE.get()
                || block == com.stardew.craft.block.ModBlocks.FORAGE_PEACH.get()
                || block == com.stardew.craft.block.ModBlocks.FORAGE_POMEGRANATE.get()
                || block == com.stardew.craft.block.ModBlocks.FORAGE_MANGO.get();
    }
}
