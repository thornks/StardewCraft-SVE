package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.stardew.craft.block.nature.ForageBlock;
import com.stardew.craft.manager.ForageSpawnService;
import com.stardew.craft.sve.SveForageSpawnService;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** Retain SC's chunk, surface, region, special-block and once-a-day checks. */
@Mixin(value = ForageSpawnService.class, remap = false)
public abstract class ForageSpawnServiceMixin {
    // SC's suffix check would roll its coral/urchin table twice on the same beach.
    @WrapOperation(method = "onNewDay", at = @At(value = "INVOKE",
            target = "Ljava/lang/String;endsWith(Ljava/lang/String;)Z"), require = 1, allow = 1)
    private static boolean stardewcraftsve$singleTidePool(String name, String suffix, Operation<Boolean> check) {
        return !"stardewcraftsve:beach".equals(name) && check.call(name, suffix);
    }

    @WrapOperation(method = "spawnZone", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/manager/ForageSpawnService;countForageInZone(Lnet/minecraft/server/level/ServerLevel;Lcom/stardew/craft/manager/ForageSpawnService$ForageZone;)I"),
            require = 1, allow = 1)
    private static int stardewcraftsve$separateCaps(ServerLevel level, @Coerce Object zone, Operation<Integer> count) {
        String name = ((ForageZoneAccessor) zone).stardewcraftsve$zoneName();
        return SveForageSpawnService.countInZone(name, () -> count.call(level, zone));
    }

    @ModifyExpressionValue(method = "countForageAtColumn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getBlock()Lnet/minecraft/world/level/block/Block;"),
            require = 1, allow = 1)
    private static Block stardewcraftsve$matchingForage(Block block) {
        return block instanceof ForageBlock && !SveForageSpawnService.countsHere(block) ? Blocks.AIR : block;
    }
}
