package com.stardew.craft.sve;

import com.mojang.logging.LogUtils;
import com.stardew.craft.api.v1.communitycenter.StardewBundleDefinition;
import com.stardew.craft.api.v1.communitycenter.StardewBundleIngredient;
import com.stardew.craft.api.v1.communitycenter.StardewCommunityCenterVariants;
import com.stardew.craft.communitycenter.data.BundleDataManager;
import com.stardew.craft.communitycenter.data.BundleDefinition;
import com.stardew.craft.communitycenter.data.BundleIngredient;
import com.stardew.craft.farm.FarmInstanceRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Builds the standard and hard SVE community-center catalogs from StardewCraft's reload snapshot. */
public final class SveCommunityBundles {
    private static final Logger LOGGER = LogUtils.getLogger();
    static final int FIRST_IMPLEMENTED_AREA_ID = 0;
    static final int LAST_IMPLEMENTED_AREA_ID = 6;

    private static final ResourceLocation STANDARD = ResourceLocation.fromNamespaceAndPath(
            StardewcraftsveMod.MODID, "standard");
    private static final ResourceLocation HARD = ResourceLocation.fromNamespaceAndPath(
            StardewcraftsveMod.MODID, "hard");
    private static volatile Snapshot active;

    private SveCommunityBundles() {}

    public static void register() {
        StardewCommunityCenterVariants.register(STANDARD, 0, (context, current) -> {
            Snapshot snapshot = active;
            if (snapshot == null) return null;
            var farm = FarmInstanceRegistry.get(context.server()).getFarmForPlayer(context.playerId());
            // Remixed bundles have their own saved slot identities, even when IDs coincide.
            if (farm != null && !farm.remixedBundles().isEmpty()) return null;
            boolean hard = farm != null && SveBundleDifficultyData.get(context.server().overworld())
                    .isHard(farm.getOwnerUUID());
            return snapshot.select(current, hard);
        });
    }

    public static synchronized void apply() {
        Collection<BundleDefinition> base = BundleDataManager.getAllBundles();
        if (base.isEmpty()) {
            active = null;
            return;
        }
        try {
            active = prepare(base);
            LOGGER.info("[SVE] Prepared standard and hard community-center variants ({} bundles each)",
                    base.size());
        } catch (RuntimeException exception) {
            active = null;
            LOGGER.error("[SVE] Incompatible community-center catalog; using host definitions", exception);
        }
    }

    static Snapshot prepare(Collection<BundleDefinition> base) {
        Catalog catalog = buildCatalogs(base);
        return new Snapshot(catalog, publicDefinitions(base),
                publicDefinitions(catalog.standard().values()), publicDefinitions(catalog.hard().values()));
    }

    private static Map<Integer, StardewBundleDefinition> publicDefinitions(Collection<BundleDefinition> source) {
        Map<Integer, StardewBundleDefinition> result = new LinkedHashMap<>();
        for (BundleDefinition def : source) {
            result.put(def.bundleId(), new StardewBundleDefinition(def.bundleId(), def.areaId(),
                    def.internalName(), def.displayNameKey(), def.rewardString(),
                    def.ingredients().stream().map(i -> new StardewBundleIngredient(
                            i.itemId(), i.sdvId(), i.category(), i.stack(), i.quality())).toList(),
                    def.color(), def.requiredCount()));
        }
        return Map.copyOf(result);
    }

    record Snapshot(Catalog catalog, Map<Integer, StardewBundleDefinition> base,
                    Map<Integer, StardewBundleDefinition> standard,
                    Map<Integer, StardewBundleDefinition> hard) {
        boolean mayExpand(int id, int length) {
            var normal = standard.get(id);
            var difficult = hard.get(id);
            return normal != null && difficult != null
                    && (length < normal.totalSlots() || length < difficult.totalSlots());
        }

        boolean owns(StardewCommunityCenterVariants.Catalog selected, StardewBundleDefinition definition) {
            var keys = selected.variantIds();
            var expected = keys.contains(HARD) ? hard : keys.contains(STANDARD) ? standard : null;
            int id = definition.bundleId();
            return expected != null && !definition.equals(base.get(id)) && definition.equals(expected.get(id));
        }

        StardewCommunityCenterVariants.Catalog select(StardewCommunityCenterVariants.Catalog current,
                                                       boolean hardMode) {
            if (current.variantIds().contains(STANDARD) || current.variantIds().contains(HARD)) return null;
            var replacements = hardMode ? hard : standard;
            List<StardewBundleDefinition> updated = null;
            for (int i = 0; i < current.definitions().size(); i++) {
                var original = current.definitions().get(i);
                // Only replace untouched host entries. Never reinsert removed bundles or
                // erase an earlier provider's ingredients, order, prices or rewards.
                var replacement = replacements.get(original.bundleId());
                if (replacement == null || !isImplementedBundleArea(original.areaId())
                        || !original.equals(base.get(original.bundleId())) || original.equals(replacement)) continue;
                if (updated == null) updated = new ArrayList<>(current.definitions());
                updated.set(i, replacement);
            }
            return updated == null ? null : current.withVariant(hardMode ? HARD : STANDARD, updated);
        }
    }

