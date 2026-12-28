package com.stardew.craft.sve.client.weapon;

import com.stardew.craft.Config;
import com.stardew.craft.client.weapon.WeaponEffectRenderTypes;
import com.stardew.craft.combat.network.WeaponSkillAnimPayload;
import com.stardew.craft.sve.combat.SveWeaponSkills;
import com.stardew.craft.sve.network.SveWeaponSkillFxPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.UUID;

/** Release tells, server-authored areas and exact positive contacts are separate, bounded stages. */
public final class SveWeaponSkillEffects {
    static final int CHARGE = -1;
    private static final int RANGE_SQUARED = 48 * 48;
    private static final int LIMIT = 96;
    private static final ArrayDeque<Event> EVENTS = new ArrayDeque<>();
    private static final LinkedHashMap<Key, Long> SEEN = new LinkedHashMap<>();
    private static ClientLevel current;

    private record Key(UUID owner, String skill, long cast, int phase, int target) {}
    record Event(UUID owner, long cast, SveWeaponSkills.Spec spec, int phase, Vec3 point, Vec3 end,
                 float yaw, int target, long seed, long born, int duration) {}

    private SveWeaponSkillEffects() {}

    static void clear() { EVENTS.clear(); SEEN.clear(); current = null; }

    private static void ensure(ClientLevel level) {
        if (current != level) { clear(); current = level; }
    }

    static void tick(ClientLevel level) {
        ensure(level);
        long now = level.getGameTime();
        EVENTS.removeIf(event -> now - event.born() > event.duration());
        SEEN.values().removeIf(tick -> now - tick > 80);
    }

    static void start(WeaponSkillAnimPayload payload, LivingEntity caster) {
        var spec = SveWeaponSkills.find(payload.skillId());
        var level = Minecraft.getInstance().level;
        if (level == null || spec == null) return;
        ensure(level);
        Vec3 origin = new Vec3(payload.originX(), payload.originY(), payload.originZ());
        if (!finite(origin) || !Float.isFinite(payload.yaw()) || origin.distanceToSqr(caster.position()) > 100
                || !recent(level, payload.startGameTick())) return;
        add(new Event(caster.getUUID(), payload.startGameTick(), spec, CHARGE, origin, origin,
                payload.yaw(), -1, payload.seed(), level.getGameTime(),
                spec == SveWeaponSkills.GUARD ? spec.duration() : spec.contact() + 2));
    }

    public static void receive(SveWeaponSkillFxPayload payload) {
        var mc = Minecraft.getInstance();
        var spec = SveWeaponSkills.find(payload.skill());
        if (spec == null || mc.level == null || mc.player == null || !recent(mc.level, payload.tick())
                || payload.tick() < payload.castTick() || payload.castTick() < payload.tick() - 80
                || !finite(payload.point())
                || !finite(payload.end()) || !Float.isFinite(payload.yaw())
                || payload.phase() < 0 || payload.phase() > SveWeaponSkillFxPayload.CANCEL
                || payload.point().distanceToSqr(payload.end()) > 100
                || mc.player.distanceToSqr(payload.point()) > RANGE_SQUARED
                || !(mc.level.getEntity(payload.caster()) instanceof LivingEntity caster)
                || !payload.owner().equals(caster.getUUID())) return;
        ensure(mc.level);
        if (payload.phase() == SveWeaponSkillFxPayload.CANCEL) {
            remember(cancelKey(payload.owner(), spec, payload.castTick()), mc.level.getGameTime());
            EVENTS.removeIf(event -> event.owner().equals(payload.owner()) && event.cast() == payload.castTick()
                    && event.spec().equals(spec));
            SveWeaponPresentation.confirmSkill(caster, payload.skill(), payload.castTick(), true);
            return;
        }
        int duration = switch (payload.phase()) {
            case SveWeaponSkillFxPayload.BLOCK -> 8;
            case SveWeaponSkillFxPayload.HIT -> 7;
            case SveWeaponSkillFxPayload.DISPLACE -> 12;
            default -> spec.shape() == SveWeaponSkills.Shape.LINE ? 17 : 13;
        };
        var event = new Event(payload.owner(), payload.castTick(), spec, payload.phase(), payload.point(),
                payload.end(), payload.yaw(), payload.target(), payload.seed(), mc.level.getGameTime(), duration);
        if (add(event) && (payload.phase() == SveWeaponSkillFxPayload.HIT
                || payload.phase() == SveWeaponSkillFxPayload.DISPLACE)) {
            SveWeaponPresentation.confirmSkill(caster, payload.skill(), payload.castTick(), false);
        }
    }

