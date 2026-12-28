package com.stardew.craft.sve;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.stardew.craft.api.v1.world.StardewForageZoneDefinition;
import com.stardew.craft.block.nature.ForageBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Extra sections on SC's own Location pages. Shares are local to the independent SVE roll. */
public final class SveLocationArchive {
    private static final List<String> SEASONS = List.of("spring", "summer", "fall", "winter");

    public record Row(ItemStack stack, double chance) {}
    public record Group(List<String> labels, List<Row> rows) {}
    public record Place(int cap, List<Group> forage, List<Group> digs) {
        public List<ItemStack> outputs(List<ItemStack> original) {
            Map<Item, ItemStack> results = new LinkedHashMap<>();
            for (var stack : original) results.putIfAbsent(stack.getItem(), stack);
            for (var groups : List.of(forage, digs)) {
                for (var group : groups) for (var row : group.rows()) {
                    results.putIfAbsent(row.stack().getItem(), row.stack().copy());
                }
            }
            return List.copyOf(results.values());
        }
    }

    private SveLocationArchive() {}

    // Like the host archive, read bundled JSON, not the integrated server's process-global state.
    static StardewForageZoneDefinition zone(String file) {
        String path = "/data/stardewcraftsve/forage_zones/" + file + ".json";
        try (var reader = new InputStreamReader(Objects.requireNonNull(
                SveLocationArchive.class.getResourceAsStream(path), path), StandardCharsets.UTF_8)) {
            return StardewForageZoneDefinition.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader)).getOrThrow();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + path, e);
        }
    }

    // A year-round item can have different shares in summer and winter. Merge only identical pools.
    static Map<List<StardewForageZoneDefinition.Entry>, List<String>> seasonalPools(StardewForageZoneDefinition zone) {
        Map<List<StardewForageZoneDefinition.Entry>, List<String>> pools = new LinkedHashMap<>();
        for (var season : SEASONS) {
            var entries = zone.entries().stream().filter(e -> e.chance() > 0 && e.seasons().contains(season)).toList();
            if (!entries.isEmpty()) pools.computeIfAbsent(entries, ignored -> new ArrayList<>()).add(season);
        }
        return pools;
    }

    private static Place place(String file, Group... digs) {
        if (file == null) return new Place(0, List.of(), List.of(digs));
        var zone = zone(file);
        List<Group> forage = new ArrayList<>();
        seasonalPools(zone).forEach((entries, seasons) -> {
            double total = entries.stream().mapToDouble(StardewForageZoneDefinition.Entry::chance).sum();
            var labels = seasons.stream().map(season -> "stardewcraft.season." + season).toList();
            List<Row> rows = new ArrayList<>();
            for (var entry : entries) {
                if (BuiltInRegistries.BLOCK.get(entry.block()) instanceof ForageBlock block) {
                    ItemStack drop = block.getAutomationDrop();
                    if (!drop.isEmpty()) rows.add(new Row(drop.copyWithCount(1), entry.chance() / total));
                }
            }
            if (!rows.isEmpty()) forage.add(new Group(labels, List.copyOf(rows)));
        });
        return new Place(zone.maxSpawnedAtOnce(), List.copyOf(forage), List.of(digs));
    }

    private static Group dig(String label, List<SveLocationArtifactDrops.DropRule> rolls) {
        return new Group(label == null ? List.of() : List.of("jei.stardewcraftsve.location." + label),
                rolls.stream().map(rule -> new Row(new ItemStack(rule.item().get()), rule.chance())).toList());
    }

    /** Materialize stacks only when JEI requests its first location after item registration. */
    private static final class Pages {
        static final Map<String, Place> ALL = Map.of(
                "town", place(null, dig("community_center", SveLocationArtifactDrops.COMMUNITY_CENTER_DROPS)),
                "beach", place("beach"),
                "forest", place("forest", dig("forest_pond", SveLocationArtifactDrops.FOREST_POND_DROPS),
                        dig("forest_other", SveLocationArtifactDrops.FOREST_DROPS)),
                "mountain", place("mountain", dig(null, SveLocationArtifactDrops.MOUNTAIN_DROPS)),
                "busstop", place(null, dig(null, SveLocationArtifactDrops.BUS_STOP_DROPS)),
                "backwoods", place(null, dig(null, SveLocationArtifactDrops.BACKWOODS_DROPS)),
                "railroad", place(null, dig(null, SveLocationArtifactDrops.RAILROAD_DROPS)),
                "woods", place("secret_woods", dig(null, SveLocationArtifactDrops.SECRET_WOODS_DROPS)),
                "desert", place(null, dig(null, SveLocationArtifactDrops.DESERT_DROPS)));
    }

    public static Place lookup(String pagePath) {
        String prefix = "archive/location/";
        return pagePath.startsWith(prefix) ? Pages.ALL.get(pagePath.substring(prefix.length())) : null;
    }
}