    /** Avoid resolving all player-specific variants on every normal deposit and progress sync. */
    public static boolean mayExpand(int id, int length) {
        Snapshot snapshot = active;
        return snapshot != null && snapshot.mayExpand(id, length);
    }

    public static boolean expandShortSlots(MinecraftServer server, UUID player,
                                            Map<Integer, boolean[]> slots, int requested) {
        Snapshot snapshot = active;
        if (snapshot == null || server == null || slots.isEmpty()) return false;
        if (requested == -1) {
            boolean any = false;
            for (var entry : slots.entrySet()) {
                if (snapshot.mayExpand(entry.getKey(), entry.getValue().length)) {
                    any = true;
                    break;
                }
            }
            if (!any) return false;
        }
        return expandShortSlots(snapshot, StardewCommunityCenterVariants.catalog(server, player), slots, requested);
    }

    static boolean expandShortSlots(Snapshot snapshot, StardewCommunityCenterVariants.Catalog selected,
                                    Map<Integer, boolean[]> slots, int requested) {
        boolean changed = false;
        for (var definition : selected.definitions()) {
            int id = definition.bundleId();
            if (requested != -1 && requested != id) continue;
            boolean[] old = slots.get(id);
            if (old == null || old.length >= definition.totalSlots() || !snapshot.owns(selected, definition)) continue;
            slots.put(id, java.util.Arrays.copyOf(old, definition.totalSlots()));
            changed = true;
        }
        return changed;
    }

    public static Catalog buildCatalogs(Collection<BundleDefinition> definitions) {
        Map<Integer, BundleDefinition> base = copy(definitions);
        Map<Integer, BundleDefinition> standard = new LinkedHashMap<>();
        Map<Integer, BundleDefinition> hard = new LinkedHashMap<>();
        for (var def : base.values()) {
            boolean compatible = matchesLayout(def);
            standard.put(def.bundleId(), compatible ? standard(def) : def);
            hard.put(def.bundleId(), compatible ? hard(def) : def);
        }
        Catalog catalog = new Catalog(standard, hard);
        List<String> problems = new ArrayList<>();
        problems.addAll(validateCatalog("standard", catalog.standard()));
        problems.addAll(validateCatalog("hard", catalog.hard()));
        if (!catalog.standard().keySet().equals(catalog.hard().keySet())) {
            problems.add("standard and hard bundle ID sets differ");
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException(String.join("; ", problems));
        }
        return catalog;
    }

    static Catalog snapshot() {
        Snapshot value = active;
        return value == null ? new Catalog(Map.of(), Map.of()) : value.catalog();
    }

    public static Set<String> sveIngredientIds(Catalog catalog) {
        Set<String> result = new LinkedHashSet<>();
        collectSveIngredientIds(catalog.standard(), result);
        collectSveIngredientIds(catalog.hard(), result);
        return Set.copyOf(result);
    }

    static boolean isImplementedBundleArea(int areaId) {
        return areaId >= FIRST_IMPLEMENTED_AREA_ID && areaId <= LAST_IMPLEMENTED_AREA_ID;
    }

