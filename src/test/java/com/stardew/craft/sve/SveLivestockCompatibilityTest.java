package com.stardew.craft.sve;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.stardew.craft.animal.model.FarmAnimalDefinition;
import com.stardew.craft.animal.model.FarmAnimalDefinitions;
import com.stardew.craft.animal.rule.AnimalDayReducer;
import com.stardew.craft.animal.runtime.LivestockSpecies;
import com.stardew.craft.sve.animal.SveAnimalRules;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Offline checks for the live livestock data path used by the SVE goose and camel.
 *
 * <p>The test deliberately decodes the same data resources through the host's transactional
 * {@link FarmAnimalDefinitions} decoder. This catches a valid-looking JSON file that the host
 * would reject at reload (wrong field names, bad resource IDs, or an incomplete produce entry).
 * The host's decoder test hooks are package-private, so reflection is used here rather than
 * making an internal host class part of the SVE API surface.
 */
public final class SveLivestockCompatibilityTest {
    private static final Path DATA_ROOT = Path.of(
            "src/main/resources/data/stardewcraftsve/stardewcraft/farm_animals");

    private SveLivestockCompatibilityTest() {
    }

    public static void main(String[] args) throws Exception {
        Map<ResourceLocation, JsonElement> resources = loadDefinitions();
        expect(!resources.isEmpty(), "SVE farm-animal definition resource is missing");

        installDecodedSnapshot(resources);
        FarmAnimalDefinition goose = require("goose");
        FarmAnimalDefinition camel = require("camel");

        verifyDefinition(goose, "coop", 6_000, 12_000, 5, 2,
                "stardewcraftsve:goose_egg", true);
        verifyDefinition(camel, "barn", 12_000, 28_616, 5, 2,
                "stardewcraftsve:camel_wool", false);
        verifyRuntimeSpecies(goose, camel);
        verifyReducerGrowthAndCooldown(goose);

        System.out.println("SVE livestock compatibility suite passed: goose/camel data decoded and runtime rules verified");
    }

