package com.stardew.craft.sve;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stardew.craft.sve.collection.SveCollectionCatalog;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Locks object metadata that is easy to confuse with acquisition or collection grouping. */
public final class SveObjectMetadataRegressionTest {
    private static final Path SOURCE = Path.of("src/main/java/com/stardew/craft/sve/ModItems.java");
    private static final Path FORAGE_MENU = Path.of(
            "src/main/java/com/stardew/craft/sve/ForageSelectionMenu.java");
    private static final Path CREATIVE_TABS = Path.of(
            "src/main/java/com/stardew/craft/sve/ModCreativeTabs.java");
    private static final Path ASSETS = Path.of("src/main/resources/assets");
    private static final Path DATA = Path.of("src/main/resources/data");

    private static final Set<String> ARTIFACTS = Set.of(
            "amber", "boomerang", "faded_button", "fossilized_apple",
            "old_coin", "rusty_shield", "stone_of_yoba");
    private static final Set<String> MONSTER_LOOT = Set.of(
            "sludge", "supernatural_goo", "swamp_essence", "void_pebble",
            "void_shard", "void_soul", "swirl_stone");

    private SveObjectMetadataRegressionTest() {
    }

    public static void main(String[] args) throws IOException {
        String source = Files.readString(SOURCE);
        validateCollections();
        validateItemTypesAndFishStats(source);
        validateFishCreativePlacement();
        validateMonsterLoot(source);
        validateSmokedFish(source);
        validateFishSmokerCompatibility();
        validateMuseumData();
        validateTailoring();
        System.out.println("SVE object metadata regression suite passed: artifacts="
                + ARTIFACTS.size() + ", fishCollection=43, smokerInputs="
                + SveFishData.SVE_FISH.size());
    }

    private static void validateTailoring() throws IOException {
        var registered = SveTestContentResources.registeredItems();
        var raw = JsonParser.parseString(Files.readString(DATA.resolve("stardewcraftsve/tailoring/materials.json")))
                .getAsJsonObject();
        int colors = 0, medium = 0, strong = 0;
        for (String path : raw.keySet()) {
            expect(registered.contains("stardewcraftsve:" + path), "Unknown material " + path);
            var tags = SveTailoring.tags(path);
            long palette = tags.stream().filter(t -> t.startsWith("color_")).count();
            expect(palette <= 1, "Non-deterministic dye color " + path);
            if (palette == 1) colors++;
            if (tags.contains("dye_medium")) medium++;
            if (tags.contains("dye_strong")) strong++;
        }
        expect(colors == 138 && strong == 8 && medium == 5, "SVE color or strength coverage changed");
        expect(SveTailoring.tags("prismatic_pop").contains("color_prismatic"), "custom dye picker");
        expect(SveTailoring.tags("diamond_flower").containsAll(Set.of("color_light_cyan", "dye_medium", "flower_item")),
                "diamond flower colour and sewing");
        expect(SveTailoring.tags("shark").containsAll(Set.of("category_fish", "fish_ocean", "color_gray")),
                "shark sewing and dye");
        expect(SveTailoring.tags("nectarine").containsAll(Set.of("fruit_tree_item", "season_summer")),
                "summer tree fruit recipe");
        expect(!SveTailoring.tags("void_mayo_sandwich").contains("category_fruits"), "sandwich is not fruit");
        for (var crop : SveCropData.all()) {
            String category = crop.produceType() == SveCropData.ProduceType.FRUIT ? "category_fruits" : "category_vegetable";
            expect(SveTailoring.tags(crop.producePath()).contains(category), "Sewing " + crop.producePath());
        }
        for (var product : SveKegData.all()) {
            expect(SveKegData.byOutputPath(product.outputPath()) == product, "keg product reverse lookup");
            var tags = SveTailoring.tags(product.outputPath());
            expect(tags.contains(product.supportsQuality() ? "alcohol_item" : "juice_item")
                    && tags.size() == 2 && tags.stream().anyMatch(tag -> tag.startsWith("color_")),
                    "Bottle must not inherit raw crop category or strength: " + product.outputPath());
        }
        for (var product : SvePreservesData.preservesJar()) {
            var tags = SveTailoring.tags(product.displayOutputPath());
            expect(tags.contains(product.displayOutputPath().endsWith("_jelly") ? "jelly_item" : "pickle_item")
                    && tags.size() == 2 && tags.stream().anyMatch(tag -> tag.startsWith("color_")),
                    "Preserve must not inherit raw crop category or strength: " + product.displayOutputPath());
        }
        var jelly = Set.of("color_dark_red", "jelly_item", "quality_gold");
        expect(SveTailoring.mergeTags(jelly, Set.of()) == jelly, "plain host material must not change");
        var flavored = SveTailoring.mergeTags(jelly, SveTailoring.tags("salal_berry_jelly"));
        expect(flavored.equals(Set.of("jelly_item", "quality_gold", "color_purple")),
                "the host's default red must not mask the SVE jelly's dye pot");
        expect(SveTailoring.mergeTags(Set.of("color_orange", "item_roe"), Set.of("color_blue"))
                .equals(Set.of("item_roe", "color_blue")), "roe keeps its source colour, not a raw fish recipe");
        expect(SveTailoring.mergeTags(Set.of("color_red"), Set.of("flower_item")).contains("color_red"),
                "a sewing-only tag never clears a colour");
        validateSewingPriority();
    }