    public static List<String> validateCatalog(String label, Map<Integer, BundleDefinition> bundles) {
        List<String> problems = new ArrayList<>();
        if (bundles.isEmpty()) {
            problems.add(label + " catalog is empty");
            return problems;
        }

        for (Map.Entry<Integer, BundleDefinition> entry : bundles.entrySet()) {
            BundleDefinition definition = entry.getValue();
            if (definition == null) {
                problems.add(label + " bundle " + entry.getKey() + " is null");
                continue;
            }
            if (entry.getKey() != definition.bundleId()) {
                problems.add(label + " bundle key " + entry.getKey() + " contains ID "
                        + definition.bundleId());
            }
            // Host-owned future areas pass through unchanged. SVE validates only the
            // Community Center areas that StardewCraft currently exposes to players.
            if (!isImplementedBundleArea(definition.areaId())) continue;
            if (definition.internalName() == null || definition.internalName().isBlank()) {
                problems.add(label + " bundle " + definition.bundleId() + " has no internal name");
            }
            if (definition.ingredients() == null || definition.ingredients().isEmpty()) {
                problems.add(label + " bundle " + definition.bundleId() + " has no ingredients");
                continue;
            }
            if (definition.requiredCount() <= 0
                    || definition.requiredCount() > definition.ingredients().size()) {
                problems.add(label + " bundle " + definition.bundleId() + " requires "
                        + definition.requiredCount() + " of " + definition.ingredients().size() + " slots");
            }

            for (int slot = 0; slot < definition.ingredients().size(); slot++) {
                BundleIngredient ingredient = definition.ingredients().get(slot);
                if (ingredient == null) {
                    problems.add(label + " bundle " + definition.bundleId() + " slot " + slot + " is null");
                    continue;
                }
                if (!ingredient.isMoneyIngredient()
                        && (ingredient.itemId() == null || ingredient.itemId().isBlank())) {
                    problems.add(label + " bundle " + definition.bundleId() + " slot " + slot
                            + " has no item ID");
                }
                if (ingredient.stack() <= 0) {
                    problems.add(label + " bundle " + definition.bundleId() + " slot " + slot
                            + " has invalid stack " + ingredient.stack());
                }
                if (!ingredient.isMoneyIngredient()
                        && (ingredient.quality() < 0 || ingredient.quality() > 4)) {
                    problems.add(label + " bundle " + definition.bundleId() + " slot " + slot
                            + " has invalid quality " + ingredient.quality());
                }
            }
        }
        return problems;
    }

    // These transforms depend on the original slot order. Leave a replacement data pack's
    // bundles alone, even if it reuses the numeric ID or has the same number of slots.
    private static boolean matchesLayout(BundleDefinition def) {
        String expected = switch (def.bundleId()) {
            case 0 -> "Spring Crops|0|24 188 190 192";
            case 1 -> "Summer Crops|0|256 260 258 254";
            case 2 -> "Fall Crops|0|270 272 276 280";
            case 3 -> "Quality Crops|0|24 254 276 270";
            case 4 -> "Animal|0|186 182 174 438 440 442";
            case 5 -> "Artisan|0|432 428 426 424 340 344 613 634 635 636 637 638";
            case 6 -> "River Fish|2|145 143 706 699";
            case 7 -> "Lake Fish|2|136 142 700 698";
            case 8 -> "Ocean Fish|2|131 130 150 701";
            case 9 -> "Night Fishing|2|140 132 148";
            case 10 -> "Specialty Fish|2|128 156 164 734";
            case 11 -> "Crab Pot|2|715 716 717 718 719 720 721 722 723 372";
            case 13 -> "Spring Foraging|1|16 18 20 22";
            case 14 -> "Summer Foraging|1|396 398 402";
            case 15 -> "Fall Foraging|1|404 406 408 410";
            case 16 -> "Winter Foraging|1|412 414 416 418";
            case 17 -> "Construction|1|388 388 390 709";
            case 19 -> "Exotic Foraging|1|88 90 78 420 422 724 725 726 257";
            case 20 -> "Blacksmith's|3|334 335 336";
            case 21 -> "Geologist's|3|80 86 84 82";
            case 22 -> "Adventurer's|3|766 767 768 769";
            case 23 -> "2,500g|4|-1";
            case 24 -> "5,000g|4|-1";
            case 25 -> "10,000g|4|-1";
            case 26 -> "25,000g|4|-1";
            case 31 -> "Chef's|5|724 259 430 376 228 194";
            case 32 -> "Field Research|5|422 392 702 536";
            case 33 -> "Enchanter's|5|725 348 446 637";
            case 34 -> "Dye|5|420 397 421 444 62 266";
            case 35 -> "Fodder|5|262 178 613";
            case 36 -> "The Missing|6|348 807 74 454 795 445";
            default -> null;
        };
        if (expected == null) return false;
        String slots = def.ingredients().stream().map(BundleIngredient::sdvId)
                .collect(java.util.stream.Collectors.joining(" "));
        if (!expected.equals(def.internalName() + "|" + def.areaId() + "|" + slots)) return false;
        // The cinema replaces a five-of-six goal. Do not double a pack's custom requirements.
        return def.bundleId() != 36 || (def.requiredCount() == 5
                && def.ingredients().equals(resize(def.ingredients(),
                        new int[]{1, 1, 1, 5, 1, 1}, new int[]{1, 0, 0, 2, 2, 0})));
    }

