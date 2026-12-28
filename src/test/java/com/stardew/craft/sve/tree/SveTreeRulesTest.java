package com.stardew.craft.sve.tree;

import com.stardew.craft.core.ModDimensions;
import com.stardew.craft.core.ModMiningDimensions;
import com.stardew.craft.sve.tree.wild.SveWildTreeType;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Tree invariants and host-integration boundaries that can run without a Minecraft world. */
public final class SveTreeRulesTest {
    private static final Path WILD_GROWTH_MANAGER = Path.of(
            "src/main/java/com/stardew/craft/sve/tree/wild/SveWildTreeGrowthManager.java");
    private static final Path DAILY_DEBRIS_ADAPTER = Path.of(
            "src/main/java/com/stardew/craft/sve/tree/wild/SveFarmWildTreeGeneration.java");
    private static final Path TREE_RUNTIME_ADAPTER = Path.of(
            "src/main/java/com/stardew/craft/sve/tree/SveTreeRuntimeData.java");
    private static final Path INTERACTION_HINT_PROVIDER = Path.of(
            "src/main/java/com/stardew/craft/sve/SveInteractionHintProvider.java");
    private static final String DAILY_DEBRIS_CLASS =
            "/com/stardew/craft/farm/FarmDebrisDailyService.class";

    private SveTreeRulesTest() {
    }

    public static void main(String[] args) throws IOException {
        fruitTreeGrowthStagesAndSeasons();
        offlineDaysUseTheCorrectSeason();
        fruitTreeHarvestAndRecovery();
        expect(SveSaplingSchedule.supports(ModDimensions.STARDEW_VALLEY), "Valley tree growth");
        expect(SveSaplingSchedule.supports(ModDimensions.GINGER_ISLAND), "Island tree growth");
        expect(!SveSaplingSchedule.supports(ModMiningDimensions.STARDEW_MINING), "No new mine growth");
        wildTreeGeometryAndTapperRules();
        wildTreeTapperRejectsStumps();
        wildTreeInteractionHintUsesPublicApi();
        dailyWildTreeSpawningStaysHostOwned();
        System.out.println("SVE tree rule regression suite passed");
    }

    private static void fruitTreeGrowthStagesAndSeasons() {
        expectEquals(28, SveFruitTreeType.DAYS_TO_MATURE, "fruit tree maturity");
        expectEquals(0, SveFruitTreeType.PEAR.fruitSeason(), "pear season");
        expectEquals(1, SveFruitTreeType.NECTARINE.fruitSeason(), "nectarine season");
        expectEquals(2, SveFruitTreeType.PERSIMMON.fruitSeason(), "persimmon season");
        expectEquals(0, SveFruitTreeType.PEAR.visualStageFromDaysRemaining(28), "stage one");
        expectEquals(1, SveFruitTreeType.PEAR.visualStageFromDaysRemaining(21), "stage two");
        expectEquals(2, SveFruitTreeType.PEAR.visualStageFromDaysRemaining(14), "stage three");
        expectEquals(3, SveFruitTreeType.PEAR.visualStageFromDaysRemaining(7), "stage four");
        expectEquals(3, SveFruitTreeType.PEAR.visualStageFromDaysRemaining(0), "last sapling stage");
    }

    private static void fruitTreeHarvestAndRecovery() {
        expectEquals(28, SveFruitTreeGrowthManager.morningsToMaturity(28, 0, false), "fertile soil");
        expectEquals(35, SveFruitTreeGrowthManager.morningsToMaturity(28, 0, true), "infertile soil");
        expectEquals(1, SveFruitTreeGrowthManager.morningsToMaturity(1, 1, true), "infertile carry");
        var empty = new SveFruitTreeRules.Stock(0, 0);
        var struck = new SveFruitTreeRules.Stock(0, 4);
        expectEquals(1, empty.advance(28, 1, false, s -> s == 0, 1, 3).count(), "age-zero pear");
        expectEquals(3, empty.advance(28, 4, false, s -> s == 1, 1, 3).count(), "offline first summer");
        expectEquals(2, empty.advance(85, 1, true, s -> false, 2, 4).count(), "greenhouse provider");
        expectEquals(3, struck.advance(29, 3, false, s -> s == 0, 1, 3).count(), "out of season coal");
        expectEquals(0, struck.advance(85, 3, false, s -> s == 1, 1, 3).count(), "winter no coal");
        expectEquals(0, struck.advance(29, 4, false, s -> s == 0, 1, 3).count(), "discard unpicked coal");
        expectEquals(1, struck.advance(26, 4, false, s -> s == 1, 1, 3).count(), "recovery fruit");
        for (int start = 1; start <= 112; start++) {
            for (int remaining = 0; remaining <= 4; remaining++) {
                var original = new SveFruitTreeRules.Stock(2, remaining);
                var stepped = original;
                for (int days = 1; days <= 245; days++) {
                    stepped = stepped.advance(start + days - 1, 1, false, s -> s == 2, 2, 150);
                    var jumped = original.advance(start, days, false, s -> s == 2, 2, 150);
                    if (!stepped.equals(jumped)) throw new AssertionError("offline yield: " + start + "/" + days);
                }
            }
        }
    }