    private static void validateSewingPriority() throws IOException {
        // SC chooses the first matching row, so the presence of a tag alone does not prove the result.
        String resource = "/data/stardewcraft/tailoring/recipes.json";
        try (var stream = SveObjectMetadataRegressionTest.class.getResourceAsStream(resource)) {
            if (stream == null) throw new AssertionError("Missing host resource " + resource);
            var recipes = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonArray();
            var expected = Map.ofEntries(
                    Map.entry("cucumber", "(S)1159"), Map.entry("butternut_squash", "(S)1129"),
                    Map.entry("sweet_potato", "(S)1140"), Map.entry("shark", "(S)1259"),
                    Map.entry("viper_eel", "(H)55"), Map.entry("tadpole", "(S)1157"),
                    Map.entry("nectarine", "(P)13"), Map.entry("pear", "(P)12"),
                    Map.entry("winter_star_rose", "(P)2"), Map.entry("salal_berry_wine", "(S)1138"),
                    Map.entry("salal_berry_jelly", "(S)1092"), Map.entry("cucumber_pickles", "(S)1091"),
                    Map.entry("cucumber_juice", "(S)1209"), Map.entry("birch_seed", "(H)53"));
            for (var pair : expected.entrySet()) {
                var tags = new LinkedHashSet<>(SveTailoring.tags(pair.getKey()));
                tags.add("item_" + pair.getKey());
                String found = null;
                for (var element : recipes) {
                    var recipe = element.getAsJsonObject();
                    var feed = recipe.getAsJsonArray("FirstItemTags");
                    if (feed.size() != 1 || !"item_cloth".equals(feed.get(0).getAsString())) continue;
                    var spool = recipe.getAsJsonArray("SecondItemTags");
                    if (!spool.asList().stream().map(JsonElement::getAsString).allMatch(tags::contains)) continue;
                    found = recipe.get("CraftedItemId").getAsString();
                    break;
                }
                expect(pair.getValue().equals(found), "Cloth + " + pair.getKey() + " produced " + found);
            }
        }
    }

    private static void validateCollections() throws IOException {
        Set<String> artifacts = pathsForTab(2);
        expect(artifacts.equals(ARTIFACTS), "Unexpected artifact collection: " + artifacts);

        Set<String> fishCollection = pathsForTab(1);
        Set<String> expectedFishCollection = new LinkedHashSet<>(SveFishData.SVE_FISH);
        expectedFishCollection.remove("razor_trout");
        expectedFishCollection.add("dulse_seaweed");
        expect(fishCollection.size() == 43, "Expected 43 fish collection entries");
        expect(fishCollection.equals(expectedFishCollection),
                "Fish collection must contain category Fish entries, including Dulse but excluding Razor Trout");

        expect(pathsForTab(0).contains("magic_lamp"),
                "Magic Lamp must remain in the shipping collection");

        String creativeTabs = Files.readString(CREATIVE_TABS);
        expect(creativeTabs.contains("output.accept(ModItems.DEBUG_WAND.get())"),
                "Debug Wand must remain available from an SVE creative tab");
    }

    private static void validateItemTypesAndFishStats(String source) {
        expect(source.contains("new SimpleStardewItem(\"stardewcraft.type.monster_loot\", 15000"),
                "Magic Lamp must be monster loot, not an artifact");
        expect(source.contains("new SimpleStardewItem(\"stardewcraft.type.misc\", 1000"),
                "Money Bag must use the miscellaneous type");
        expect(source.contains("new SimpleStardewItem(\"stardewcraft.type.misc\", 10000"),
                "Ornate Treasure Chest must use the miscellaneous type");

        expectFish(source, "sea_sponge", 75, -62, -11, 40, "sinker");
        expectFish(source, "starfish", 150, -50, -9, 75, "sinker");
        expectFish(source, "swamp_crab", 150, 50, 22, 35, "sinker");
    }

