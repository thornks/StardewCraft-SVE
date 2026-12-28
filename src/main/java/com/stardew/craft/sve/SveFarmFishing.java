package com.stardew.craft.sve;

import com.stardew.craft.api.v1.fishing.StardewFishingRule;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Adapts the host's LOCATION_FISH delegation without repeating its random farm rolls. */
public final class SveFarmFishing {
    private static final Set<String> INHERITED_LOCATIONS = Set.of("Forest", "Town", "Mountain", "Beach");

    private SveFarmFishing() {}

    /** Farm delegation bypasses the ordinary location provider in StardewCraft 0.7.1. */
    public static List<String> extendLookupKeys(boolean fair, boolean ice, List<String> keys) {
        if (fair || ice || keys.size() != 1 || !INHERITED_LOCATIONS.contains(keys.getFirst())) return keys;
        var extended = new ArrayList<>(keys);
        extended.add(SveFishing.POOL);
        return List.copyOf(extended);
    }

    /**
     * The host intentionally skips biome filters on inherited farm pools. Keep those filters for
     * SVE's shared pool, using the logical biome supplied by the host, never the farm's saved biome.
     * Other mods' rules and the host's own inherited rules retain their original behavior.
     */
    static boolean matchesWater(StardewFishingRule rule, Holder<Biome> biome) {
        if (!rule.itemId().startsWith(StardewcraftsveMod.MODID + ":")) return true;
        return matchesWater(rule.locations(), rule.biomeTags(),
                id -> biome.unwrapKey().map(key -> key.location().equals(id)).orElse(false),
                id -> biome.is(TagKey.create(Registries.BIOME, id)));
    }

    static boolean matchesWater(List<String> biomes, List<String> tags,
                                Predicate<ResourceLocation> biomeMatches,
                                Predicate<ResourceLocation> tagMatches) {
        if (biomes.isEmpty() && tags.isEmpty()) return true;
        return biomes.stream().anyMatch(raw -> matches(raw, biomeMatches))
                || tags.stream().anyMatch(raw -> matches(raw.startsWith("#") ? raw.substring(1) : raw, tagMatches));
    }

    private static boolean matches(String raw, Predicate<ResourceLocation> predicate) {
        ResourceLocation id = ResourceLocation.tryParse(raw);
        return id != null && predicate.test(id);
    }
}
