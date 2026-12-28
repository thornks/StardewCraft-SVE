package com.stardew.craft.sve;

import com.stardew.craft.api.v1.world.StardewForageZoneDefinition;
import com.stardew.craft.manager.ForageSpawnService;
import com.stardew.craft.manager.SecretWoodsAccessManager;
import com.stardew.craft.time.StardewTimeManager;
import com.stardew.craft.world.data.ForageZoneData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.List;
import java.util.function.IntSupplier;

/** Natural spawns use the host's day ledger; only the debug wand places blocks directly. */
public final class SveForageSpawnService {
    // The host passes the zone to the scan, but not to the per-column counter.
    private static final ThreadLocal<Boolean> COUNT_SVE = new ThreadLocal<>();

    private SveForageSpawnService() {}

    public static int countInZone(String name, IntSupplier scan) {
        Boolean sve = switch (name) {
            case "stardewcraftsve:beach", "stardewcraftsve:mountain", "stardewcraftsve:forest",
                    "stardewcraftsve:secret_woods" -> Boolean.TRUE;
            case "stardewcraft:beach", "stardewcraft:mountain", "stardewcraft:forest",
                    "stardewcraft:secret_woods" -> Boolean.FALSE;
            default -> null;
        };
        Boolean previous = COUNT_SVE.get();
        COUNT_SVE.set(sve);
        try {
            return scan.getAsInt();
        } finally {
            if (previous == null) COUNT_SVE.remove();
            else COUNT_SVE.set(previous);
        }
    }

    public static boolean countsHere(Block block) {
        Boolean sve = COUNT_SVE.get();
        return sve == null || sve == (block instanceof SveForageBlock);
    }

    static void ensureVisitedZones(ServerLevel level) {
        if (level.players().isEmpty()) return;
        var time = StardewTimeManager.get();
        if (time == null) return;
        for (var zone : ForageZoneData.snapshot().definitions().entrySet()) {
            ResourceLocation id = zone.getKey();
            if (!id.getNamespace().equals(StardewcraftsveMod.MODID)) continue;
            for (var player : level.players()) {
                if (player.isSpectator() || !player.isAlive()) continue;
                if (!inside(zone.getValue().areas(), player.blockPosition())) continue;
                if (id.getPath().equals("secret_woods") && !SecretWoodsAccessManager.isUnlocked(player)) continue;
                // Rechecks availability and loaded chunks, then skips days already settled on world update.
                ForageSpawnService.ensureZoneSpawned(level, id, time.getCurrentSeason());
                break;
            }
        }
    }

    static boolean inside(List<StardewForageZoneDefinition.Rect> areas, BlockPos pos) {
        for (var area : areas) {
            if (pos.getX() >= area.minX() && pos.getX() <= area.maxX()
                    && pos.getZ() >= area.minZ() && pos.getZ() <= area.maxZ()
                    && pos.getY() >= area.minY() && pos.getY() <= area.maxY() + 1) return true;
        }
        return false;
    }

    public static BlockPos spawnOneForBlock(ServerLevel level, Block block) {
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(block);
        RandomSource random = level.getRandom();

        for (var registered : ForageZoneData.available(level)) {
            StardewForageZoneDefinition zone = registered.getValue();
            boolean containsBlock = zone.entries().stream()
                    .anyMatch(entry -> entry.block().equals(blockId));
            if (!containsBlock) continue;

            for (int attempt = 0; attempt < 64; attempt++) {
                StardewForageZoneDefinition.Rect area = pickArea(zone.areas(), random);
                int x = randomBetween(random, area.minX(), area.maxX());
                int z = randomBetween(random, area.minZ(), area.maxZ());
                if (!level.hasChunk(x >> 4, z >> 4)) continue;

                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
                if (y < area.minY() || y > area.maxY()) continue;

                BlockPos surfacePos = new BlockPos(x, y, z);
                BlockPos placePos = surfacePos.above();
                if (!isValidSurface(level.getBlockState(surfacePos), zone.surface())) continue;

                BlockState existing = level.getBlockState(placePos);
                if (!existing.isAir() && !existing.canBeReplaced()) continue;
                if (!level.canSeeSky(placePos)) continue;
                if (!block.defaultBlockState().canSurvive(level, placePos)) continue;

                level.setBlock(placePos, block.defaultBlockState(), Block.UPDATE_ALL);
                return placePos;
            }
        }
        return null;
    }

    private static StardewForageZoneDefinition.Rect pickArea(
            List<StardewForageZoneDefinition.Rect> areas,
            RandomSource random
    ) {
        int totalWeight = areas.stream().mapToInt(StardewForageZoneDefinition.Rect::weight).sum();
        int roll = random.nextInt(totalWeight);
        for (StardewForageZoneDefinition.Rect area : areas) {
            roll -= area.weight();
            if (roll < 0) return area;
        }
        return areas.getLast();
    }

    private static int randomBetween(RandomSource random, int min, int max) {
        return min + random.nextInt(max - min + 1);
    }

    private static boolean isValidSurface(
            BlockState state,
            StardewForageZoneDefinition.Surface surface
    ) {
        if (surface == StardewForageZoneDefinition.Surface.SAND) {
            return state.is(Blocks.SAND);
        }
        return state.is(Blocks.GRASS_BLOCK) || state.is(BlockTags.DIRT);
    }
}