    private static void validateFishCreativePlacement() throws IOException {
        String creativeTabs = Files.readString(CREATIVE_TABS);
        int forageStart = creativeTabs.indexOf("CreativeModeTab> FORAGE");
        int fishStart = creativeTabs.indexOf("CreativeModeTab> FISH");
        int fishEnd = creativeTabs.indexOf("CreativeModeTab> FOOD_ARTISAN");
        expect(forageStart >= 0 && fishStart > forageStart && fishEnd > fishStart,
                "Could not identify SVE forage and fish creative tabs");

        String forageSection = creativeTabs.substring(forageStart, fishStart);
        String fishSection = creativeTabs.substring(fishStart, fishEnd);
        String forageMenu = Files.readString(FORAGE_MENU);
        expect(fishSection.contains("for (String path : SveFishData.SVE_FISH)"),
                "Fish creative tab must derive from the canonical fish catalog");
        for (String id : Set.of("SEA_SPONGE", "STARFISH", "SWAMP_CRAB")) {
            expect(!forageSection.contains("ModItems." + id),
                    id + " must not be displayed in the forage creative tab");
            expect(SveFishData.SVE_FISH.contains(id.toLowerCase(java.util.Locale.ROOT)),
                    id + " must be displayed through the canonical fish catalog");
            expect(!forageMenu.contains("FORAGE_" + id + ".get()"),
                    id + " must not be exposed by the forage debug selector");
        }
    }

    private static void validateMonsterLoot(String source) throws IOException {
        for (String id : MONSTER_LOOT) {
            Pattern registration = Pattern.compile(
                    "DeferredHolder<Item, SimpleStardewItem>\\s+"
                            + Pattern.quote(id.toUpperCase())
                            + "\\s*=\\s*ITEMS\\.register\\(\\\""
                            + Pattern.quote(id)
                            + "\\\",\\s*\\(\\) -> new SimpleStardewItem\\("
                            + "\\\"stardewcraft\\.type\\.monster_loot\\\"",
                    Pattern.DOTALL);
            expect(registration.matcher(source).find(),
                    id + " must be non-quality monster loot");
        }

        Set<String> monsterDropTag = readNamespacedValues(
                DATA.resolve("stardewcraft/tags/item/monster_drops.json"));
        expect(monsterDropTag.equals(MONSTER_LOOT),
                "Monster-drop tag differs: " + monsterDropTag);

        String forageMenu = Files.readString(FORAGE_MENU);
        for (String id : MONSTER_LOOT) {
            expect(!forageMenu.contains("FORAGE_" + id.toUpperCase() + ".get()"),
                    id + " must not be exposed by the forage debug selector");
        }
    }

    private static void expectFish(
            String source,
            String id,
            int price,
            int energy,
            int health,
            int difficulty,
            String behavior
    ) {
        Pattern pattern = Pattern.compile(
                "ITEMS\\.register\\(\\\"" + Pattern.quote(id) + "\\\",\\s*\\(\\) -> new FishItem\\("
                        + "\\s*new int\\[\\]\\{" + price + ",[^}]+},"
                        + "\\s*new int\\[\\]\\{" + energy + ",[^}]+},"
                        + "\\s*new int\\[\\]\\{" + health + ",[^}]+},"
                        + "\\s*" + difficulty + ", \\\"" + behavior + "\\\"",
                Pattern.DOTALL);
        expect(pattern.matcher(source).find(), "Incorrect FishItem metadata for " + id);
    }

