package com.stardew.craft.sve;

import com.mojang.brigadier.context.CommandContext;
import com.stardew.craft.animal.runtime.LivestockHomes;
import com.stardew.craft.animal.runtime.LivestockProjection;
import com.stardew.craft.animal.runtime.LivestockRecord;
import com.stardew.craft.animal.runtime.LivestockService;
import com.stardew.craft.animal.runtime.LivestockSpecies;
import com.stardew.craft.animal.runtime.LivestockWorldData;
import com.stardew.craft.building.runtime.BuildingRecord;
import com.stardew.craft.building.runtime.BuildingWorldData;
import com.stardew.craft.sve.animal.SveAnimalEntities;
import com.stardew.craft.sve.animal.SveAnimalRules;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Read-only validation of SVE animal registrations and the current animal save data. */
public final class SveAnimalAudit {
    private static final Logger LOGGER = LoggerFactory.getLogger("stardewcraftsve/animal-audit");
    private static final int MAX_REPORTED_ISSUES = 20;

    private SveAnimalAudit() {
    }

    public static int run(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        Audit audit = new Audit();
        validateRegistrations(audit);
        validateWorld(source.getServer(), audit);

        ChatFormatting summaryColor = audit.errors == 0 ? ChatFormatting.GREEN : ChatFormatting.RED;
        source.sendSuccess(() -> Component.literal(
                "SVE animal audit: geese=" + audit.geese
                        + ", camels=" + audit.camels
                        + ", buildings=" + audit.buildings
                        + ", errors=" + audit.errors
                        + ", warnings=" + audit.warnings
        ).withStyle(summaryColor), false);

        int shown = Math.min(MAX_REPORTED_ISSUES, audit.issues.size());
        for (int index = 0; index < shown; index++) {
            Issue issue = audit.issues.get(index);
            source.sendSystemMessage(Component.literal(issue.message)
                    .withStyle(issue.error ? ChatFormatting.RED : ChatFormatting.YELLOW));
        }
        if (audit.issues.size() > shown) {
            source.sendSystemMessage(Component.literal(
                    "... " + (audit.issues.size() - shown) + " more issue(s); see server log"
            ).withStyle(ChatFormatting.GRAY));
        }

        for (Issue issue : audit.issues) {
            if (issue.error) {
                LOGGER.error(issue.message);
            } else {
                LOGGER.warn(issue.message);
            }
        }
        return audit.errors == 0 ? 1 : 0;
    }

    private static void validateRegistrations(Audit audit) {
        validateAnimalRegistration(audit, SveAnimalRules.GOOSE_ID, SveAnimalRules.GOOSE_PURCHASE_PRICE,
                "coop", SveAnimalRules.GOOSE_DAYS_TO_MATURE);
        validateAnimalRegistration(audit, SveAnimalRules.CAMEL_ID, SveAnimalRules.CAMEL_PURCHASE_PRICE,
                "barn", SveAnimalRules.CAMEL_DAYS_TO_MATURE);

        validateEntityType(audit, SveAnimalRules.GOOSE_ID, SveAnimalEntities.GOOSE.get());
        validateEntityType(audit, SveAnimalRules.CAMEL_ID, SveAnimalEntities.CAMEL.get());

        if (SveAnimalRules.sellPrice(SveAnimalRules.GOOSE_ID, 1_000) != 15_600) {
            audit.error("Goose full-friendship sale price is not 15600g");
        }
        if (SveAnimalRules.sellPrice(SveAnimalRules.CAMEL_ID, 1_000) != 37_200) {
            audit.error("Camel full-friendship sale price is not 37200g");
        }
        if (SveAnimalRules.canReproduce(SveAnimalRules.CAMEL_ID)) {
            audit.error("Camel reproduction rule is enabled");
        }
    }

