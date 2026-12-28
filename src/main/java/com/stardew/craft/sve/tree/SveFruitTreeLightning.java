package com.stardew.craft.sve.tree;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Server thread only. No world references in the values, chunk tickets or saved duplicate index. */
public final class SveFruitTreeLightning {
    private static final Map<ServerLevel, Set<BlockPos>> LOADED = new WeakHashMap<>();

    private SveFruitTreeLightning() {}

    static void track(ServerLevel level, BlockPos pos) {
        LOADED.computeIfAbsent(level, ignored -> new LinkedHashSet<>()).add(pos.immutable());
    }

    static void forget(ServerLevel level, BlockPos pos) {
        var trees = LOADED.get(level);
        if (trees != null) trees.remove(pos);
    }

    @Nullable
    public static BlockPos tryStrike(ServerLevel level, RandomSource random, int hostCount) {
        var loaded = LOADED.get(level);
        if (loaded == null || loaded.isEmpty()) return null;
        var candidates = new ArrayList<SveFruitTreeBlockEntity>();
        for (BlockPos pos : loaded) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof SveFruitTreeBlockEntity tree
                    && !tree.isRemoved()) candidates.add(tree);
        }
        if (candidates.isEmpty()) return null;
        int index = random.nextInt(hostCount + candidates.size());
        if (index >= candidates.size()) return null; // The host picks uniformly among its own trees.
        var selected = candidates.get(index);
        selected.strikeByLightning(level);
        return selected.getBlockPos();
    }
}
