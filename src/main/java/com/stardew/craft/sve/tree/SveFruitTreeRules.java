package com.stardew.craft.sve.tree;

import com.stardew.craft.api.v1.agriculture.StardewTreeData;
import com.stardew.craft.farming.SeasonLocationRules;
import com.stardew.craft.time.StardewTimeManager;
import com.stardew.craft.tree.fruit.FruitTreeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

import java.util.function.IntPredicate;

public final class SveFruitTreeRules {
    private SveFruitTreeRules() {
    }

    public static int seasonOfAbsoluteDay(int day) {
        return Math.floorMod((day - 1) / 28, 4);
    }

    public static boolean canPlantSapling(LevelReader level, BlockPos lowerPos) {
        // The host queries registered addon trees as part of its spacing test.
        return FruitTreeRules.canPlantSapling(level, lowerPos);
    }

    public static boolean isGrowthBlocked(LevelReader level, BlockPos lowerPos) {
        return FruitTreeRules.isGrowthBlocked(level, lowerPos);
    }

    public static boolean canFruitToday(Level level, BlockPos pos, SveFruitTreeType type) {
        return canFruitToday(level, pos, type, null);
    }

    public static boolean canFruitToday(Level level, BlockPos pos, SveFruitTreeType type,
                                        StardewTreeData data) {
        return canFruitOnSeason(level, pos, type, data, StardewTimeManager.get().getCurrentSeason());
    }

    public static boolean canFruitOnSeason(Level level, BlockPos pos, SveFruitTreeType type,
                                           StardewTreeData data, int season) {
        return level.isClientSide() || SeasonLocationRules.seedsIgnoreSeasonsHere(level, pos)
                || bearsIn(type, data, season);
    }

    static boolean bearsIn(SveFruitTreeType type, StardewTreeData data, int season) {
        if (data == null || data.fruitSeasons().isEmpty()) {
            return season == type.fruitSeason();
        }
        String currentSeason = switch (season) {
            case 0 -> "spring";
            case 1 -> "summer";
            case 2 -> "fall";
            case 3 -> "winter";
            default -> "";
        };
        return data.fruitSeasons().stream().anyMatch(currentSeason::equalsIgnoreCase);
    }

    // Count season spans, not ticks or individual days. Even a years-old save needs at most
    // four full-season queries and five partial ones. The first day is inclusive.
    static int productionDays(int firstDay, int days, IntPredicate inSeason) {
        int years = days / 112;
        int result = 0;
        if (years > 0) {
            for (int season = 0; season < 4; season++) {
                if (inSeason.test(season)) result += 28 * years;
            }
        }
        int remaining = days % 112;
        while (remaining > 0) {
            int span = Math.min(remaining, 28 - Math.floorMod(firstDay - 1, 28));
            if (inSeason.test(seasonOfAbsoluteDay(firstDay))) result += span;
            remaining -= span;
            firstDay += span;
        }
        return result;
    }

    record Stock(int count, int lightningDays) {
        static final int RECOVERY_DAYS = 4;

        Stock advance(int firstDay, int days, boolean evergreen, IntPredicate inSeason,
                      int daily, int capacity) {
            if (days <= 0) return this;
            int stored = count;
            int remaining = Math.max(0, lightningDays - days);
            if (lightningDays > 0 && remaining == 0) {
                // On the recovery morning unpicked coal disappears BEFORE normal fruit grows.
                stored = 0;
                firstDay += lightningDays - 1;
                days -= lightningDays - 1;
            }
            if (stored < capacity && daily > 0) {
                int productive = evergreen ? days : productionDays(firstDay, days,
                        season -> remaining > 0 && season != 3 || inSeason.test(season));
                stored = (int) Math.min(capacity, stored + (long) productive * daily);
            }
            return new Stock(stored, remaining);
        }
    }
}
