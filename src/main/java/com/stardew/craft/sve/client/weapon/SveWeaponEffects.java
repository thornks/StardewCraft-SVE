package com.stardew.craft.sve.client.weapon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.stardew.craft.Config;
import com.stardew.craft.client.weapon.firstperson.BladeMotion;
import com.stardew.craft.client.weapon.firstperson.BladeRig;
import com.stardew.craft.combat.network.MeleeImpactPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Function;

/** Small geometry-only trails and confirmed-contact accents. No textures, post-processing or tick scans. */
final class SveWeaponEffects {
    private SveWeaponEffects() {}

    static void swing(LivingEntity entity, SveWeaponAssets.Asset asset) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        float pitch = asset.heavy() ? .65f : asset.kind().equals("dagger") ? 1.65f : asset.shield() ? .8f : 1.05f;
        level.playLocalSound(entity.getX(), entity.getY() + 1, entity.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, asset.heavy() ? .38f : .2f, pitch, false);
    }

    static void impact(MeleeImpactPayload payload, SveWeaponAssets.Asset asset, boolean sound) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        if (sound) {
            SoundEvent hit = asset.shield() ? SoundEvents.SHIELD_BLOCK
                    : asset.heavy() ? SoundEvents.ANVIL_HIT
                    : asset.kind().equals("wand") ? SoundEvents.AMETHYST_BLOCK_HIT : SoundEvents.PLAYER_ATTACK_CRIT;
            level.playLocalSound(payload.x(), payload.y(), payload.z(), hit, SoundSource.PLAYERS,
                    asset.heavy() ? .24f : .2f, asset.heavy() ? .65f : 1.35f, false);
        }
        if (!Config.ENABLE_WEAPON_SPECIAL_EFFECTS.getAsBoolean()) return;
        Vector3f color = new Vector3f((asset.color() >> 16 & 255) / 255f,
                (asset.color() >> 8 & 255) / 255f, (asset.color() & 255) / 255f);
        var dust = new DustParticleOptions(color, asset.heavy() ? 1.1f : .75f);
        int count = payload.critical() ? 7 : 4;
        for (int i = 0; i < count; i++) {
            double angle = Math.PI * 2 * i / count;
            double dx = Math.cos(angle) * .13, dy = (i % 3 - 1) * .07, dz = Math.sin(angle) * .13;
            level.addParticle(dust, payload.x() + dx, payload.y() + dy, payload.z() + dz, dx * .2, .025, dz * .2);
            if (payload.critical() && i % 2 == 0) level.addParticle(ParticleTypes.CRIT,
                    payload.x(), payload.y(), payload.z(), dx, .06, dz);
        }
        if (asset.heavy() && (payload.kind() == MeleeImpactPayload.Kind.GROUND
                || payload.kind() == MeleeImpactPayload.Kind.SLAM)) {
            var pos = BlockPos.containing(payload.x(), payload.y() - .1, payload.z());
            var state = level.getBlockState(pos);
            if (!state.isAir()) for (int i = 0; i < 5; i++) level.addParticle(
                    new BlockParticleOption(ParticleTypes.BLOCK, state),
                    payload.x(), payload.y() + .05, payload.z(),
                    Math.cos(i * Math.PI * .4) * .12, .12, Math.sin(i * Math.PI * .4) * .12);
        }
    }

    static void trail(PoseStack pose, MultiBufferSource buffers, SveWeaponAssets.Asset asset,
                      BladeMotion.Clip clip, float time, Function<Float, Matrix4f> itemAt) {
        if (clip == null || asset.shield()) return;
        if (clip.strikes().isEmpty()) segment(pose, buffers, asset, time, clip.cutStart(), clip.cutEnd(), itemAt);
        else for (var strike : clip.strikes()) segment(pose, buffers, asset, time, strike.cutStart(), strike.cutEnd(), itemAt);
    }

    private static void segment(PoseStack pose, MultiBufferSource buffers, SveWeaponAssets.Asset asset,
                                 float time, float cutStart, float cutEnd, Function<Float, Matrix4f> itemAt) {
        float life = asset.heavy() ? 145 : 105;
        float start = Math.max(cutStart, time - life), end = Math.min(cutEnd, time);
        if (end <= start || time < 0) return;
        Vector3f inner = new Vector3f(asset.anchors().grip()).lerp(asset.anchors().tip(),
                asset.kind().equals("wand") ? .8f : .48f);
        Vector3f outer = new Vector3f(asset.anchors().tip());
        var vertices = buffers.getBuffer(RenderType.lightning());
        Matrix4f matrix = pose.last().pose();
        Matrix4f previous = itemAt.apply(start);
        Vector3f a = BladeRig.point(previous, inner), b = BladeRig.point(previous, outer);
        for (int i = 1; i <= 9; i++) {
            float at = start + (end - start) * i / 9;
            Matrix4f current = itemAt.apply(at);
            Vector3f c = BladeRig.point(current, inner), d = BladeRig.point(current, outer);
            int alpha = Math.clamp((int) (100 * Math.pow(1 - (time - at) / life, 2)), 0, 100);
            vertex(vertices, matrix, a, asset.color(), alpha);
            vertex(vertices, matrix, b, asset.color(), alpha);
            vertex(vertices, matrix, d, asset.color(), alpha);
            vertex(vertices, matrix, c, asset.color(), alpha);
            a = c;b = d;
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f matrix, Vector3f position, int color, int alpha) {
        out.addVertex(matrix, position.x, position.y, position.z)
                .setColor(color >> 16 & 255, color >> 8 & 255, color & 255, alpha);
    }
}
