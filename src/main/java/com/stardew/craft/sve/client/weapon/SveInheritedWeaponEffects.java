package com.stardew.craft.sve.client.weapon;

import com.stardew.craft.client.weapon.GalaxyDaggerVisuals;
import com.stardew.craft.client.weapon.GalaxySwordVisuals;
import com.stardew.craft.client.weapon.HeavyHammerVisuals;
import com.stardew.craft.client.weapon.MeleeWeaponVisuals;
import com.stardew.craft.combat.network.MeleeImpactPayload;
import com.stardew.craft.combat.network.WeaponSkillAnimPayload;

/** Reuses the complete source skill's world effects while SVE owns its hands and released item. */
final class SveInheritedWeaponEffects {
    private SveInheritedWeaponEffects() {}

    static boolean start(WeaponSkillAnimPayload payload, String weapon) {
        String family = family(weapon);
        if (family == null) return false;
        var source = new WeaponSkillAnimPayload(payload.casterEntityId(), family, payload.skillId(),
                payload.actionDurationTicks(), payload.presentationDurationTicks(), payload.startGameTick(),
                payload.activeTickOffset(), payload.originX(), payload.originY(), payload.originZ(),
                payload.yaw(), payload.seed());
        switch (family) {
            case "galaxy_sword" -> GalaxySwordVisuals.start(source);
            case "galaxy_dagger" -> GalaxyDaggerVisuals.start(source);
            case "galaxy_hammer" -> HeavyHammerVisuals.start(source);
            default -> throw new IllegalStateException("Unknown SVE skill family " + family);
        }
        return true;
    }

    static boolean impact(MeleeImpactPayload payload) {
        String family = family(payload.weaponId());
        if (family == null) return false;
        // Only this client-side presentation copy changes identity. Server damage and cooldowns retain SVE IDs.
        MeleeWeaponVisuals.impact(new MeleeImpactPayload(payload.casterId(), payload.targetId(), payload.gameTick(),
                payload.kind(), family, payload.x(), payload.y(), payload.z(), payload.critical()));
        return true;
    }

    private static String family(String weapon) {
        return switch (weapon) {
            case "tempered_galaxy_sword" -> "galaxy_sword";
            case "tempered_galaxy_dagger" -> "galaxy_dagger";
            case "tempered_galaxy_hammer" -> "galaxy_hammer";
            default -> null;
        };
    }
}
