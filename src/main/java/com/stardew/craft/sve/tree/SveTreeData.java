package com.stardew.craft.sve.tree;

import com.stardew.craft.api.v1.agriculture.StardewAgricultureDataApi;
import com.stardew.craft.api.v1.agriculture.StardewTreeData;
import com.stardew.craft.sve.StardewcraftsveMod;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Public agriculture metadata for SVE fruit trees.
 *
 * <p>The tree block entity has an internal fallback for old worlds, but the
 * StardewCraft 0.6 API is also consumed by Jade/JEI and by other addons.  A
 * provider keeps those consumers in sync with the SVE tree lifecycle without
 * requiring a host-owned Data Map entry for every addon block.</p>
 */
public final class SveTreeData {
    private SveTreeData() {
    }

    public static void register() {
        StardewAgricultureDataApi.registerTreeProvider(
                id("fruit_trees"),
                100,
                SveTreeData::resolve
        );
        SveTreeRuntimeData.register();
    }

    private static StardewTreeData resolve(Level level, BlockPos pos, BlockState state) {
        SveFruitTreeType type = typeOf(state);
        if (type == null) {
            return null;
        }
        return new StardewTreeData(
                id(type.matureBlockId()),
                SveFruitTreeType.DAYS_TO_MATURE,
                id(type.id()),
                1,
                SveFruitTreeType.MAX_FRUIT,
                List.of(seasonName(type.fruitSeason()))
        );
    }

    private static SveFruitTreeType typeOf(BlockState state) {
        if (state.getBlock() instanceof SveFruitTreeBlock tree) {
            return tree.getType();
        }
        if (state.getBlock() instanceof SveFruitTreeExtensionBlock extension) {
            return extension.getType();
        }
        if (state.getBlock() instanceof SveFruitTreeSaplingBlock sapling) {
            return sapling.getType();
        }
        return null;
    }

    private static String seasonName(int season) {
        return switch (season) {
            case 0 -> "spring";
            case 1 -> "summer";
            case 2 -> "fall";
            case 3 -> "winter";
            default -> throw new IllegalArgumentException("Unknown fruit-tree season " + season);
        };
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, path);
    }
}