    private static BundleDefinition standard(BundleDefinition def) {
        return switch (def.bundleId()) {
            case 0 -> append(def, 5, item("stardewcraftsve:cucumber"));
            case 1 -> append(def, 5, item("stardewcraftsve:butternut_squash"));
            case 2 -> append(def, 5, item("stardewcraftsve:sweet_potato"));
            case 3 -> append(def, 5,
                    item("stardewcraftsve:cucumber", 5, 2),
                    item("stardewcraftsve:butternut_squash", 5, 2),
                    item("stardewcraftsve:sweet_potato", 5, 2));
            case 5 -> artisan(def, 1, "BO 12 1");
            case 6 -> append(def, 6, item("stardewcraftsve:minnow"), item("stardewcraftsve:goldfish"));
            case 7 -> append(def, 5, item("stardewcraftsve:tadpole"));
            case 8 -> append(def, 5, item("stardewcraftsve:starfish"));
            case 9 -> append(def, 4, item("stardewcraftsve:frog"));
            case 10 -> append(def, 6,
                    item("stardewcraftsve:king_salmon"), item("stardewcraftsve:butterfish"));
            case 14 -> append(def, 4, item("stardewcraftsve:red_baneberry"));
            case 15 -> append(def, 5, item("stardewcraftsve:mushroom_colony"));
            case 16 -> append(def, 5, item("stardewcraftsve:bearberrys"));
            case 17 -> replace(def, 4, null, List.of(
                    item("stardewcraft:wood_normal", 499, 0),
                    item("stardewcraft:clay", 10, 0),
                    item("stardewcraft:stone", 199, 0),
                    item("stardewcraft:wood_hard", 30, 0)));
            case 19 -> exotic(def, 1, 8, "O 235 5");
            case 31 -> append(def, 7, item("stardewcraftsve:candy"));
            case 32 -> append(def, 5, item("stardewcraftsve:amber"));
            case 33 -> append(def, 5, item("stardewcraftsve:lucky_four_leaf_clover"));
            case 34 -> append(def, 7, item("stardewcraftsve:persimmon"));
            case 36 -> append(def, 6, item("stardewcraftsve:shark"));
            default -> def;
        };
    }

