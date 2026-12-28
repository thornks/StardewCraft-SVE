package com.stardew.craft.sve;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stardew.craft.api.v1.communitycenter.StardewBundleDefinition;
import com.stardew.craft.api.v1.communitycenter.StardewCommunityCenterVariants;
import com.stardew.craft.communitycenter.data.BundleDefinition;
import com.stardew.craft.communitycenter.data.BundleIngredient;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;

/** Pure catalog regression checks; no Minecraft world or client is required. */
public final class SveBundleRegressionTest {
    private static final int[] BUNDLE_IDS = {
            0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11,
            13, 14, 15, 16, 17, 19, 20, 21, 22, 23, 24, 25, 26,
            31, 32, 33, 34, 35, 36
    };

    private SveBundleRegressionTest() {
    }

    public static void main(String[] args) throws IOException {
        List<BundleDefinition> base = baseCatalog();
        SveCommunityBundles.Snapshot prepared = SveCommunityBundles.prepare(base);
        verifyPublicVariants(prepared);
        verifyReplacedBundles(base);
        SveCommunityBundles.Catalog catalog = prepared.catalog();
        Map<Integer, BundleDefinition> standard = catalog.standard();
        Map<Integer, BundleDefinition> hard = catalog.hard();

        expectEquals(BUNDLE_IDS.length, standard.size(), "standard bundle count");
        expectEquals(BUNDLE_IDS.length, hard.size(), "hard bundle count");
        expectEquals(5, standard.get(0).ingredients().size(), "standard spring slots");
        expectEquals(5, standard.get(0).requiredCount(), "standard spring required count");
        expectEquals(5, hard.get(0).ingredients().getLast().stack(), "hard SVE crop quantity");
        expectEquals(0, hard.get(0).ingredients().getLast().quality(), "hard crop quality");
        expectEquals(11, standard.get(5).ingredients().size(), "standard artisan slots");
        expectEquals(11, hard.get(5).ingredients().size(), "hard artisan slots");
        expectEquals(1, hard.get(23).requiredCount(), "hard vault required count");
        expectEquals(5_000, hard.get(23).ingredients().getFirst().stack(), "hard vault amount");
        BundleDefinition baseMissing = base.stream()
                .filter(bundle -> bundle.bundleId() == 36)
                .findFirst()
                .orElseThrow();
        for (var cinema : List.of(standard.get(36), hard.get(36))) {
            boolean difficult = cinema == hard.get(36);
            expectEquals(7, cinema.totalSlots(), "cinema choices");
            expectEquals(6, cinema.requiredCount(), "cinema completion goal");
            expectEquals(baseMissing.rewardString(), cinema.rewardString(), "host controls cinema rewards");
            for (int i = 0; i < 6; i++) {
                var original = baseMissing.ingredients().get(i);
                expectEquals(new BundleIngredient(original.itemId(), original.sdvId(), original.category(),
                        original.stack() * (difficult ? 2 : 1), original.quality()), cinema.ingredients().get(i),
                        "cinema quantity and quality at slot " + i);
            }
            var fish = cinema.ingredients().getLast();
            expectEquals(difficult ? "stardewcraftsve:shiny_lunaloo" : "stardewcraftsve:shark",
                    fish.itemId(), "cinema fish");
            expect(fish.stack() == 1 && fish.quality() == 0, "cinema fish is one of any quality");
        }

        Set<String> sveIngredients = SveCommunityBundles.sveIngredientIds(catalog);
        expectEquals(28, sveIngredients.size(), "playable SVE bundle ingredient count");
        expect(sveIngredients.containsAll(Set.of("stardewcraftsve:shark", "stardewcraftsve:shiny_lunaloo")),
                "acquisition checks include both cinema fish");

        Map<String, com.google.gson.JsonElement> resources = SveTestContentResources.loadResources();
        Set<String> registeredItems = SveTestContentResources.registeredItems();
        SveContentAcquisitionService.Snapshot acquisition =
                SveContentAcquisitionService.inspect(resources, registeredItems);
        List<String> acquisitionProblems = SveBundleAudit.acquisitionProblems(catalog, acquisition);
        expect(acquisitionProblems.isEmpty(),
                "playable bundle acquisition problems: " + acquisitionProblems);

        Map<String, com.google.gson.JsonElement> withoutSeedShop = new LinkedHashMap<>(resources);
        withoutSeedShop.remove("stardewcraft:shops/seed_shop.json");
        SveContentAcquisitionService.Snapshot brokenAcquisition =
                SveContentAcquisitionService.inspect(withoutSeedShop, registeredItems);
        expect(containsProblem(
                        SveBundleAudit.acquisitionProblems(catalog, brokenAcquisition),
                        "stardewcraftsve:cucumber"),
                "bundle audit must fail when the effective cucumber shop route is removed");
        SveAcquisitionEntrypoints acceptedEntrypoints =
                SveAcquisitionEntrypoints.fromResources(resources);
        SveContentAcquisitionService.Snapshot retainedShopSnapshot =
                SveContentAcquisitionService.inspect(
                        withoutSeedShop, registeredItems, acceptedEntrypoints);
        expect(!containsProblem(
                        SveBundleAudit.acquisitionProblems(catalog, retainedShopSnapshot),
                        "stardewcraftsve:cucumber"),
                "rejected shop candidates must not replace the last accepted snapshot");

        Map<String, com.google.gson.JsonElement> withoutSveFishing = new LinkedHashMap<>(resources);
        withoutSveFishing.remove("stardewcraftsve:fishing/locations/sve_fish.json");
        SveContentAcquisitionService.Snapshot brokenFishing =
                SveContentAcquisitionService.inspect(withoutSveFishing, registeredItems);
        expect(containsProblem(
                        SveBundleAudit.acquisitionProblems(catalog, brokenFishing),
                        "stardewcraftsve:big_bark_burger"),
                "bundle audit must follow indirect Puppyfish recipe dependencies");
        SveContentAcquisitionService.Snapshot retainedFishingSnapshot =
                SveContentAcquisitionService.inspect(
                        withoutSveFishing, registeredItems, acceptedEntrypoints);
        expect(!containsProblem(
                        SveBundleAudit.acquisitionProblems(catalog, retainedFishingSnapshot),
                        "stardewcraftsve:big_bark_burger"),
                "resource candidates must not replace the effective fishing snapshot");

        SveCommunityBundles.Catalog unregisteredCatalog = withIngredient(
                catalog, "stardewcraftsve:test_unregistered_bundle_item");
        expect(containsProblem(
                        SveBundleAudit.acquisitionProblems(unregisteredCatalog, acquisition),
                        "is not registered"),
                "bundle audit must reject unregistered ingredients");
        SveCommunityBundles.Catalog excludedCatalog = withIngredient(
                catalog, "stardewcraftsve:void_mayo_sandwich");
        expect(containsProblem(
                        SveBundleAudit.acquisitionProblems(excludedCatalog, acquisition),
                        "not survival-obtainable"),
                "bundle audit must reject explicitly excluded ingredients");

        List<BundleDefinition> playableOnly = base.stream()
                .filter(bundle -> SveCommunityBundles.isImplementedBundleArea(bundle.areaId()))
                .toList();
        SveCommunityBundles.Catalog playableCatalog = SveCommunityBundles.buildCatalogs(playableOnly);
        expectEquals(BUNDLE_IDS.length, playableCatalog.standard().size(), "all seven areas are playable");
        expectEquals(playableCatalog.standard().keySet(), playableCatalog.hard().keySet(),
                "playable-only catalog parity");

        BundleDefinition futureHostBundle = new BundleDefinition(
                99, 7, "Future Host Bundle", "test.bundle.future", "", List.of(
                new BundleIngredient("base:future", "base:future", 0, 1, 0)), 0, 1);
        List<BundleDefinition> withFutureArea = new ArrayList<>(base);
        withFutureArea.add(futureHostBundle);
        SveCommunityBundles.Catalog futureCatalog = SveCommunityBundles.buildCatalogs(withFutureArea);
        expectEquals(futureHostBundle, futureCatalog.standard().get(99),
                "future host area must pass through standard catalog");
        expectEquals(futureHostBundle, futureCatalog.hard().get(99),
                "future host area must pass through hard catalog");

        SveBundleDifficultyData data = new SveBundleDifficultyData();
        java.util.UUID oldOwner = java.util.UUID.randomUUID();
        java.util.UUID newOwner = java.util.UUID.randomUUID();
        data.setHard(oldOwner, true);
        data.transfer(oldOwner, newOwner);
        expect(data.isHard(newOwner), "hard mode transfer");
        data.transfer(newOwner, oldOwner);
        expect(!data.isHard(newOwner), "hard mode reverse transfer cleanup");
        data.setHard(oldOwner, false);
        data.transfer(oldOwner, newOwner);
        expect(!data.isHard(newOwner), "standard mode transfer must remain standard");

        System.out.println("SVE bundle regression suite passed");
    }