    private static void validateSmokedFish(String source) throws IOException {
        Set<String> expected = Set.copyOf(SveFishData.SVE_FISH);
        expect(expected.size() == 43, "Expected 43 category -4 smoker inputs");
        expect(!expected.contains("dulse_seaweed"), "Dulse Seaweed must not be smokeable");
        expect(!SveContentAcquisitionCatalog.exclusions().containsKey(
                        "stardewcraftsve:smoked_sea_sponge"),
                "Ginger Island Sea Sponge must unlock its smoked variant");
        expect(SveContentAcquisitionCatalog.exclusions().containsKey(
                        "stardewcraftsve:smoked_swamp_crab"),
                "Smoked Swamp Crab must remain planned until its SVE resource zone is ported");

        expect(source.contains("SveFishData.SVE_FISH.stream().map(ModItems::registerSmokedFish)"),
                "Smoked fish registrations must derive from the canonical fish catalog");
        expect(!Pattern.compile("SMOKED_FISH_ITEMS\\.register\\(\"smoked_[^\"]+\"")
                        .matcher(source).find(),
                "Smoked fish must not return to per-fish hand-written registrations");

        Set<String> fishTag = readNamespacedValues(DATA.resolve("stardewcraft/tags/item/fishes.json"));
        expect(fishTag.equals(expected), "Fish item tag differs from smoker inputs: " + fishTag);

        JsonObject smoker = JsonParser.parseString(Files.readString(
                DATA.resolve("stardewcraft/artisan/sve_fish_smoker.json"))).getAsJsonObject();
        Set<String> recipeInputs = new LinkedHashSet<>();
        for (JsonElement recipe : smoker.getAsJsonArray("recipes")) {
            recipeInputs.add(path(recipe.getAsJsonObject().get("input").getAsString()));
        }
        expect(recipeInputs.equals(expected), "Fish smoker recipes differ: " + recipeInputs);

        for (String fish : expected) {
            expect(Files.isRegularFile(ASSETS.resolve(
                    "stardewcraft/textures/item/fish/smoked/" + fish + ".png")),
                    "Missing smoked texture for " + fish);
            for (String namespace : Set.of("stardewcraft", "stardewcraftsve")) {
                for (String suffix : Set.of("", "_base", "_base_silver", "_base_gold",
                        "_base_iridium", "_silver", "_gold", "_iridium")) {
                    expect(Files.isRegularFile(ASSETS.resolve(namespace + "/models/item/smoked_"
                                    + fish + suffix + ".json")),
                            "Missing smoked model for " + namespace + ":" + fish + suffix);
                }
            }
        }
    }

    private static void validateFishSmokerCompatibility() throws IOException {
        String machines = Files.readString(SOURCE.resolveSibling("SveArtisanMachines.java"));
        expect(machines.contains("StardewArtisanResolvers.registerSmokedOutput(")
                        && machines.contains("StardewArtisanResolvers.registerSeedMakerOutput(")
                        && machines.contains("StardewMachineTypes.register("),
                "The archive and runtime must share the public machine types and output resolvers");
        expect(Files.readString(SOURCE.resolveSibling("StardewcraftsveMod.java"))
                        .contains("SveArtisanMachines.register();"),
                "SVE must register its machine descriptors before the JEI registry freezes");
    }

    private static void validateMuseumData() throws IOException {
        Set<String> artifactTag = readNamespacedValues(
                DATA.resolve("stardewcraft/tags/item/artifacts.json"));
        expect(artifactTag.equals(ARTIFACTS), "Artifact tag differs: " + artifactTag);

        JsonObject reward = JsonParser.parseString(Files.readString(DATA.resolve(
                "stardewcraftsve/museum_rewards/rewards/galdoran_gem.json"))).getAsJsonObject();
        Set<String> sveRequirements = new LinkedHashSet<>();
        for (JsonElement value : reward.getAsJsonArray("required_items")) {
            String id = value.getAsString();
            if (id.startsWith("stardewcraftsve:")) sveRequirements.add(path(id));
        }
        expect(sveRequirements.equals(ARTIFACTS),
                "Galdoran reward must require exactly the seven SVE artifacts: " + sveRequirements);
        expectQueuedMail(reward, "gunther_museum_complete");

        JsonObject funding = JsonParser.parseString(Files.readString(DATA.resolve(
                "stardewcraftsve/museum_rewards/rewards/museum_60_funding.json"))).getAsJsonObject();
        expectQueuedMail(funding, "gunther_museum_60");
    }

    private static void expectQueuedMail(JsonObject reward, String mailId) {
        JsonArray actions = reward.getAsJsonArray("rewards");
        expect(actions != null && actions.size() == 1,
                "Museum reward must contain exactly one queue-mail action for " + mailId);
        JsonObject action = actions.get(0).getAsJsonObject();
        expect("stardewcraftsve:queue_mail".equals(action.get("type").getAsString())
                        && action.getAsJsonObject("data") != null
                        && mailId.equals(action.getAsJsonObject("data")
                        .get("mail").getAsString()),
                "Museum reward no longer queues expected mail " + mailId);
    }

    private static Set<String> pathsForTab(int tab) {
        Set<String> result = new LinkedHashSet<>();
        for (String id : SveCollectionCatalog.configuredItemIdsForTab(tab)) result.add(path(id));
        return Set.copyOf(result);
    }

    private static Set<String> readNamespacedValues(Path file) throws IOException {
        JsonArray values = JsonParser.parseString(Files.readString(file))
                .getAsJsonObject().getAsJsonArray("values");
        Set<String> result = new LinkedHashSet<>();
        for (JsonElement value : values) {
            String id = value.getAsString();
            if (id.startsWith("stardewcraftsve:")) result.add(path(id));
        }
        return Set.copyOf(result);
    }

    private static String path(String id) {
        return id.substring(id.indexOf(':') + 1);
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