    private static BundleDefinition hard(BundleDefinition def) {
        return switch (def.bundleId()) {
            case 0 -> resizedWith(def, 5, "O 465 40", 5, 0,
                    item("stardewcraftsve:cucumber", 5, 0));
            case 1 -> resizedWith(def, 5, "O 621 3", 5, 0,
                    item("stardewcraftsve:butternut_squash", 5, 0));
            case 2 -> resizedWith(def, 5, "BO 10 3", 5, 0,
                    item("stardewcraftsve:sweet_potato", 5, 0));
            case 3 -> resizedWith(def, 5, "BO 15 3", 10, 2,
                    item("stardewcraftsve:cucumber", 10, 2),
                    item("stardewcraftsve:butternut_squash", 10, 2),
                    item("stardewcraftsve:sweet_potato", 10, 2));
            case 4 -> replace(def, 6, "BO stardewcraftsve:butter_churner 5",
                    resizeAll(def.ingredients(), 5, 0));
            case 5 -> artisan(def, 5, "BO 12 3");
            case 6 -> resizedWith(def, 6, "O DeluxeBait 99", 3, 0,
                    item("stardewcraftsve:minnow", 3, 0), item("stardewcraftsve:goldfish", 3, 0));
            case 7 -> resizedWith(def, 5, "O 687 3", 3, 0,
                    item("stardewcraftsve:tadpole", 3, 0));
            case 8 -> resizedWith(def, 5, "O 690 10", 3, 0,
                    item("stardewcraftsve:starfish", 3, 0));
            case 9 -> resizedWith(def, 4, "R 517 1", 3, 0,
                    item("stardewcraftsve:frog", 3, 0));
            case 10 -> resizedWith(def, 6, "O 242 10", 3, 0,
                    item("stardewcraftsve:king_salmon", 3, 0), item("stardewcraftsve:butterfish", 3, 0));
            case 11 -> replace(def, 5, "O 710 5", resizeAll(def.ingredients(), 5, 0));
            case 13 -> resizedWith(def, 5, "O 495 50", 3, 0,
                    item("stardewcraftsve:lucky_four_leaf_clover"));
            case 14 -> resizedWith(def, 4, "O 496 50", 3, 0,
                    item("stardewcraftsve:red_baneberry", 10, 0));
            case 15 -> resizedWith(def, 5, "O 497 50", 3, 0,
                    item("stardewcraftsve:mushroom_colony", 5, 0));
            case 16 -> resizedWith(def, 5, "O 498 50", 3, 0,
                    item("stardewcraftsve:bearberrys", 3, 0));
            case 17 -> replace(def, 4, "BO 114 10", List.of(
                    item("stardewcraft:wood_normal", 999, 0),
                    item("stardewcraft:clay", 20, 0),
                    item("stardewcraft:stone", 499, 0),
                    item("stardewcraft:wood_hard", 99, 0)));
            case 19 -> exotic(def, 3, 8, "O 235 10");
            case 20 -> replace(def, 3, "BO 13 3", resizeAll(def.ingredients(), 5, 0));
            case 21 -> replace(def, 4, "O 749 10", resizeAll(def.ingredients(), 5, 0));
            case 22 -> replace(def, 2, "R 518 1", resize(def.ingredients(),
                    new int[]{199, 30, 50, 50}, new int[]{0, 0, 0, 0}));
            case 23 -> vault(def, 5_000, "O 220 5");
            case 24 -> vault(def, 10_000, "O 369 60");
            case 25 -> vault(def, 20_000, "BO 9 2");
            case 26 -> vault(def, 50_000, "BO 21 2");
            case 31 -> chef(def);
            case 32 -> appendWithReward(def, 5, "BO 20 2", item("stardewcraftsve:amber"));
            case 33 -> enchanter(def);
            case 34 -> resizedWith(def, 6, "BO 25 2", 3, 0, item("stardewcraftsve:persimmon", 3, 0));
            case 35 -> fodder(def);
            case 36 -> {
                // Keep the six original slot identities (and their quality thresholds).
                List<BundleIngredient> cinema = new ArrayList<>();
                for (var ingredient : def.ingredients()) {
                    cinema.add(resize(ingredient, ingredient.stack() * 2, ingredient.quality()));
                }
                cinema.add(item("stardewcraftsve:shiny_lunaloo"));
                yield replace(def, 6, null, cinema);
            }
            default -> def;
        };
    }

    private static BundleDefinition chef(BundleDefinition def) {
        List<BundleIngredient> chef = resize(def.ingredients().subList(0, 3),
                new int[]{3, 10, 5}, new int[]{0, 0, 0});
        chef.add(item("stardewcraftsve:mixed_berry_pie"));
        chef.add(item("stardewcraftsve:big_bark_burger"));
        chef.add(item("stardewcraftsve:glazed_butterfish"));
        chef.add(item("stardewcraftsve:candy"));
        return replace(def, 6, "O 221 5", chef);
    }

    private static BundleDefinition enchanter(BundleDefinition def) {
        List<BundleIngredient> enchanter = resize(def.ingredients(),
                new int[]{3, 10, 1, 5}, new int[]{0, 0, 0, 0});
        enchanter.add(item("stardewcraftsve:lucky_four_leaf_clover", 3, 0));
        return replace(def, 5, "O 336 10", enchanter);
    }

    private static BundleDefinition fodder(BundleDefinition def) {
        List<BundleIngredient> fodder = resize(def.ingredients(),
                new int[]{50, 99, 5}, new int[]{0, 0, 0});
        fodder.add(item("stardewcraft:fiber", 30, 0));
        return replace(def, 4, "BO 104 3", fodder);
    }

    private static BundleDefinition artisan(BundleDefinition base, int count, String reward) {
        List<BundleIngredient> ingredients = resizeAll(base.ingredients().subList(0, 6), count, 0);
        ingredients.add(item("stardewcraftsve:butter", count, 0));
        ingredients.add(resize(base.ingredients().get(7), count, 0));
        ingredients.add(resize(base.ingredients().get(8), count, 0));
        ingredients.add(item("stardewcraftsve:nectarine", count, 0));
        ingredients.add(item("stardewcraftsve:pear", count, 0));
        return replace(base, 8, reward, ingredients);
    }

