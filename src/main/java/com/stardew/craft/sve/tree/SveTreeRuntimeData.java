package com.stardew.craft.sve.tree;

import com.stardew.craft.api.v1.tree.StardewTreeRuntimeAdapter;
import com.stardew.craft.api.v1.tree.StardewTreeState;
import com.stardew.craft.api.v1.tree.StardewTreeType;
import com.stardew.craft.api.v1.tree.StardewTreeTypes;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.tree.wild.SveWildTreeBlock;
import com.stardew.craft.sve.tree.wild.SveWildTreeExtensionBlock;
import com.stardew.craft.sve.tree.wild.SveWildTreeGrowthManager;
import com.stardew.craft.sve.tree.wild.SveWildTreeSaplingBlock;
import com.stardew.craft.sve.tree.wild.SveWildTreeType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Registers SVE's tree runtimes with the StardewCraft 0.6 tree API.
 *
 * <p>The adapter is the authoritative path for the host's tree debug command,
 * tree fertilizer, spacing checks and addon-aware tappers. Keeping those rules in
 * one runtime contract prevents old core-tree fallbacks from bypassing SVE limits.</p>
 */
public final class SveTreeRuntimeData {
    private SveTreeRuntimeData() {
    }

    public static void register() {
        for (SveFruitTreeType type : SveFruitTreeType.values()) {
            ResourceLocation id = id("fruit/" + type.id());
            StardewTreeTypes.register(
                    new StardewTreeType(
                            id,
                            StardewTreeType.Kind.FRUIT,
                            "block.stardewcraftsve." + type.id() + "_tree",
                            SveFruitTreeType.DAYS_TO_MATURE,
                            5,
                            false),
                    100,
                    new FruitTreeAdapter(type, id));
        }
        for (SveWildTreeType type : SveWildTreeType.values()) {
            ResourceLocation id = id("wild/" + type.id());
            StardewTreeTypes.register(
                    new StardewTreeType(
                            id,
                            StardewTreeType.Kind.WILD,
                            "block.stardewcraftsve." + type.id() + "_tree",
                            28,
                            SveWildTreeGrowthManager.MATURE_STAGE + 1,
                            true),
                    100,
                    new WildTreeAdapter(type, id));
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, path);
    }

    private static final class FruitTreeAdapter implements StardewTreeRuntimeAdapter {
        private final SveFruitTreeType type;
        private final ResourceLocation id;

        private FruitTreeAdapter(SveFruitTreeType type, ResourceLocation id) {
            this.type = type;
            this.id = id;
        }

        @Override
        public StardewTreeState inspect(LevelReader level, BlockPos position) {
            BlockState state = level.getBlockState(position);
            if (state.getBlock() instanceof SveFruitTreeSaplingBlock sapling
                    && sapling.getType() == type) {
                BlockPos root = SveFruitTreeSaplingBlock.lowerPos(state, position);
                BlockState rootState = level.getBlockState(root);
                int stage = rootState.getBlock() instanceof SveFruitTreeSaplingBlock
                        ? rootState.getValue(SveFruitTreeSaplingBlock.AGE) : 0;
                return new StardewTreeState(
                        id, root, StardewTreeState.Part.SAPLING, stage, false, List.of());
            }
            if (state.getBlock() instanceof SveFruitTreeBlock tree
                    && tree.getType() == type) {
                return mature(position, StardewTreeState.Part.ROOT);
            }
            if (state.getBlock() instanceof SveFruitTreeExtensionBlock extension
                    && extension.getType() == type) {
                BlockPos root = SveFruitTreeBlock.findRoot(level, position, type);
                return root == null ? null : mature(root, StardewTreeState.Part.EXTENSION);
            }
            return null;
        }

        @Override
        public boolean growOneDay(ServerLevel level, StardewTreeState tree) {
            SveFruitTreeGrowthManager.get(level).growOneDay(level, tree.root());
            return true;
        }

