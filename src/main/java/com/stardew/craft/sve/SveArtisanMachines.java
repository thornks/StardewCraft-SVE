package com.stardew.craft.sve;

import com.stardew.craft.api.v1.machine.StardewArtisanResolvers;
import com.stardew.craft.api.v1.machine.StardewArtisanResolvers.SeedResult;
import com.stardew.craft.api.v1.machine.StardewMachineType;
import com.stardew.craft.api.v1.machine.StardewMachineTypes;
import com.stardew.craft.item.artisan.SmokedFishItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** Runtime and JEI share these resolvers, including the seed maker's explicit denials. */
final class SveArtisanMachines {
    private SveArtisanMachines() {
    }

    static void register() {
        registerMachine("butter_churner");
        registerMachine("yarn_spooler");
        StardewArtisanResolvers.registerSmokedOutput(id("fish_smoker"), 1000, SveArtisanMachines::smoked);
        StardewArtisanResolvers.registerSeedMakerOutput(id("seed_maker"), 1000, SveArtisanMachines::seed);
    }

    private static void registerMachine(String path) {
        // Recipes, entity types and production profiles must use the same machine ID.
        StardewMachineTypes.register(id(path), new StardewMachineType(
                id(path), id(path),
                "block." + StardewcraftsveMod.MODID + "." + path,
                StardewMachineType.Layout.STANDARD, true, List.of()));
    }

    private static ItemStack smoked(ItemStack input) {
        ResourceLocation fish = BuiltInRegistries.ITEM.getKey(input.getItem());
        if (!StardewcraftsveMod.MODID.equals(fish.getNamespace())) return ItemStack.EMPTY;
        Item output = BuiltInRegistries.ITEM.get(id("smoked_" + fish.getPath()));
        return output instanceof SmokedFishItem ? new ItemStack(output) : ItemStack.EMPTY;
    }

    private static SeedResult seed(Item input) {
        ResourceLocation produce = BuiltInRegistries.ITEM.getKey(input);
        if (!StardewcraftsveMod.MODID.equals(produce.getNamespace())) return SeedResult.pass();
        String path = produce.getPath();
        if (SveSeedMakerData.isBannedProduce(path)) return SeedResult.deny();
        String seed = SveSeedMakerData.seedPathForProduce(path);
        if (seed == null) return SeedResult.pass();
        return BuiltInRegistries.ITEM.getOptional(id(seed)).map(SeedResult::output).orElseGet(SeedResult::deny);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, path);
    }
}
