package com.stardew.craft.sve.combat;

import com.stardew.craft.combat.network.WeaponSkillAnimPayload;
import com.stardew.craft.combat.skill.WeaponGroundContact;
import com.stardew.craft.combat.skill.WeaponSkillAnimationLock;
import com.stardew.craft.combat.skill.WeaponSkillCooldowns;
import com.stardew.craft.combat.skill.runtime.RuntimeWeaponSkillHandler;
import com.stardew.craft.combat.skill.runtime.SkillExecutionContext;
import com.stardew.craft.combat.skill.runtime.SkillInstance;
import com.stardew.craft.combat.skill.runtime.SkillTickResult;
import com.stardew.craft.combat.skill.runtime.SkillValidation;
import com.stardew.craft.combat.skill.runtime.WeaponSkillRuntime;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Uses the host's prepare/commit lifecycle, cooldown synchronization and immutable release weapon. */
final class SveWeaponSkillHandler implements RuntimeWeaponSkillHandler {
    private final SveWeaponSkills.Spec spec;

    SveWeaponSkillHandler(SveWeaponSkills.Spec spec) { this.spec = spec; }

    @Override
    public SkillValidation validate(SkillExecutionContext context) {
        var player = context.player();
        if (context.hand() != InteractionHand.MAIN_HAND || !spec.accepts(context.weapon())
                || !ItemStack.isSameItemSameComponents(player.getMainHandItem(), context.weapon())
                || player.isSpectator() || !player.isAlive() || player.isSleeping()
                || player.getCooldowns().isOnCooldown(context.weapon().getItem())
                || WeaponSkillAnimationLock.isLocked(player, context.nowTick())
                || WeaponSkillRuntime.hasActive(player.getUUID(), spec.id())) {
            return SkillValidation.reject(SkillValidation.RejectionReason.INVALID_STATE);
        }
        if (WeaponSkillCooldowns.isOnCooldown(player, spec.weapon(), spec.id().toString(), context.nowTick())) {
            return SkillValidation.reject(SkillValidation.RejectionReason.COOLDOWN);
        }
        if (spec.shape() == SveWeaponSkills.Shape.LINE && (!player.onGround()
                || WeaponGroundContact.find(player.level(), player, player.position()) == null)) {
            return SkillValidation.reject(SkillValidation.RejectionReason.INVALID_STATE);
        }
        return SkillValidation.accept();
    }

    @Override
    public void begin(SkillExecutionContext context, SkillInstance instance) {
        WeaponSkillRuntime.commitCooldown(context, instance, spec.cooldown() * 20);
        instance.initializeExecutionState(new SveWeaponSkillState(spec, context, instance));
        instance.registerCommittedEffect(() -> {
            var player = context.player();
            // A remapped minor key must never leave the player stuck in vanilla's held-use state.
            if (spec.shape() != SveWeaponSkills.Shape.GUARD) player.stopUsingItem();
            WeaponSkillAnimationLock.setLock(player, context.nowTick(), spec.duration());
            PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,
                    new WeaponSkillAnimPayload(player.getId(), spec.weapon(), spec.id().toString(),
                            spec.duration(), spec.duration() + 12, instance.startGameTick(), spec.contact(),
                            instance.origin().x, instance.origin().y, instance.origin().z, player.getYRot(), instance.seed()));
        });
    }

    @Override
    public boolean completesImmediately() { return false; }

    @Override
    public SkillTickResult tick(SkillExecutionContext context, SkillInstance instance) {
        return instance.requireExecutionState(SveWeaponSkillState.class).advance(context);
    }

    @Override
    public void finish(SkillExecutionContext context, SkillInstance instance, SkillInstance.EndReason reason) {
        instance.executionState(SveWeaponSkillState.class).ifPresent(state -> state.finish(context, reason));
    }
}