        @Override
        public FertilizerResult fertilize(ServerLevel level, StardewTreeState tree) {
            return tree.mature() ? FertilizerResult.MATURE : FertilizerResult.CANNOT_APPLY;
        }

        private StardewTreeState mature(BlockPos root, StardewTreeState.Part part) {
            return new StardewTreeState(
                    id, root, part, 4,
                    true, List.of());
        }
    }

    private static final class WildTreeAdapter implements StardewTreeRuntimeAdapter {
        private final SveWildTreeType type;
        private final ResourceLocation id;

        private WildTreeAdapter(SveWildTreeType type, ResourceLocation id) {
            this.type = type;
            this.id = id;
        }

        @Override
        public StardewTreeState inspect(LevelReader level, BlockPos position) {
            BlockState state = level.getBlockState(position);
            if (state.getBlock() instanceof SveWildTreeSaplingBlock sapling
                    && sapling.getType() == type) {
                int stage = state.getValue(SveWildTreeSaplingBlock.STAGE);
                if (level instanceof ServerLevel serverLevel) {
                    stage = SveWildTreeGrowthManager.get(serverLevel)
                            .getGrowthStage(serverLevel, position);
                }
                return new StardewTreeState(
                        id, position, StardewTreeState.Part.SAPLING, stage, false, List.of());
            }
            // A felled wild tree keeps the same block class as a stump, but a
            // stump is no longer a live tree and must not be exposed to the
            // host tree runtime (otherwise a tapper could attach and produce
            // from the stump).  Use the block's live-tree predicate instead
            // of checking only the Java block type.
            if (SveWildTreeBlock.isLiveTree(state, type)) {
                return mature(level, position, StardewTreeState.Part.ROOT);
            }
            if (state.getBlock() instanceof SveWildTreeExtensionBlock extension
                    && extension.getType() == type) {
                BlockPos root = SveWildTreeBlock.findRoot(level, position, type);
                return root == null ? null : mature(level, root, StardewTreeState.Part.EXTENSION);
            }
            return null;
        }

        @Override
        public boolean growOneDay(ServerLevel level, StardewTreeState tree) {
            BlockState state = level.getBlockState(tree.root());
            if (state.getBlock() instanceof SveWildTreeSaplingBlock) {
                SveWildTreeGrowthManager.get(level).growOneDay(level, tree.root());
                return true;
            }
            // Mature wild trees have no growth stage to advance. The host's core
            // tree manager follows the same rule for its mature trees.
            return SveWildTreeBlock.isLiveTree(state, type);
        }

        @Override
        public FertilizerResult fertilize(ServerLevel level, StardewTreeState tree) {
            if (tree.mature()) return FertilizerResult.MATURE;
            SveWildTreeGrowthManager manager = SveWildTreeGrowthManager.get(level);
            if (manager.isFertilized(level, tree.root())) return FertilizerResult.ALREADY_APPLIED;
            return manager.fertilize(level, tree.root())
                    ? FertilizerResult.APPLIED : FertilizerResult.CANNOT_APPLY;
        }

        @Override
        public TapperCycle resolveTapperCycle(
                ServerLevel level, StardewTreeState tree, BlockPos supportPosition) {
            ItemStack output = new ItemStack(type.tapperProduct());
            return output.isEmpty() ? null : new TapperCycle(output, type.tapperDays());
        }

        private StardewTreeState mature(LevelReader level, BlockPos root, StardewTreeState.Part part) {
            List<BlockPos> supports = new ArrayList<>();
            for (int y = 0; y < type.trunkHeight(); y++) {
                BlockPos support = root.above(y);
                BlockState state = level.getBlockState(support);
                if ((y == 0 && state.getBlock() instanceof SveWildTreeBlock tree
                        && tree.getType() == type)
                        || (y > 0 && state.getBlock() instanceof SveWildTreeExtensionBlock extension
                        && extension.getType() == type)) {
                    supports.add(support.immutable());
                }
            }
            return new StardewTreeState(
                    id, root, part, SveWildTreeGrowthManager.MATURE_STAGE, true, supports);
        }
    }
}
