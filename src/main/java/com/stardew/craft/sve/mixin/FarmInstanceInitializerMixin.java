package com.stardew.craft.sve.mixin;

import com.stardew.craft.sve.tree.wild.SveFarmWildTreeGeneration;
import com.stardew.craft.tree.WildTrees;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Adds SVE wild-tree species to the farm ecology pass.
 *
 * <p>StardewCraft 0.6.2 moved initial farm tree placement out of
 * {@code FarmInstanceInitializer.spawnNaturalDebris} into the instance method
 * {@code FarmInitialEcology.ZoneRuntime.place}. The target is an instance
 * method, so the redirect handlers are instance methods as well. Behaviour is
 * unchanged: when the host is about to place an oak, maple or pine there is a
 * chance it becomes an SVE fir or birch instead, and base-tree saplings can be
 * swapped for SVE saplings.
 */
@Mixin(targets = "com.stardew.craft.farm.FarmInitialEcology$ZoneRuntime", remap = false)
public abstract class FarmInstanceInitializerMixin {
    @Redirect(
            method = "place",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/stardew/craft/tree/prefab/PrefabTreeManager;tryPlaceRandomVariant(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lcom/stardew/craft/tree/WildTrees$Def;)Z"
            ),
            require = 3
    )
    private boolean stardewcraftsve$placeFarmTree(ServerLevel level, BlockPos pos, WildTrees.Def type) {
        return SveFarmWildTreeGeneration.placeMatureTree(level, pos, type);
    }

    @Redirect(
            method = "place",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"
            ),
            require = 1
    )
    private boolean stardewcraftsve$placeFarmDebris(ServerLevel level, BlockPos pos,
                                                     BlockState state, int flags) {
        return SveFarmWildTreeGeneration.placeDebrisBlock(level, pos, state, flags);
    }
}
