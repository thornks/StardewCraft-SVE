package com.stardew.craft.sve;

import com.stardew.craft.api.v1.fishing.StardewFishingLocationDisplays;
import com.stardew.craft.api.v1.fishing.StardewFishingLocationKeys;
import com.stardew.craft.api.v1.fishing.StardewFishingRuleConditions;
import com.stardew.craft.api.v1.fishing.StardewFishingRuleConditions.Decision;
import com.stardew.craft.core.ModDimensions;
import com.stardew.craft.core.ModMiningDimensions;
import com.stardew.craft.festival.MoonlightJelliesFestivalService;
import com.stardew.craft.item.tool.FishingRodItem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Add only lookup keys: the host still evaluates biome, time, season and catch weights. */
final class SveFishing {
    static final String POOL = "stardewcraftsve:sve_fish";
    static final String FESTIVAL = "stardewcraftsve:moonlight_jellies_festival";
    private static final String DULSE_ID = StardewcraftsveMod.MODID + ":" + SveFishData.DULSE;
    private static final Map<String, String> LOCATION_KEYS = Map.ofEntries(
            location("adventurer_summit"),
            location("blue_moon_vineyard"),
            location("crimson_badlands"),
            location("diamond_cavern"),
            location("fable_reef"),
            location("forbidden_maze"),
            location("forest_west"),
            location("highlands"),
            location("highlands_cavern"),
            location("joja_town_after_event"),
            location("junimo_woods"),
            location("morris_property"),
            location("moonlight_jellies_festival"),
            location("shearwater_bridge"),
            location("sprite_spring"),
            tag("is_forest_river", "forest"),
            tag("is_freshwater", "freshwater"),
            tag("is_ginger_island_ocean", "ginger_island"),
            tag("is_mutant_bug_lair", "mutant_bug_lair"),
            tag("is_town_river", "town")
    );

    private static Map.Entry<String, String> location(String path) {
        return Map.entry("stardewcraftsve:" + path, "stardewcraftsve.jei.location." + path);
    }

    private static Map.Entry<String, String> tag(String path, String translationPath) {
        return Map.entry("#stardewcraft:" + path,
                "stardewcraftsve.jei.location." + translationPath);
    }

    private SveFishing() {}

    static void register() {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "fishing");
        StardewFishingLocationKeys.register(id, 0, context ->
                locationKeys(context.level().dimension().location(), context.proposedKeys()));
        StardewFishingRuleConditions.register(id, 0, (context, proposed) -> {
            if (!SveFarmFishing.matchesWater(context.rule(), context.biome())) return Decision.DENY;
            if (DULSE_ID.equals(context.rule().itemId())
                    && FishingRodItem.findRod(context.player()).getItem() instanceof FishingRodItem rod
                    && rod.getTier() == FishingRodItem.RodTier.TRAINING_ROD) {
                return Decision.DENY;
            }
            if (!context.rule().locations().contains(FESTIVAL)) return Decision.PASS;
            return festivalDecision(MoonlightJelliesFestivalService.isParticipant(context.player()));
        });
        StardewFishingLocationDisplays.register(id, 0, raw -> {
            String key = translationKey(raw);
            return key == null ? null : Component.translatable(key);
        });
    }

    static Decision festivalDecision(boolean participant) {
        return participant ? Decision.PASS : Decision.DENY;
    }

    static String translationKey(String raw) {
        return raw == null ? null : LOCATION_KEYS.get(raw.toLowerCase(Locale.ROOT));
    }

    static List<String> locationKeys(ResourceLocation dimension, List<String> proposed) {
        boolean valley = ModDimensions.STARDEW_VALLEY.location().equals(dimension);
        if (!valley && !ModMiningDimensions.STARDEW_MINING.location().equals(dimension)
                && !ModDimensions.GINGER_ISLAND.location().equals(dimension)) return null;
        boolean addFish = !proposed.contains(POOL);
        boolean addFestival = valley && !proposed.contains(FESTIVAL);
        if (!addFish && !addFestival) return null;
        List<String> result = new ArrayList<>(proposed.size() + 2);
        result.addAll(proposed);
        if (addFish) result.add(POOL);
        if (addFestival) result.add(FESTIVAL);
        return result;
    }
}
