package com.stardew.craft.sve;

import com.stardew.craft.sve.combat.SveWeaponSkills;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Makes native shield blocking authoritative before StardewCraft converts incoming player damage. */
final class SveHeavyShieldHandler {
    private SveHeavyShieldHandler() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, SveHeavyShieldHandler::onIncomingDamage);
    }

    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getAmount() <= 0.0F) return;
        boolean parry = SveWeaponSkills.guarding(player) && canParry(player, event.getSource());
        if (!parry && (!player.getUseItem().is(ModItems.HEAVY_SHIELD.get())
                || !player.isDamageSourceBlocked(event.getSource()))) return;

        float blockedDamage = event.getAmount();
        event.setAmount(0.0F);
        // Setting only the amount to zero still plays the hurt animation and knocks the player back.
        event.setCanceled(true);
        player.awardStat(Stats.DAMAGE_BLOCKED_BY_SHIELD, Math.round(blockedDamage * 10.0F));
        player.level().broadcastEntityEvent(player, (byte) 29);
        SveWeaponSkills.shieldBlocked(player);

        if (!event.getSource().is(DamageTypeTags.IS_PROJECTILE)
                && event.getSource().getDirectEntity() instanceof LivingEntity attacker) {
            if (parry) attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,
                    SveWeaponSkills.GUARD.slowTicks(), 1, false, false, true), player);
            attacker.knockback(parry ? SveWeaponSkills.GUARD.push() : 0.5,
                    player.getX() - attacker.getX(), player.getZ() - attacker.getZ());
            if (attacker.canDisableShield()) {
                if (player.getUseItem().is(ModItems.HEAVY_SHIELD.get())) {
                    player.disableShield();
                } else {
                    // Vanilla disableShield targets getUseItem(), which is empty for a skill-key parry.
                    player.getCooldowns().addCooldown(ModItems.HEAVY_SHIELD.get(), 100);
                    player.level().broadcastEntityEvent(player, (byte) 30);
                }
            }
        }
    }

    /** Vanilla frontal test without the five-tick raising delay; this never starts a held-use session. */
    private static boolean canParry(ServerPlayer player, DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_SHIELD)
                || source.getDirectEntity() instanceof AbstractArrow arrow && arrow.getPierceLevel() > 0) return false;
        Vec3 point = source.getSourcePosition();
        return point != null && point.subtract(player.position()).multiply(1, 0, 1)
                .dot(Vec3.directionFromRotation(0, player.getYHeadRot())) > 0;
    }
}