    private static void validateAnimalRegistration(
            Audit audit,
            String animalTypeId,
            int expectedPrice,
            String expectedFamily,
            int expectedDaysToMature
    ) {
        LivestockSpecies species = LivestockSpecies.parse(animalTypeId);
        if (!species.known()) {
            audit.error("Missing livestock definition for " + animalTypeId);
            return;
        }
        if (species.price() != expectedPrice || species.minimumTier() != 3
                || !species.family().equals(ResourceLocation.fromNamespaceAndPath("stardewcraft", expectedFamily))) {
            audit.error(animalTypeId + " shop rule is " + species.price() + "g, " + species.family()
                    + " tier " + species.minimumTier() + "; expected " + expectedPrice + "g, " + expectedFamily + " tier 3");
        }
        if (species.matureDays() != expectedDaysToMature || species.interval() != 2) {
            audit.error(animalTypeId + " has inconsistent maturity or production interval");
        }
        if (species.pregnancy() != SveAnimalRules.canReproduce(animalTypeId)
                || species.sellPrice(1000) != SveAnimalRules.sellPrice(animalTypeId, 1000)) {
            audit.error(animalTypeId + " query rules disagree with SVE reproduction or sale price");
        }
    }

    private static void validateEntityType(Audit audit, String path, EntityType<?> entityType) {
        ResourceLocation expected = ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, path);
        ResourceLocation actual = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        if (!expected.equals(actual) || LivestockSpecies.parse(path).entityType() != entityType) {
            audit.error("Entity type for " + path + " does not resolve to " + expected);
        }
    }

    private static void validateWorld(MinecraftServer server, Audit audit) {
        // 0.7.1 projects livestock by UUID. The legacy ledger is migration input,
        // not an extra herd to add to the live count.
        var livestock = LivestockWorldData.get(server);
        var buildings = BuildingWorldData.get(server);
        Map<UUID, Integer> occupancy = new HashMap<>();
        for (LivestockRecord animal : livestock.all()) {
            occupancy.merge(animal.home(), 1, Integer::sum);
            String species = animal.species().id();
            if (!SveAnimalRules.isSveAnimal(species)) continue;
            if (SveAnimalRules.GOOSE_ID.equals(species)) audit.geese++;
            else audit.camels++;
            validateRecord(server, buildings, animal, audit);
        }

        for (BuildingRecord home : buildings.all()) {
            if (!LivestockHomes.housingFamily(home)) continue;
            audit.buildings++;
            if (LivestockHomes.suspended(buildings, home)) continue;
            ServerLevel level = LivestockService.level(server, home);
            int capacity = level != null && level.isLoaded(home.manager())
                    ? LivestockHomes.capacity(level, home) : LivestockHomes.capacity(home);
            int members = occupancy.getOrDefault(home.id(), 0);
            if (members > capacity) {
                audit.error("Building " + home.id() + " has " + members + " residents but capacity is " + capacity);
            }
        }
    }

    private static void validateRecord(MinecraftServer server, BuildingWorldData buildings,
                                       LivestockRecord animal, Audit audit) {
        String label = animal.species().id() + " " + animal.id();
        BuildingRecord home = buildings.find(animal.home());
        if (!animal.livesIn(home)) {
            audit.error(label + " references a missing home or another farm: " + animal.home());
            return;
        }
        if (!animal.species().family().equals(home.family())) {
            audit.error(label + " is in " + home.family() + ", expected " + animal.species().family());
        }
        if (animal.care().age() < 0 || animal.care().daysSinceLay() < 0) {
            audit.error(label + " contains a negative age or production timer");
        }
        if (LivestockHomes.suspended(buildings, home)) return;
        ServerLevel level = LivestockService.level(server, home);
        // Newborns and unloaded residents can legitimately have no projection.
        var entity = level == null ? null : level.getEntity(animal.id());
        if (entity == null) return;
        if (!(entity instanceof PathfinderMob mob) || !LivestockProjection.matches(mob, animal)) {
            audit.error(label + " projected as an unexpected entity type: " + entity.getType());
        } else if (mob.isBaby() != animal.baby()) {
            audit.warning(label + " current baby state differs from its saved record");
        }
    }

    private static final class Audit {
        private final List<Issue> issues = new ArrayList<>();
        private int errors;
        private int warnings;
        private int geese;
        private int camels;
        private int buildings;

        private void error(String message) {
            errors++;
            issues.add(new Issue(true, message));
        }

        private void warning(String message) {
            warnings++;
            issues.add(new Issue(false, message));
        }
    }

    private record Issue(boolean error, String message) {
    }
}
