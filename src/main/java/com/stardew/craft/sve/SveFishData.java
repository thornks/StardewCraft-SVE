package com.stardew.craft.sve;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Canonical SVE fish catalog, derived from the addon's bundled fishing-rule resource. */
public final class SveFishData {
    private static final String CATALOG_RESOURCE =
            "/data/stardewcraftsve/fishing/locations/sve_fish.json";

    public static final String DULSE = "dulse_seaweed";
    private record Catalog(List<String> fish, List<String> collection, Set<String> catchable) {}
    private static final Catalog CATALOG = loadCatalog();

    /** Only FishItem registrations get pond, smoker, aquarium and 3D fish resources. */
    public static final List<String> SVE_FISH = CATALOG.fish();
    public static final List<String> FISH_COLLECTION_ITEMS = CATALOG.collection();
    /** A shop or pond source is not a rod catch. Use the shipped pool's display-only flags. */
    public static final Set<String> CATCHABLE_COLLECTION_ITEMS = CATALOG.catchable();

    private SveFishData() {
    }

    private static Catalog loadCatalog() {
        try (InputStream input = SveFishData.class.getResourceAsStream(CATALOG_RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("Missing canonical SVE fish catalog " + CATALOG_RESOURCE);
            }
            JsonObject root = JsonParser.parseReader(
                    new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!root.has("fish") || !root.get("fish").isJsonArray()) {
                throw new IllegalStateException("Canonical SVE fish catalog has no fish array");
            }

            List<String> paths = new ArrayList<>();
            Set<String> catchable = new HashSet<>();
            Set<String> unique = new HashSet<>();
            for (JsonElement element : root.getAsJsonArray("fish")) {
                JsonObject rule = element.getAsJsonObject();
                String path = requiredString(rule, "id");
                String item = requiredString(rule, "item");
                String expectedItem = StardewcraftsveMod.MODID + ":" + path;
                if (!expectedItem.equals(item)) {
                    throw new IllegalStateException(
                            "Fish rule " + path + " points to " + item + ", expected " + expectedItem);
                }
                if (!unique.add(path)) {
                    throw new IllegalStateException("Duplicate fish rule " + path);
                }
                paths.add(path);
                if (!rule.has("displayOnly") || !rule.get("displayOnly").getAsBoolean()) {
                    catchable.add(path);
                }
            }

            List<String> sorted = paths.stream().sorted().toList();
            if (!paths.equals(sorted)) {
                throw new IllegalStateException("Canonical SVE fish catalog must be sorted by id");
            }
            List<String> collection = paths.stream().filter(path -> !path.equals("razor_trout")).toList();
            catchable.retainAll(collection);
            return new Catalog(paths.stream().filter(path -> !path.equals(DULSE)).toList(),
                    collection, Set.copyOf(catchable));
        } catch (IOException | RuntimeException exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    /** AquariumRules uses the original aquarium codes, not pond-jump or fishing difficulty rules. */
    public static String aquariumMovement(String path) {
        if (java.util.Collections.binarySearch(SVE_FISH, path) < 0) return "";
        return switch (path) {
            case "sea_sponge" -> "static";
            case "starfish", "swamp_crab" -> "front_crawl";
            case "snatcher_worm", "water_grub" -> "crawl";
            case "frog", "fiber_goby" -> "ground";
            case "baby_lunaloo", "lunaloo", "shiny_lunaloo", "seahorse" -> "float";
            case "viper_eel", "void_eel" -> "eel";
            default -> "fish";
        };
    }

    private static String requiredString(JsonObject object, String field) {
        if (!object.has(field) || !object.get(field).isJsonPrimitive()) {
            throw new IllegalStateException("Fish rule is missing " + field);
        }
        String value = object.get(field).getAsString();
        if (value.isBlank()) {
            throw new IllegalStateException("Fish rule has blank " + field);
        }
        return value;
    }
}
