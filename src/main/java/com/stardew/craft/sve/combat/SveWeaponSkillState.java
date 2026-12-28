package com.stardew.craft.sve.combat;

import com.stardew.craft.combat.ResolvedWeaponHit;
import com.stardew.craft.combat.skill.SkillContext;
import com.stardew.craft.combat.skill.WeaponGroundContact;
import com.stardew.craft.combat.skill.WeaponSkillAnimationLock;
import com.stardew.craft.combat.skill.WeaponSkillDamage;
import com.stardew.craft.combat.skill.runtime.SkillExecutionContext;
import com.stardew.craft.combat.skill.runtime.SkillInstance;
import com.stardew.craft.combat.skill.runtime.SkillTickResult;
import com.stardew.craft.core.ModDimensions;
import com.stardew.craft.event.FarmAreaProtectionEvents;
import com.stardew.craft.sve.network.SveWeaponSkillFxPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** One short cast. Every target is rechecked at contact and damaged at most once. No global tick scans. */
final class SveWeaponSkillState implements SkillInstance.ExecutionState {
    private final SveWeaponSkills.Spec spec;
    private final Vec3 origin, forward;
    private final float yaw;
    private final long start, seed;
    private final int slot;
    private final ItemStack held;
    private final Set<UUID> struck = new HashSet<>();
    private final Set<UUID> confirmed = new HashSet<>();
    private UUID currentTarget;
    private int pulses;
    private boolean stopped;

    SveWeaponSkillState(SveWeaponSkills.Spec spec, SkillExecutionContext context, SkillInstance instance) {
        this.spec = spec;
        origin = instance.origin();
        forward = SveWeaponSkillGeometry.forward(instance.direction(), context.player().getYRot());
        yaw = context.player().getYRot();
        start = instance.startGameTick();
        seed = instance.seed();
        slot = context.player().getInventory().selected;
        held = context.player().getMainHandItem();
    }

    boolean guarding(ServerPlayer player) {
        long age = player.level().getGameTime() - start;
        return spec.shape() == SveWeaponSkills.Shape.GUARD && age >= 0 && age < spec.duration()
                && player.getInventory().selected == slot && player.getMainHandItem() == held
                && !player.getCooldowns().isOnCooldown(held.getItem()) && !player.isSpectator();
    }

    SkillTickResult advance(SkillExecutionContext context) {
        var player = context.player();
        if (player.getInventory().selected != slot || player.getMainHandItem() != held
                || player.isSpectator() || player.distanceToSqr(origin) > 36) {
            return SkillTickResult.CANCEL;
        }
        long age = context.nowTick() - start;
        if (spec.shape() == SveWeaponSkills.Shape.GUARD) {
            if (!guarding(player) && age < spec.duration()) return SkillTickResult.CANCEL;
            return age >= spec.duration() ? SkillTickResult.COMPLETE : SkillTickResult.CONTINUE;
        }
        int count = spec.shape() == SveWeaponSkills.Shape.LINE ? 4 : 1;
        // A slow server may be late. It still resolves each authored phase once in order.
        while (!stopped && pulses < count && age >= spec.contact() + pulses * 2L) {
            pulses++;
            double travel = spec.shape() == SveWeaponSkills.Shape.LINE ? pulses * 2.0 : spec.range();
            Vec3 point = origin;
            if (spec.shape() == SveWeaponSkills.Shape.LINE) {
                point = traceGround(player, travel);
                if (point == null) { stopped = true; break; }
            }
            SveWeaponSkillFxPayload.send(player, spec.id().toString(), start, SveWeaponSkillFxPayload.PULSE,
                    point, origin, yaw, -pulses, seed);
            damageTargets(context, travel);
        }
        return age >= spec.duration() ? SkillTickResult.COMPLETE : SkillTickResult.CONTINUE;
    }

    private Vec3 traceGround(ServerPlayer player, double travel) {
        var level = player.serverLevel();
        Vec3 end = origin.add(forward.scale(travel));
        if (!clear(player, origin.add(0, .65, 0), end.add(0, .65, 0))) return null;
        // A two-block animation step must not bridge a missing floor tile between pulse centers.
        Vec3 point = null;
        for (double distance = travel - 1.5; distance <= travel; distance += .5) {
            Vec3 at = origin.add(forward.scale(distance));
            var hit = WeaponGroundContact.find(level, player, at);
            if (hit == null) return null;
            point = hit.getLocation();
        }
        return point;
    }