    private static boolean finite(Vec3 point) {
        return Double.isFinite(point.x) && Double.isFinite(point.y) && Double.isFinite(point.z);
    }

    private static boolean recent(ClientLevel level, long tick) {
        long now = level.getGameTime();
        return tick >= now - 80 && tick <= now + 40;
    }

    private static Key cancelKey(UUID owner, SveWeaponSkills.Spec spec, long cast) {
        return new Key(owner, spec.path(), cast, SveWeaponSkillFxPayload.CANCEL, -1);
    }

    private static boolean remember(Key key, long now) {
        if (SEEN.putIfAbsent(key, now) != null) return false;
        while (SEEN.size() > 512) SEEN.pollFirstEntry();
        return true;
    }

    private static boolean add(Event event) {
        Key key = new Key(event.owner(), event.spec().path(), event.cast(), event.phase(), event.target());
        if (SEEN.containsKey(cancelKey(event.owner(), event.spec(), event.cast())) || !remember(key, event.born())) return false;
        sound(event);
        if (Config.ENABLE_WEAPON_SPECIAL_EFFECTS.getAsBoolean()) {
            EVENTS.addLast(event);
            while (EVENTS.size() > LIMIT) EVENTS.removeFirst();
        }
        return true;
    }

    private static void sound(Event event) {
        boolean charge = event.phase() == CHARGE;
        if (!charge && event.phase() != SveWeaponSkillFxPayload.PULSE) return;
        SoundEvent sound = switch (event.spec().weapon()) {
            case "diamond_wand" -> charge ? SoundEvents.AMETHYST_BLOCK_CHIME : SoundEvents.AMETHYST_CLUSTER_BREAK;
            case "heavy_shield" -> charge ? SoundEvents.SHIELD_BLOCK : SoundEvents.IRON_GOLEM_ATTACK;
            default -> charge ? SoundEvents.TRIDENT_THROW.value() : event.spec().shape() == SveWeaponSkills.Shape.LINE
                    ? SoundEvents.DEEPSLATE_BREAK : SoundEvents.PLAYER_ATTACK_SWEEP;
        };
        float pitch = event.spec().weapon().equals("diamond_wand") ? 1.4f : charge ? .7f : .85f;
        current.playLocalSound(event.point().x, event.point().y + .75, event.point().z, sound,
                SoundSource.PLAYERS, charge ? .45f : .65f, pitch, false);
    }

    static void render(RenderLevelStageEvent event, MultiBufferSource.BufferSource buffers, double now) {
        if (EVENTS.isEmpty()) return;
        var eye = event.getCamera().getPosition();
        var stack = event.getPoseStack();
        stack.pushPose();
        stack.translate(-eye.x, -eye.y, -eye.z);
        for (int pass = 0; pass < 2; pass++) {
            boolean edge = pass == 0;
            var type = edge ? WeaponEffectRenderTypes.IMPACT_EDGE : WeaponEffectRenderTypes.MOLTEN_GLOW;
            var geometry = new SveSkillGeometry(buffers.getBuffer(type), stack.last().pose(), eye, edge);
            for (Event effect : EVENTS) {
                double age = now - effect.born();
                if (age >= 0 && age <= effect.duration() && effect.point().distanceToSqr(eye) <= RANGE_SQUARED) {
                    geometry.draw(effect, (float) (age / effect.duration()));
                }
            }
            buffers.endBatch(type);
        }
        stack.popPose();
    }
}
