package com.stardew.craft.sve.combat;

import com.stardew.craft.combat.ResolvedWeaponHit;
import com.stardew.craft.combat.skill.runtime.WeaponSkillRuntime;
import com.stardew.craft.item.weapon.WeaponSkillData;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.network.SveWeaponSkillFxPayload;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Authored SVE skill definitions shared by dispatch, tooltips, timing and presentation. */
public final class SveWeaponSkills {
    public static final int MAX_TARGETS = 16;
    public enum Shape { GUARD, CONE, PULSE, LINE }

    public record Spec(String path, String weapon, Shape shape, boolean major, int cooldown,
                       int duration, int contact, double range, double halfWidth, double angle,
                       float damage, int slowTicks, float push, char icon) {
        public ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, path);
        }

        public String key() { return "stardewcraftsve.weapon.skill." + path; }

        public WeaponSkillData data() {
            return WeaponSkillData.builder(id().toString()).nameKey(key())
                    .descriptionKeys(key() + ".summary").damage(Math.round(damage * 100))
                    .cooldown(cooldown).icon(String.valueOf(icon)).build();
        }

        public boolean accepts(ItemStack stack) {
            var item = BuiltInRegistries.ITEM.getKey(stack.getItem());
            return StardewcraftsveMod.MODID.equals(item.getNamespace()) && weapon.equals(item.getPath());
        }
    }

    private static final List<Spec> SPECS = List.of(
            new Spec("crystal_banishment", "diamond_wand", Shape.CONE, false,
                    6, 12, 4, 5, 0, 65, 1, 40, .8f, '\uE200'),
            new Spec("prismatic_pulse", "diamond_wand", Shape.PULSE, true,
                    16, 20, 7, 4, 0, 360, 2, 80, 1.1f, '\uE201'),
            new Spec("heavy_guard", "heavy_shield", Shape.GUARD, false,
                    5, 12, 0, 0, 0, 0, 0, 30, 1.15f, '\uE202'),
            new Spec("bulwark_bash", "heavy_shield", Shape.CONE, true,
                    10, 16, 5, 3, 0, 100, 1.8f, 30, 1.1f, '\uE203'),
            new Spec("sundering_cleave", "monster_splitter", Shape.CONE, false,
                    12, 24, 9, 4.5, 0, 120, 1.25f, 20, .5f, '\uE204'),
            new Spec("earthsplitter", "monster_splitter", Shape.LINE, true,
                    24, 32, 14, 8, .85, 0, 1.6f, 40, .65f, '\uE205'));

    private static final Map<String, Spec> BY_ID = SPECS.stream()
            .collect(Collectors.toUnmodifiableMap(spec -> spec.id().toString(), Function.identity()));
    public static final Spec GUARD = BY_ID.get(StardewcraftsveMod.MODID + ":heavy_guard");

    private SveWeaponSkills() {}

    public static List<Spec> all() { return SPECS; }

    public static Spec find(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public static WeaponSkillData forWeapon(String weapon, boolean major) {
        return SPECS.stream().filter(spec -> spec.weapon.equals(weapon) && spec.major == major)
                .findFirst().map(Spec::data).orElse(null);
    }

    public static void register() {
        for (Spec spec : SPECS) WeaponSkillRuntime.register(spec.id(), new SveWeaponSkillHandler(spec));
    }

    /** Invoked once by the host's exact positive-hit coordinator, including Stardew monsters. */
    public static void appliedHit(ResolvedWeaponHit hit) {
        if (!hit.dealtPositiveDamage() || !(hit.attacker() instanceof ServerPlayer player)) return;
        if ("tempered_galaxy_sword".equals(hit.weaponIdentity().logicId())
                && "galaxy_sword".equals(com.stardew.craft.sve.SveWeaponData.skillFamily(
                        hit.weaponIdentity().logicId(), hit.weapon()))) {
            com.stardew.craft.combat.skill.StartrailTracker.addStacks(player, hit.damageOutcome().isCrit() ? 3 : 1);
            return;
        }
        if (!hit.authoredSkillContext().getSkillId().startsWith(StardewcraftsveMod.MODID + ":")) return;
        Spec spec = find(hit.authoredSkillContext().getSkillId());
        if (spec == null || !spec.accepts(hit.weapon())) return;
        WeaponSkillRuntime.activeExecutionState(player.getUUID(), spec.id(), SveWeaponSkillState.class)
                .ifPresent(state -> state.appliedHit(player, hit));
    }

    public static boolean guarding(ServerPlayer player) {
        return GUARD.accepts(player.getMainHandItem())
                && WeaponSkillRuntime.activeExecutionState(player.getUUID(), GUARD.id(), SveWeaponSkillState.class)
                .filter(state -> state.guarding(player)).isPresent();
    }

    public static void shieldBlocked(ServerPlayer player) {
        SveWeaponSkillFxPayload.send(player, GUARD.id().toString(), player.level().getGameTime(),
                SveWeaponSkillFxPayload.BLOCK, player.getBoundingBox().getCenter(),
                player.getBoundingBox().getCenter(), player.getYHeadRot(), -1, player.level().getGameTime());
    }
}