    private static BundleDefinition exotic(BundleDefinition base, int count, int requiredCount, String reward) {
        List<BundleIngredient> ingredients = resizeAll(base.ingredients().subList(0, 5), count, 0);
        ingredients.add(item("stardewcraftsve:fir_wax", count, 0));
        ingredients.add(item("stardewcraftsve:birch_water", count, 0));
        ingredients.add(resize(base.ingredients().get(7), count, 0));
        ingredients.add(item("stardewcraftsve:poison_mushroom", count, 0));
        return replace(base, requiredCount, reward, ingredients);
    }

    private static BundleDefinition resizedWith(BundleDefinition base, int required, String reward,
                                                int count, int quality, BundleIngredient... additions) {
        List<BundleIngredient> ingredients = resizeAll(base.ingredients(), count, quality);
        ingredients.addAll(List.of(additions));
        return replace(base, required, reward, ingredients);
    }

    private static BundleDefinition append(BundleDefinition base, int required, BundleIngredient... additions) {
        return appendWithReward(base, required, null, additions);
    }

    private static BundleDefinition appendWithReward(BundleDefinition base, int required, String reward,
                                                      BundleIngredient... additions) {
        List<BundleIngredient> ingredients = new ArrayList<>(base.ingredients());
        ingredients.addAll(List.of(additions));
        return replace(base, required, reward, ingredients);
    }

    private static BundleDefinition vault(BundleDefinition base, int amount, String reward) {
        return replace(base, 1, reward, List.of(resize(base.ingredients().getFirst(), amount, amount)));
    }

    private static BundleDefinition replace(BundleDefinition base, int requiredCount, String reward,
                                            List<BundleIngredient> ingredients) {
        return new BundleDefinition(base.bundleId(), base.areaId(), base.internalName(), base.displayNameKey(),
                reward == null ? base.rewardString() : reward, ingredients, base.color(), requiredCount);
    }

    private static List<BundleIngredient> resizeAll(List<BundleIngredient> source, int count, int quality) {
        List<BundleIngredient> result = new ArrayList<>(source.size());
        for (BundleIngredient ingredient : source) result.add(resize(ingredient, count, quality));
        return result;
    }

    private static List<BundleIngredient> resize(List<BundleIngredient> source, int[] counts, int[] qualities) {
        if (source.size() != counts.length || counts.length != qualities.length) {
            throw new IllegalArgumentException("Mismatched hard bundle ingredient counts");
        }
        List<BundleIngredient> result = new ArrayList<>(source.size());
        for (int i = 0; i < source.size(); i++) result.add(resize(source.get(i), counts[i], qualities[i]));
        return result;
    }

    private static BundleIngredient resize(BundleIngredient ingredient, int count, int quality) {
        return new BundleIngredient(ingredient.itemId(), ingredient.sdvId(), ingredient.category(), count, quality);
    }

    private static Map<Integer, BundleDefinition> copy(Collection<BundleDefinition> source) {
        Map<Integer, BundleDefinition> result = new LinkedHashMap<>();
        for (BundleDefinition definition : source) {
            if (definition == null) {
                throw new IllegalArgumentException("Base bundle catalog contains a null definition");
            }
            BundleDefinition previous = result.put(definition.bundleId(), definition);
            if (previous != null) {
                throw new IllegalArgumentException("Duplicate base bundle ID " + definition.bundleId());
            }
        }
        return result;
    }

    private static void collectSveIngredientIds(
            Map<Integer, BundleDefinition> bundles,
            Set<String> result
    ) {
        for (BundleDefinition definition : bundles.values()) {
            if (!isImplementedBundleArea(definition.areaId())) continue;
            for (BundleIngredient ingredient : definition.ingredients()) {
                if (ingredient.itemId() != null
                        && ingredient.itemId().startsWith(StardewcraftsveMod.MODID + ":")) {
                    result.add(ingredient.itemId());
                }
            }
        }
    }

    private static BundleIngredient item(String id) {
        return item(id, 1, 0);
    }

    private static BundleIngredient item(String id, int count, int quality) {
        return new BundleIngredient(id, id, 0, count, quality);
    }

    public record Catalog(
            Map<Integer, BundleDefinition> standard,
            Map<Integer, BundleDefinition> hard
    ) {
        public Catalog {
            standard = Collections.unmodifiableMap(new LinkedHashMap<>(standard));
            hard = Collections.unmodifiableMap(new LinkedHashMap<>(hard));
        }
    }
}