    private static Map<ResourceLocation, JsonElement> loadDefinitions() throws IOException {
        if (!Files.isDirectory(DATA_ROOT)) {
            return Map.of();
        }
        Map<ResourceLocation, JsonElement> result = new LinkedHashMap<>();
        try (Stream<Path> paths = Files.list(DATA_ROOT)) {
            for (Path path : paths.filter(Files::isRegularFile)
                    .filter(value -> value.getFileName().toString().endsWith(".json"))
                    .sorted().toList()) {
                String relative = DATA_ROOT.relativize(path).toString()
                        .replace(path.getFileSystem().getSeparator(), "/");
                String resourcePath = "stardewcraft/farm_animals/"
                        + relative.substring(0, relative.length() - ".json".length());
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(
                        StardewcraftsveMod.MODID, resourcePath);
                result.put(id, JsonParser.parseString(Files.readString(path)));
            }
        }
        return Map.copyOf(result);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void installDecodedSnapshot(Map<ResourceLocation, JsonElement> resources)
            throws ReflectiveOperationException {
        Method decode = FarmAnimalDefinitions.class.getDeclaredMethod(
                "decodeForTests", Map.class);
        decode.setAccessible(true);
        Object snapshot = invoke(decode, null, resources);

        Method install = FarmAnimalDefinitions.class.getDeclaredMethod(
                "installForTests", snapshot.getClass());
        install.setAccessible(true);
        invoke(install, null, snapshot);
    }

    private static FarmAnimalDefinition require(String id) {
        FarmAnimalDefinition definition = FarmAnimalDefinitions.find(id);
        expect(definition != null, "Decoded SVE definition is missing: " + id);
        return definition;
    }

    private static void verifyDefinition(
            FarmAnimalDefinition definition,
            String family,
            int rawPurchasePrice,
            int rawSellPrice,
            int daysToMature,
            int daysToProduce,
            String produce,
            boolean canPregnant
    ) {
        expectEquals(family, definition.family(), definition.id() + " family");
        expectEquals(rawPurchasePrice, definition.purchasePrice(),
                definition.id() + " raw purchase price");
        expectEquals(rawSellPrice, definition.sellPrice(),
                definition.id() + " raw sell price");
        // LivestockShop quotes and charges twice the source price. Check the actual player-facing contract.
        expectEquals(SveAnimalRules.purchasePrice(definition.id()), LivestockSpecies.parse(definition.id()).price(),
                definition.id() + " effective Marnie price");
        expectEquals(daysToMature, definition.daysToMature(),
                definition.id() + " maturity");
        expectEquals(daysToProduce, definition.daysToProduce(),
                definition.id() + " production interval");
        expectEquals(ResourceLocation.parse(produce), definition.produceItemId(),
                definition.id() + " produce");
        expectEquals(canPregnant, definition.canGetPregnant(),
                definition.id() + " reproduction rule");
        expectEquals(FarmAnimalDefinition.HarvestType.DROP_OVERNIGHT,
                definition.harvestType(), definition.id() + " harvest mode");
        expect(!definition.produce().isEmpty(), definition.id() + " has no produce entry");
        expect(ResourceLocation.parse(produce).equals(definition.produce().getFirst().itemId()),
                definition.id() + " produce entry does not match the public item");
    }

    private static void verifyRuntimeSpecies(
            FarmAnimalDefinition goose,
            FarmAnimalDefinition camel
    ) {
        LivestockSpecies gooseSpecies = LivestockSpecies.parse(goose.id());
        LivestockSpecies camelSpecies = LivestockSpecies.parse(camel.id());
        expect(gooseSpecies.known() && gooseSpecies.hasDefaultBehavior(),
                "goose remains unknown to the new livestock runtime");
        expect(camelSpecies.known() && camelSpecies.hasDefaultBehavior(),
                "camel remains unknown to the new livestock runtime");
        expectEquals(SveAnimalRules.GOOSE_ID, gooseSpecies.id(), "goose species ID");
        expectEquals(SveAnimalRules.CAMEL_ID, camelSpecies.id(), "camel species ID");
        expect(!camelSpecies.pregnancy(), "camel reproduction toggle is enabled");
        expect(gooseSpecies.pregnancy(), "goose reproduction toggle is disabled");
        expect(goose.canSwim() && !camel.canSwim(), "only goose can swim");
        expect(goose.babiesFollowAdults() && camel.babiesFollowAdults(), "young animals follow their herd");
        expectEquals(2, goose.grassEatAmount(), "goose grass portions");
        expectEquals(3, camel.grassEatAmount(), "camel grass portions");
        expectEquals("stardewcraftsve:entity.goose.call", goose.soundEventId().toString(), "goose voice");
        expectEquals("stardewcraftsve:entity.camel.call", camel.soundEventId().toString(), "camel voice");
    }

    private static void verifyReducerGrowthAndCooldown(FarmAnimalDefinition definition) {
        AnimalDayReducer.State state = new AnimalDayReducer.State(
                0, 0, 500, 200, 255, 1, true, false, true, 0, "", 0);
        AnimalDayReducer.BeginResult begin = AnimalDayReducer.begin(
                new AnimalDayReducer.BeginInput(
                        definition, state,
                        AnimalDayReducer.HomeSituation.INSIDE_DOOR_OPEN,
                        1_560));
        expectEquals(2, begin.state().daysSinceLastProduce(),
                definition.id() + " daily cooldown was not incremented");
        AnimalDayReducer.FinishResult finish = AnimalDayReducer.finish(
                new AnimalDayReducer.FinishInput(
                        definition, begin.state(), false, true, true, false,
                        true, false, false, 0.0D, null,
                        List.of(new AnimalDayReducer.ProduceCandidate(
                                definition.produceItemId(), 0)), List.of()),
                new AnimalDayReducer.RandomPort() {
                    @Override
                    public double nextDouble() {
                        return 0.0D;
                    }

                    @Override
                    public int nextInt(int bound) {
                        return 0;
                    }
                });
        expectEquals(1, finish.state().ageDays(),
                definition.id() + " did not advance growth by one day");
        expectEquals(2, finish.state().daysSinceLastProduce(),
                definition.id() + " custom production path unexpectedly changed cooldown");
    }

    private static Object invoke(Method method, Object receiver, Object... args)
            throws ReflectiveOperationException {
        try {
            return method.invoke(receiver, args);
        } catch (InvocationTargetException exception) {
            Throwable cause = exception.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw exception;
        }
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void expectEquals(Object expected, Object actual, String message) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(message + ": expected " + expected + ", got " + actual);
        }
    }
}