    private static void offlineDaysUseTheCorrectSeason() {
        expectEquals(0, SveFruitTreeRules.seasonOfAbsoluteDay(1), "spring start");
        expectEquals(0, SveFruitTreeRules.seasonOfAbsoluteDay(28), "spring end");
        expectEquals(1, SveFruitTreeRules.seasonOfAbsoluteDay(29), "summer start");
        expectEquals(2, SveFruitTreeRules.seasonOfAbsoluteDay(57), "fall start");
        expectEquals(3, SveFruitTreeRules.seasonOfAbsoluteDay(85), "winter start");
        expectEquals(0, SveFruitTreeRules.seasonOfAbsoluteDay(113), "next spring start");
    }

    private static void wildTreeGeometryAndTapperRules() {
        expectEquals(7, SveWildTreeType.FIR.trunkHeight(), "fir trunk height");
        expectEquals(11, SveWildTreeType.FIR.requiredHeight(), "fir clearance height");
        expectEquals(11, SveWildTreeType.FIR.tapperDays(), "fir tapper interval");
        expectEquals(13, SveWildTreeType.BIRCH.trunkHeight(), "birch trunk height");
        expectEquals(15, SveWildTreeType.BIRCH.requiredHeight(), "birch clearance height");
        expectEquals(3, SveWildTreeType.BIRCH.tapperDays(), "birch tapper interval");
        expect(SveWildTreeType.FIR.trunkHeight() > 0, "fir must have a trunk");
        expect(SveWildTreeType.BIRCH.trunkHeight() > SveWildTreeType.FIR.trunkHeight(),
                "birch trunk must be taller than fir");
    }

    private static void wildTreeTapperRejectsStumps() throws IOException {
        String source = Files.readString(TREE_RUNTIME_ADAPTER);
        expect(source.contains("SveWildTreeBlock.isLiveTree(state, type)"),
                "wild-tree runtime must reject felled stumps for tapper/debug operations");
    }

    private static void wildTreeInteractionHintUsesPublicApi() throws IOException {
        String source = Files.readString(INTERACTION_HINT_PROVIDER);
        expect(source.contains("StardewInteractionHints.register"),
                "SVE wild trees must register an interaction hint provider");
        expect(source.contains("StardewInteractionHintType.GRAB"),
                "SVE wild trees must use the host grab hint");
        expect(source.contains("getMainHandItem().isEmpty()"),
                "SVE wild tree hint must require an empty hand");
        expect(source.contains("FarmAreaProtectionEvents.canModifyAt"),
                "SVE wild tree hint must honor farm protection");
    }

    private static void dailyWildTreeSpawningStaysHostOwned() throws IOException {
        String managerSource = Files.readString(WILD_GROWTH_MANAGER);
        expect(!managerSource.contains("spawnNaturalFarmSaplings"),
                "wild-tree growth manager must not run a separate all-farm spawning pass");
        expect(!managerSource.contains("FarmInstanceRegistry"),
                "wild-tree growth manager must not enumerate farms");
        expect(!managerSource.contains("LastNaturalFarmSpawnDay"),
                "legacy independent farm-spawn state must not be persisted");

        String adapterSource = Files.readString(DAILY_DEBRIS_ADAPTER);
        expect(adapterSource.contains("StardewFarmDebrisPlacements.register"),
                "daily debris integration must use the host public placement registry");
        expect(adapterSource.contains("Stage.YOUNG_TREE"),
                "daily debris integration must only replace host young-tree placements");
        expect(adapterSource.contains("placeDebrisBlock("),
                "initial farm generation must retain its dedicated placement path");

        ClassNode hostClass = new ClassNode();
        try (InputStream stream = SveTreeRulesTest.class.getResourceAsStream(DAILY_DEBRIS_CLASS)) {
            if (stream == null) throw new AssertionError("Missing host class " + DAILY_DEBRIS_CLASS);
            new ClassReader(stream).accept(hostClass, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        MethodNode target = hostClass.methods.stream()
                .filter(method -> method.name.equals("spawnRandomDebris"))
                .findFirst()
                .orElseThrow(() -> new AssertionError(
                        "StardewCraft daily debris service no longer exposes spawnRandomDebris"));
        boolean usesRegistry = false;
        for (AbstractInsnNode instruction : target.instructions) {
            if (instruction instanceof MethodInsnNode method
                    && method.owner.contains("StardewFarmDebrisPlacementRegistry")
                    && method.name.equals("resolve")) {
                usesRegistry = true;
                break;
            }
        }
        expect(usesRegistry,
                "StardewCraft daily debris service must invoke the public placement registry");
    }

    private static void expect(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    private static void expectEquals(int expected, int actual, String label) {
        if (expected != actual) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
