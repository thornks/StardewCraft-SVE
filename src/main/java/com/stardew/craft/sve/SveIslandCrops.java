package com.stardew.craft.sve;

import com.stardew.craft.api.v1.farm.StardewFarmDailyTasks;
import com.stardew.craft.block.terrain.TerrainSoils;
import com.stardew.craft.block.utility.SprinklerBlock;
import com.stardew.craft.core.ModDimensions;
import com.stardew.craft.farm.FarmInstanceRegistry;
import com.stardew.craft.gingerisland.IslandFarmField;
import com.stardew.craft.gingerisland.IslandInstanceSlots;
import com.stardew.craft.gingerisland.IslandWeather;
import com.stardew.craft.manager.CropGrowthManager;
import com.stardew.craft.manager.FertilizerManager;
import com.stardew.craft.manager.SprinklerManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmBlock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/** 0.7.1 calls growDaily only for the valley. Settle SVE roots on each active farm's island. */
final class SveIslandCrops {
    // Accessed on the server thread only. The index contains no level or server references.
    private final Map<MinecraftServer, DayIndex> indexes = new WeakHashMap<>();

    static void register() {
        StardewFarmDailyTasks.register(ResourceLocation.fromNamespaceAndPath(
                StardewcraftsveMod.MODID, "island_crops"), 0, new SveIslandCrops()::settle);
    }

    private void settle(StardewFarmDailyTasks.Context context) {
        var server = context.level().getServer();
        var level = server.getLevel(ModDimensions.GINGER_ISLAND);
        if (level == null) return;
        var farm = FarmInstanceRegistry.get(server).getFarm(context.farm().ownerUuid());
        if (farm == null) return;

        int day = context.absoluteDay();
        var index = indexes.get(server);
        if (index == null || index.day() != day) {
            index = new DayIndex(level, day);
            indexes.put(server, index);
        }
        var positions = index.crops().get(farm.getInstanceId());
        if (positions == null) return;

        var crops = CropGrowthManager.get(level);
        List<GlobalPos> due = new ArrayList<>();
        for (GlobalPos root : positions) {
            var growth = crops.getState(level, root.pos());
            if (growth == null || growth.lastDailyDay >= day) continue;
            // The host's forced-chunk lease belongs to the valley. A synchronous read
            // here only requests an existing cultivated plot and never pins it.
            if (level.getBlockState(root.pos()).getBlock() instanceof SveCropBlock) due.add(root);
        }
        if (due.isEmpty()) return;
        crops.settleCrops(level, due, day, context.season(), false);
        crops.setDirty();
        var watered = sprinklerCoverage(level, index.sprinklers().get(farm.getInstanceId()));
        for (GlobalPos root : due) {
            var growth = crops.getState(level, root.pos());
            if (growth == null || growth.lastDailyDay != day) continue;
            BlockPos soil = root.pos().below();
            var state = level.getBlockState(soil);
            if (!TerrainSoils.farmland(state)) continue;
            int moisture = state.getValue(FarmBlock.MOISTURE);
            // The reducer already considered yesterday's rain. Only refresh SVE soil.
            if (IslandWeather.fieldRainOn(level, soil, day)
                    || watered.contains(soil) && !TerrainSoils.blocksSprinklers(state)) {
                if (moisture < 7) level.setBlock(soil, state.setValue(FarmBlock.MOISTURE, 7), Block.UPDATE_CLIENTS);
            } else if (moisture > 0 && context.random().nextFloat() >= FertilizerManager.get(level).getWaterRetention(level, soil)) {
                level.setBlock(soil, state.setValue(FarmBlock.MOISTURE, 0), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static Set<BlockPos> sprinklerCoverage(ServerLevel level, List<GlobalPos> positions) {
        if (positions == null) return Set.of();
        Set<BlockPos> watered = new HashSet<>();
        for (var entry : positions) {
            var state = level.getBlockState(entry.pos());
            if (state.getBlock() instanceof SprinklerBlock sprinkler) {
                boolean nozzle = state.getOptionalValue(SprinklerBlock.PRESSURE_NOZZLE).orElse(false);
                watered.addAll(SprinklerBlock.getWateredPositions(entry.pos(), sprinkler.getTier(), nozzle));
            }
        }
        return watered;
    }

    // One pass over the host indexes per day, not one complete scan per online farm.
    private record DayIndex(int day, Map<UUID, List<GlobalPos>> crops, Map<UUID, List<GlobalPos>> sprinklers) {
        DayIndex(ServerLevel level, int day) {
            this(day, group(level, CropGrowthManager.get(level).getAllCropPositions()),
                    group(level, SprinklerManager.get(level).getAllSprinklerPositions()));
        }

        private static Map<UUID, List<GlobalPos>> group(ServerLevel level, List<GlobalPos> positions) {
            Map<UUID, List<GlobalPos>> byFarm = new HashMap<>();
            var sites = IslandInstanceSlots.get(level.getServer());
            for (var root : positions) {
                if (!level.dimension().equals(root.dimension()) || !IslandFarmField.soil(level, root.pos().below())) continue;
                sites.owner(root.pos()).ifPresent(id -> byFarm.computeIfAbsent(id, key -> new ArrayList<>()).add(root));
            }
            return byFarm;
        }
    }
}
