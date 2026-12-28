package com.stardew.craft.sve.mixin;

import com.stardew.craft.animal.runtime.LivestockService;
import com.stardew.craft.sve.animal.SveFarmAnimalEntity;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.PathfinderMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Trigger once after the server accepts first petting. The host supplies its own sound and XP.
 */
@Mixin(LivestockService.class)
public abstract class LivestockServiceMixin {
    @Inject(
            method = "pet",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/stardew/craft/animal/runtime/LivestockWorldData;put(Lcom/stardew/craft/animal/runtime/LivestockRecord;)V",
                    shift = At.Shift.AFTER
            ),
            require = 1
    )
    private static void stardewcraftsve$triggerAddonPetEmote(
            ServerPlayer player,
            PathfinderMob entity,
            CallbackInfo callbackInfo
    ) {
        if (entity instanceof SveFarmAnimalEntity animal) animal.reactToPet();
    }

    @ModifyArgs(method = "pet", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"))
    private static void sve$raisePetParticles(Args args, ServerPlayer player, PathfinderMob entity) {
        if (entity instanceof SveFarmAnimalEntity animal) {
            args.set(2, animal.getY() + animal.petHeadHeight() + .08);
        }
    }
}
