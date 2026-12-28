package com.stardew.craft.sve.collection;

import com.stardew.craft.api.v1.item.StardewItemDataApi;
import com.stardew.craft.data.VanillaObjectCatalog;
import com.stardew.craft.sve.SveContentAcquisitionCatalog;
import com.stardew.craft.sve.SveFishData;
import com.stardew.craft.sve.SveItemCatalog;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public final class SveCollectionCatalog {
    public static final String NAMESPACE = "stardewcraftsve";

    private SveCollectionCatalog() {
    }

    /** The host also consumes this list for perfection, hat achievements and raccoon rewards. */
    public static List<VanillaObjectCatalog.Entry> progressEntries(int tab) {
        return switch (tab) {
            case 0 -> staticEntries(requiredPaths(tab), "Basic", -79);
            case 1 -> staticEntries(requiredPaths(tab), "Fish", -4);
            case 2 -> staticEntries(SveItemCatalog.ARTIFACTS, "Arch", 0);
            case 3 -> staticEntries(SveItemCatalog.MINERALS, "Minerals", -2);
            case 4 -> staticEntries(SveItemCatalog.COOKING, "Cooking", -7);
            default -> List.of();
        };
    }

    // Keep the split static like 0.7.1's cached completion goals. A shop purchase
    // cannot satisfy a catch requirement, even for an otherwise obtainable fish.
    private static final class Progress {
        static final List<String> SHIPPING = SveItemCatalog.SHIPPING.stream()
                .filter(path -> !SveContentAcquisitionCatalog.exclusions().containsKey(NAMESPACE + ":" + path))
                .toList();
        static final List<String> FISH = SveItemCatalog.FISH.stream()
                .filter(SveFishData.CATCHABLE_COLLECTION_ITEMS::contains).toList();
        static final List<String> DISPLAY_ONLY_SHIPPING = SveItemCatalog.SHIPPING.stream()
                .filter(path -> !SHIPPING.contains(path)).toList();
        static final List<String> DISPLAY_ONLY_FISH = SveItemCatalog.FISH.stream()
                .filter(path -> !FISH.contains(path)).toList();
    }

    public static List<String> requiredPaths(int tab) {
        return switch (tab) {
            case 0 -> Progress.SHIPPING;
            case 1 -> Progress.FISH;
            default -> List.of();
        };
    }

    /** Only the V menu gets unavailable rows. Never replace another addon's contributions. */
    public static List<VanillaObjectCatalog.Entry> displayEntries(
            List<VanillaObjectCatalog.Entry> progress, int tab) {
        var extras = switch (tab) {
            case 0 -> staticEntries(Progress.DISPLAY_ONLY_SHIPPING, "Basic", -79);
            case 1 -> staticEntries(Progress.DISPLAY_ONLY_FISH, "Fish", -4);
            default -> List.<VanillaObjectCatalog.Entry>of();
        };
        if (extras.isEmpty()) return progress;
        var entries = new ArrayList<>(progress);
        entries.addAll(extras);
        return List.copyOf(entries);
    }

    public static boolean isSveEntry(VanillaObjectCatalog.Entry entry) {
        return entry != null && entry.key().startsWith(NAMESPACE + ":");
    }

    /** Static collection IDs used by validation without requiring a live item registry. */
    public static List<String> configuredItemIdsForTab(int tab) {
        List<String> paths = switch (tab) {
            case 0 -> SveItemCatalog.SHIPPING;
            case 1 -> SveItemCatalog.FISH;
            case 2 -> SveItemCatalog.ARTIFACTS;
            case 3 -> SveItemCatalog.MINERALS;
            case 4 -> SveItemCatalog.COOKING;
            default -> List.of();
        };
        return paths.stream().map(path -> NAMESPACE + ":" + path).toList();
    }

    private static List<VanillaObjectCatalog.Entry> staticEntries(
            List<String> paths,
            String type,
            int category
    ) {
        List<VanillaObjectCatalog.Entry> entries = new ArrayList<>(paths.size());
        for (String path : paths) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(NAMESPACE, path);
            if (BuiltInRegistries.ITEM.containsKey(id)) {
                entries.add(entry(id, type, category));
            }
        }
        return List.copyOf(entries);
    }

    private static VanillaObjectCatalog.Entry entry(
            ResourceLocation id,
            String type,
            int category
    ) {
        return new VanillaObjectCatalog.Entry(
                id.toString(),
                id.getPath(),
                type,
                category,
                StardewItemDataApi.resolve(BuiltInRegistries.ITEM.get(id).getDefaultInstance())
                        .map(data -> Math.max(0, data.baseSellPrice())).orElse(0),
                "",
                0,
                false,
                false
        );
    }
}