    private static boolean containsProblem(List<String> problems, String fragment) {
        return problems.stream().anyMatch(problem -> problem.contains(fragment));
    }

    private static SveCommunityBundles.Catalog withIngredient(
            SveCommunityBundles.Catalog catalog,
            String itemId
    ) {
        Map<Integer, BundleDefinition> standard = new LinkedHashMap<>(catalog.standard());
        Map<Integer, BundleDefinition> hard = new LinkedHashMap<>(catalog.hard());
        standard.put(0, appendIngredient(standard.get(0), itemId));
        hard.put(0, appendIngredient(hard.get(0), itemId));
        return new SveCommunityBundles.Catalog(standard, hard);
    }

    private static BundleDefinition appendIngredient(BundleDefinition definition, String itemId) {
        List<BundleIngredient> ingredients = new ArrayList<>(definition.ingredients());
        ingredients.add(new BundleIngredient(itemId, itemId, 0, 1, 0));
        return new BundleDefinition(
                definition.bundleId(), definition.areaId(), definition.internalName(),
                definition.displayNameKey(), definition.rewardString(), List.copyOf(ingredients),
                definition.color(), definition.requiredCount());
    }

    private static void verifyReplacedBundles(List<BundleDefinition> base) {
        Map<Integer, BundleDefinition> map = new LinkedHashMap<>();
        for (var def : base) map.put(def.bundleId(), def);
        var spring = map.get(0);
        var custom = new BundleDefinition(0, 0, "Custom", "other:custom", "", spring.ingredients(), 0, 4);
        var artisan = map.get(5);
        var reordered = new BundleDefinition(5, artisan.areaId(), artisan.internalName(),
                artisan.displayNameKey(), artisan.rewardString(), artisan.ingredients().reversed(),
                artisan.color(), artisan.requiredCount());
        var cinema = map.get(36);
        var differentGoal = new BundleDefinition(36, 6, cinema.internalName(), cinema.displayNameKey(),
                cinema.rewardString(), cinema.ingredients(), cinema.color(), 4);
        var customCinema = SveCommunityBundles.buildCatalogs(List.of(differentGoal));
        expectEquals(differentGoal, customCinema.standard().get(36), "preserve custom cinema goal");
        expectEquals(differentGoal, customCinema.hard().get(36), "preserve custom hard cinema goal");
        var catalog = SveCommunityBundles.buildCatalogs(List.of(custom, reordered, map.get(14)));
        for (var variant : List.of(catalog.standard(), catalog.hard())) {
            expectEquals(Set.of(0, 5, 14), variant.keySet(), "do not restore removed host definitions");
            expectEquals(custom, variant.get(0), "unrelated bundle reusing a numeric id");
            expectEquals(reordered, variant.get(5), "protect reordered artisan slots");
            expectEquals(4, variant.get(14).totalSlots(), "unmodified summer foraging must still be patched");
        }
    }