    private void damageTargets(SkillExecutionContext context, double travel) {
        if (struck.size() >= SveWeaponSkills.MAX_TARGETS) return;
        var player = context.player();
        double range = spec.range();
        var box = new AABB(origin.add(-range, -1.5, -range), origin.add(range, 3, range));
        var targets = player.serverLevel().getEntitiesOfClass(LivingEntity.class, box,
                target -> candidate(player, target)
                        && !struck.contains(target.getUUID())
                        && SveWeaponSkillGeometry.contains(spec, target.position().subtract(origin), forward, travel)
                        && clear(player, origin.add(0, .65, 0), target.getBoundingBox().getCenter()));
        targets.sort(Comparator.comparingDouble((LivingEntity target) -> target.distanceToSqr(origin))
                .thenComparingInt(LivingEntity::getId));
        for (LivingEntity target : targets) {
            if (struck.size() >= SveWeaponSkills.MAX_TARGETS) break;
            struck.add(target.getUUID());
            currentTarget = target.getUUID();
            try {
                WeaponSkillDamage.apply(player, target, SkillContext.builder().skillId(spec.id().toString())
                                .tier(spec.major() ? SkillContext.SkillTier.MAJOR : SkillContext.SkillTier.MINOR)
                                .damageMultiplier(spec.damage()).defaultKnockback(false).build(),
                        context.weaponSnapshot(), context.nowTick() + 2,
                        WeaponSkillDamage.AttackGatePolicy.RESPECT_AT_IMPACT,
                        WeaponSkillDamage.HitCooldownPolicy.BYPASS_FOR_AUTHORED_SEQUENCE);
            } finally {
                currentTarget = null;
            }
        }
    }

    private static boolean candidate(ServerPlayer player, LivingEntity target) {
        if (target == player || !target.isAlive() || !target.isAttackable() || target.isSpectator()
                || player.isAlliedTo(target) || target.isInvulnerableTo(player.damageSources().playerAttack(player))) return false;
        if (target instanceof Player other && (!player.canHarmPlayer(other) || other.isCreative())) return false;
        if (!(target instanceof Player || target instanceof Enemy
                || target instanceof Mob mob && mob.getTarget() == player)) return false;
        if (target instanceof TamableAnimal tame && tame.isTame()) return false;
        return player.isCreative() || player.level().dimension() != ModDimensions.STARDEW_VALLEY
                || !FarmAreaProtectionEvents.isOnProtectedFarm(player, target.blockPosition());
    }

    private static boolean clear(ServerPlayer player, Vec3 from, Vec3 to) {
        AABB path = new AABB(from, to);
        return player.level().hasChunksAt(BlockPos.containing(path.minX, path.minY, path.minZ),
                BlockPos.containing(path.maxX, path.maxY, path.maxZ))
                && player.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS;
    }

    void appliedHit(ServerPlayer player, ResolvedWeaponHit hit) {
        LivingEntity target = hit.target();
        if (!target.getUUID().equals(currentTarget) || !confirmed.add(target.getUUID())) return;
        Vec3 point = target.getBoundingBox().getCenter();
        Vec3 from = target.position();
        boolean blink = false;
        if (target.isAlive()) {
            if (spec.slowTicks() > 0) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    spec.slowTicks(), 1, false, false, true), player);
            if (spec.path().equals("crystal_banishment")) blink = banish(player, target);
            if (!blink && spec.push() > 0) {
                Vec3 away = target.position().subtract(origin);
                if (away.horizontalDistanceSqr() < 1.0E-6) away = forward;
                target.knockback(spec.push(), -away.x, -away.z);
                target.hurtMarked = true;
                if (target instanceof ServerPlayer other) {
                    com.stardew.craft.combat.skill.runtime.WeaponSkillMovementArbiter.revokeCurrent(other);
                    other.connection.send(new ClientboundSetEntityMotionPacket(other));
                }
            }
        }
        SveWeaponSkillFxPayload.send(player, spec.id().toString(), start,
                blink ? SveWeaponSkillFxPayload.DISPLACE : SveWeaponSkillFxPayload.HIT,
                blink ? from.add(0, target.getBbHeight() * .5, 0) : point,
                blink ? target.getBoundingBox().getCenter() : point, yaw, target.getId(), seed);
    }

    private boolean banish(ServerPlayer player, LivingEntity target) {
        if (!(target instanceof Mob) || target.isPassenger() || target.isVehicle()
                || target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE) >= .8) return false;
        Vec3 away = SveWeaponSkillGeometry.forward(target.position().subtract(origin), yaw);
        Vec3 from = target.position(), destination = from;
        var level = player.serverLevel();
        // Walk the entire displacement path. Never phase through a wall, force-load a chunk or place a mob in fluid.
        for (double distance = .25; distance <= 2.5; distance += .25) {
            Vec3 at = from.add(away.scale(distance));
            var box = target.getBoundingBox().move(at.subtract(from));
            if (!level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                    BlockPos.containing(box.maxX, box.maxY, box.maxZ)) || !level.getWorldBorder().isWithinBounds(box)
                    || !level.noCollision(target, box) || level.containsAnyLiquid(box)
                    || !clear(player, target.getBoundingBox().getCenter(), box.getCenter())
                    || target.onGround() && WeaponGroundContact.find(level, target, at) == null) break;
            destination = at;
        }
        if (destination.distanceToSqr(from) < .25) return false;
        target.teleportTo(destination.x, destination.y, destination.z);
        return true;
    }

    void finish(SkillExecutionContext context, SkillInstance.EndReason reason) {
        if (context.nowTick() < start + spec.duration()) WeaponSkillAnimationLock.clear(context.player());
        if (reason != SkillInstance.EndReason.COMPLETED) {
            SveWeaponSkillFxPayload.send(context.player(), spec.id().toString(), start,
                    SveWeaponSkillFxPayload.CANCEL, origin, origin, yaw, -1, seed);
        }
        struck.clear();confirmed.clear();currentTarget = null;
    }
}
