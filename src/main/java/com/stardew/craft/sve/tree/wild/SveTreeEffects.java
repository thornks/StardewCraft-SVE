package com.stardew.craft.sve.tree.wild;

import com.stardew.craft.block.ModBlocks;
import com.stardew.craft.sound.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** Server-originated feedback, shared by clients without introducing a second falling entity. */
final class SveTreeEffects {
    private SveTreeEffects() {}

    static void shake(ServerLevel level, BlockPos pos, SveWildTreeType type) {
        level.playSound(null, pos, SoundEvents.AZALEA_LEAVES_HIT, SoundSource.BLOCKS, 0.6F, 1.0F);
        var leaves = type == SveWildTreeType.FIR ? ModBlocks.PINE_LEAVES.get() : ModBlocks.MAPLE_LEAVES.get();
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, leaves.defaultBlockState()),
                pos.getX() + 0.5, pos.getY() + 1.6, pos.getZ() + 0.5, 10, 0.25, 0.35, 0.25, 0.03);
    }

    static void crack(ServerLevel level, BlockPos root) {
        level.playSound(null, root, ModSounds.TREE_CRACK.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    static void falling(ServerLevel level, SveWildTreeBlockEntity tree, float progress) {
        // Same quadratic rotation as the authored 20-tick clips, pivot at the top of the stump.
        double angle = Math.PI * 0.5 * progress * progress;
        dust(level, tree, Math.sin(angle), Math.cos(angle), 2);
    }

    static void land(ServerLevel level, SveWildTreeBlockEntity tree) {
        BlockPos hit = tree.getBlockPos().relative(tree.fallDirection(), tree.getTreeType().trunkHeight() / 2);
        level.playSound(null, hit, ModSounds.TREE_THUD.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
        dust(level, tree, 1, 0, 7);
    }

    private static void dust(ServerLevel level, SveWildTreeBlockEntity tree, double horizontal,
                             double vertical, int samples) {
        var root = Vec3.atBottomCenterOf(tree.getBlockPos()).add(0, 1, 0);
        var dir = tree.fallDirection();
        var particle = new BlockParticleOption(ParticleTypes.BLOCK, tree.getBlockState());
        int length = tree.getTreeType().trunkHeight() - 1;
        for (int i = 0; i < samples; i++) {
            double distance = length * (i + 0.5) / samples;
            double x = root.x + dir.getStepX() * distance * horizontal;
            double y = root.y + distance * vertical;
            double z = root.z + dir.getStepZ() * distance * horizontal;
            level.sendParticles(particle, x, y, z, 4, 0.25, 0.20, 0.25, 0.025);
            level.sendParticles(ParticleTypes.ASH, x, y, z, 1, 0.18, 0.10, 0.18, 0.01);
        }
    }
}