    private static void verifyPublicVariants(SveCommunityBundles.Snapshot prepared) {
        var earlier = ResourceLocation.parse("other:custom");
        var base = prepared.base();
        var source = new StardewCommunityCenterVariants.Catalog(
                List.of(earlier), List.of(base.get(23), base.get(0), base.get(36)));
        var standard = prepared.select(source, false);
        var hard = prepared.select(source, true);
        expectEquals(List.of(earlier, ResourceLocation.parse("stardewcraftsve:hard")),
                hard.variantIds(), "append variant without losing an earlier provider");
        expectEquals(3, hard.definitions().size(), "do not recreate removed bundles");
        expectEquals(5_000, hard.definitions().getFirst().ingredients().getFirst().count(),
                "vault cost in public DTO");
        expectEquals(5, hard.definitions().get(1).ingredients().getLast().count(), "hard spring crop");
        expectEquals(1, standard.definitions().get(1).ingredients().getLast().count(), "standard spring crop");
        expectEquals(4, source.definitions().get(1).totalSlots(), "host snapshot is immutable");
        expectEquals(7, hard.definitions().getLast().totalSlots(), "seven cinema choices via public API");
        expectEquals(6, standard.definitions().getLast().requiredCount(), "six cinema donations");
        expect(prepared.select(hard, true) == null, "must not duplicate SVE variant");
        var spring = base.get(0);
        var custom = new StardewBundleDefinition(0, spring.areaId(), spring.internalName(),
                spring.displayNameKey(), "O 12 3", spring.ingredients(), spring.color(), 1);
        var merged = prepared.select(new StardewCommunityCenterVariants.Catalog(
                List.of(earlier), List.of(custom, base.get(23))), true);
        expectEquals(custom, merged.definitions().getFirst(), "preserve another provider's edited bundle");

        var slots = new LinkedHashMap<Integer, boolean[]>();
        boolean[] shorter = {true, false, false};
        boolean[] longer = {true, false, false, false, false, true, true};
        slots.put(0, shorter);
        slots.put(36, new boolean[]{true, false, true, true, false, false});
        slots.put(23, longer);
        expect(!SveCommunityBundles.expandShortSlots(prepared, merged, slots, -1),
                "do not migrate an earlier provider's slots or a host-only bundle");
        expect(!SveCommunityBundles.expandShortSlots(prepared, source, slots, 0),
                "no migration without a selected SVE variant");
        expect(SveCommunityBundles.expandShortSlots(prepared, hard, slots, 0),
                "expand old short arrays on the first deposit");
        expect(slots.get(0).length == 5 && slots.get(0)[0] && !slots.get(0)[4],
                "preserve existing progress when adding slots");
        expect(slots.get(23) == longer && slots.get(36).length == 6, "never truncate or change unrelated slots");
        expect(SveCommunityBundles.expandShortSlots(prepared, hard, slots, -1), "upgrade cinema on sync");
        expect(java.util.Arrays.equals(slots.get(36), new boolean[]{true, false, true, true, false, false, false}),
                "preserve donations without checking the new fish");
        expect(!prepared.mayExpand(0, 5) && !prepared.mayExpand(999, 0), "skip normal and unknown slots");
        expect(!SveCommunityBundles.expandShortSlots(prepared, hard, slots, -1), "migration must be idempotent");
        slots.put(0, shorter);
        var later = hard.withVariant(ResourceLocation.parse("other:later"), List.of(custom));
        expect(!SveCommunityBundles.expandShortSlots(prepared, later, slots, 0),
                "do not expand a later provider's edited definition");
        expect(SveCommunityBundles.expandShortSlots(prepared, standard, slots, -1),
                "sync expands existing short slots even before a deposit");
    }

