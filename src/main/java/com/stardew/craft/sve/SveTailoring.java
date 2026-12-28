package com.stardew.craft.sve;

import com.google.gson.JsonParser;
import com.stardew.craft.item.SpecificBaitItem;
import com.stardew.craft.item.artisan.PreserveType;
import com.stardew.craft.item.artisan.PreservesItem;
import com.stardew.craft.item.artisan.SmokedFishItem;
import com.stardew.craft.specialorder.SpecialOrderContextTagService;
import com.stardew.craft.sve.tree.SveFruitTreeType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** SVE Data/Objects material tags, projected onto the host's dye palette and ordered sewing recipes. */
public final class SveTailoring {
    private static final String RESOURCE = "/data/stardewcraftsve/tailoring/materials.json";
    private static final Map<String, Set<String>> MATERIALS = load();

    private SveTailoring() {}

    private static Map<String, Set<String>> load() {
        var materials = new HashMap<String, Set<String>>();
        try (var reader = new InputStreamReader(Objects.requireNonNull(
                SveTailoring.class.getResourceAsStream(RESOURCE), RESOURCE), StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> {
                var tags = new LinkedHashSet<String>();
                entry.getValue().getAsJsonArray().forEach(value -> tags.add(value.getAsString()));
                materials.put(entry.getKey(), tags);
            });
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read SVE tailoring materials", e);
        }
        for (var crop : SveCropData.all()) {
            materials.computeIfAbsent(crop.producePath(), ignored -> new LinkedHashSet<>())
                    .add(crop.produceType() == SveCropData.ProduceType.FRUIT
                    ? "category_fruits" : "category_vegetable");
        }
        for (var tree : SveFruitTreeType.values()) {
            materials.computeIfAbsent(tree.id(), ignored -> new LinkedHashSet<>())
                    .add(List.of("season_spring", "season_summer", "season_fall", "season_winter")
                    .get(tree.fruitSeason()));
        }
        for (String path : SveFishData.SVE_FISH) {
            materials.computeIfAbsent(path, ignored -> new LinkedHashSet<>()).add("category_fish");
        }
        // Display stacks and machine outputs have different IDs. Neither inherits raw crop recipes or strength.
        for (var product : SveKegData.all()) {
            var type = product.type() == SveKegData.ProductType.WINE ? "alcohol_item" : "juice_item";
            String color = colorOf(materials.getOrDefault(product.inputPath(), Set.of()));
            materials.put(product.outputPath(), color == null ? Set.of(type) : Set.of(type, color));
        }
        for (var product : SvePreservesData.preservesJar()) {
            var type = product.type() == PreserveType.JELLY ? "jelly_item" : "pickle_item";
            var color = colorOf(materials.getOrDefault(product.inputPath(), Set.of()));
            materials.put(product.displayOutputPath(), color == null ? Set.of(type) : Set.of(type, color));
        }
        materials.replaceAll((path, tags) -> Set.copyOf(tags));
        return Map.copyOf(materials);
    }

    static Set<String> tags(String path) {
        return MATERIALS.getOrDefault(path, Set.of());
    }

    private static String colorOf(Set<String> tags) {
        for (String tag : tags) if (tag.startsWith("color_")) return tag;
        return null;
    }

    public static Set<String> material(ItemStack stack) {
        if (stack.isEmpty()) return Set.of();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (StardewcraftsveMod.MODID.equals(id.getNamespace())) {
            var material = tags(id.getPath());
            if (!material.isEmpty()) return material;
        }
        // Dye pots read the underlying ingredient, whereas the sewing machine computes a
        // prepared product's RGB itself. Never turn smoked fish or roe into raw fish.
        ItemStack source = switch (stack.getItem()) {
            case SmokedFishItem fish -> new ItemStack(fish.getSourceItem());
            case SpecificBaitItem ignored -> SpecificBaitItem.getTargetFishStack(stack);
            default -> SpecialOrderContextTagService.colorSource(stack);
        };
        if (source == stack || source.isEmpty()) return Set.of();
        var sourceId = BuiltInRegistries.ITEM.getKey(source.getItem());
        if (!StardewcraftsveMod.MODID.equals(sourceId.getNamespace())) return Set.of();
        var color = colorOf(tags(sourceId.getPath()));
        if (color == null || color.equals("color_prismatic")) return Set.of();
        if (stack.getItem() instanceof PreservesItem preserve) {
            return switch (preserve.getPreserveType()) {
                case JELLY -> Set.of("jelly_item", color);
                case PICKLES -> Set.of("pickle_item", color);
                default -> Set.of(color);
            };
        }
        return Set.of(color);
    }

    public static Set<String> augment(ItemStack stack, Set<String> original) {
        return mergeTags(original, material(stack));
    }

    static Set<String> mergeTags(Set<String> original, Set<String> material) {
        if (material.isEmpty()) return original;
        var result = new LinkedHashSet<>(original);
        // Generic jelly, pickles and roe have fixed host fallback colours. Leaving both colours
        // makes the first matching pot win (e.g. every source of jelly would go to the red pot).
        if (colorOf(material) != null) result.removeIf(tag -> tag.startsWith("color_"));
        result.addAll(material);
        return result;
    }
}