    private static List<BundleDefinition> baseCatalog() throws IOException {
        // Read the pinned host directly. Fixture slot counts drifted from the real foraging/artisan bundles.
        List<BundleDefinition> result = new ArrayList<>();
        try (var host = new ZipFile(System.getProperty("sve.test.hostJar"))) {
            JsonObject ids = read(host, "bundle_item_map.json");
            JsonObject bundles = read(host, "bundles.json").getAsJsonObject("bundles");
            for (String key : bundles.keySet()) {
                JsonObject bundle = bundles.getAsJsonObject(key);
                String[] tokens = bundle.get("ingredients").getAsString().trim().split("\\s+");
                expect(tokens.length % 3 == 0, "malformed ingredient triple in bundle " + key);
                List<BundleIngredient> ingredients = new ArrayList<>();
                for (int i = 0; i < tokens.length; i += 3) {
                    String id = tokens[i];
                    int category = id.startsWith("-") ? Integer.parseInt(id) : 0;
                    String name = category == 0 ? ids.get(id).getAsString() : null;
                    ingredients.add(new BundleIngredient(name, id, category,
                            Integer.parseInt(tokens[i + 1]), Integer.parseInt(tokens[i + 2])));
                }
                result.add(new BundleDefinition(Integer.parseInt(key), bundle.get("areaId").getAsInt(),
                        bundle.get("internalName").getAsString(), bundle.get("displayNameKey").getAsString(),
                        bundle.has("reward") ? bundle.get("reward").getAsString() : "", List.copyOf(ingredients),
                        bundle.get("color").getAsInt(), bundle.get("requiredCount").getAsInt()));
            }
        }
        return result;
    }

    private static JsonObject read(ZipFile host, String name) throws IOException {
        var entry = host.getEntry("data/stardewcraft/communitycenter/" + name);
        expect(entry != null, "missing host community-center resource " + name);
        try (var reader = new InputStreamReader(host.getInputStream(entry), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static void expect(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    private static void expectEquals(Object expected, Object actual, String label) {
        if (!expected.equals(actual)) {
            throw new AssertionError(label + ": expected " + expected + ", got " + actual);
        }
    }
}
