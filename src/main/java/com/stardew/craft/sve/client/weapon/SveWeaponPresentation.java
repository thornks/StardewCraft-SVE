package com.stardew.craft.sve.client.weapon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.stardew.craft.Config;
import com.stardew.craft.client.weapon.firstperson.BladeMotion;
import com.stardew.craft.client.weapon.firstperson.BladeRig;
import com.stardew.craft.client.weapon.firstperson.GalaxyDaggerHands;
import com.stardew.craft.client.weapon.firstperson.GalaxySwordHands;
import com.stardew.craft.combat.network.MeleeImpactPayload;
import com.stardew.craft.combat.network.HeavyHammerFxPayload;
import com.stardew.craft.combat.network.WeaponSkillAnimPayload;
import com.stardew.craft.sve.SveWeaponData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Six data-driven weapon presentations, with server-confirmed contacts and bounded client state. */
public final class SveWeaponPresentation {
    private static final int MAX_ACTORS = 64;
    private static final double RANGE_SQUARED = 48 * 48;
    private static final Map<Integer, Actor> ACTORS = new HashMap<>();
    private static ClientLevel level;
    private static ModelPart wideArms, slimArms;

    private SveWeaponPresentation() {}

    public static void clear() { ACTORS.clear();SveWeaponSkillEffects.clear();level = null; }

    public static void bake(EntityRenderersEvent.AddLayers event) {
        wideArms = event.getEntityModels().bakeLayer(ModelLayers.PLAYER);
        slimArms = event.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM);
    }

    public static boolean owns(LivingEntity entity) {
        return SveWeaponAssets.of(entity.getMainHandItem()) != null && canPose(entity);
    }

    private static boolean canPose(LivingEntity entity) {
        return entity instanceof AbstractClientPlayer player && entity.isAlive() && !entity.isSleeping()
                && !entity.isSpectator() && !player.isScoping() && !entity.isFallFlying() && !entity.isVisuallySwimming();
    }

    private static void ensureLevel() {
        var next = Minecraft.getInstance().level;
        if (next != level) { ACTORS.clear();SveWeaponSkillEffects.clear();level = next; }
    }

    public static void tick(ClientTickEvent.Post event) {
        ensureLevel();
        var mc = Minecraft.getInstance();
        if (level == null || mc.player == null || mc.isPaused()) return;
        SveWeaponSkillEffects.tick(level);
        ACTORS.entrySet().removeIf(entry -> !(level.getEntity(entry.getKey()) instanceof LivingEntity holder)
                || !canPose(holder) || !sameAsset(holder, entry.getValue().asset)
                || !entry.getValue().owner.equals(holder.getUUID())
                || holder.distanceToSqr(mc.player) > RANGE_SQUARED);
        double now = now(0);
        for (var holder : level.players()) {
            var asset = SveWeaponAssets.of(holder.getMainHandItem());
            if (asset == null || !canPose(holder) || holder.distanceToSqr(mc.player) > RANGE_SQUARED) continue;
            Actor actor = actor(holder, asset, now);
            if (actor == null) continue;
            actor.previousBlock = actor.block;
            float target = blocking(holder, asset) ? 1 : 0;
            actor.block += (target - actor.block) * .55f;
            if (Math.abs(target - actor.block) < .01f) actor.block = target;
            if (target > 0 && !actor.skillBusy(now)) { actor.clip = null;continue; }
            if (holder.swinging && holder.swingTime <= 1 && holder.swingingArm == InteractionHand.MAIN_HAND
                    && level.getGameTime() - actor.lastSwing > 2 && !actor.skillBusy(now)) {
                actor.lastSwing = level.getGameTime();
                var motion = asset.motion();
                actor.combo = now - actor.lastStart < motion.comboResetMs ? (actor.combo + 1) % motion.clips.size() : 0;
                actor.begin(motion.clips.get(actor.combo), now, false);
                SveWeaponEffects.swing(holder, asset);
            }
        }
    }

    private static boolean sameAsset(LivingEntity holder, SveWeaponAssets.Asset asset) {
        return SveWeaponAssets.of(holder.getMainHandItem()) == asset;
    }

    private static Actor actor(LivingEntity entity, SveWeaponAssets.Asset asset, double now) {
        Actor current = ACTORS.get(entity.getId());
        if (current != null && current.asset == asset && current.owner.equals(entity.getUUID())) return current;
        if (current == null && ACTORS.size() >= MAX_ACTORS) return null;
        var next = new Actor(asset, entity.getUUID(), now);
        ACTORS.put(entity.getId(), next);
        return next;
    }

    private static boolean blocking(LivingEntity entity, SveWeaponAssets.Asset asset) {
        return asset.shield() && entity.isUsingItem() && entity.getUsedItemHand() == InteractionHand.MAIN_HAND;
    }

    /** Called only after the host receives its authoritative skill-animation message. */
    public static boolean skill(WeaponSkillAnimPayload payload) {
        ensureLevel();
        if (level == null || !(level.getEntity(payload.casterEntityId()) instanceof LivingEntity entity)) return false;
        var asset = SveWeaponAssets.of(entity.getMainHandItem());
        if (asset == null || !canPose(entity)) return false;
        if (!asset.id().equals(payload.weaponId())
                && !SveWeaponData.skillFamily(asset.id(), entity.getMainHandItem()).equals(payload.weaponId())) return false;
        BladeMotion.Clip clip = asset.motion().skill(payload.skillId());
        if (clip == null) return false;
        var mc = Minecraft.getInstance();
        if (mc.player == null || entity.distanceToSqr(mc.player) > RANGE_SQUARED) return true;
        double now = now(0);
        Actor actor = actor(entity, asset, now);
        if (actor == null) return true;
        if (payload.startGameTick() < actor.skillTick) return true;
        if (payload.skillId().equals("galaxy_dagger_ready")) {
            clip = asset.motion().skill("galaxy_dagger_starstab");
            if (clip == null) return false;
        }
        if (actor.skillTick == payload.startGameTick() && payload.skillId().equals(actor.skillId)) return true;
        if (clip.name().equals("galaxy_dagger_starstab") && actor.clip != null
                && actor.clip.name().equals(clip.name()) && actor.time(now) < clip.length() - 60) {
            // The server sends READY and then one cue per stab. Keep one clip, but play each distinct cue.
            actor.skillTick = payload.startGameTick();actor.skillId = payload.skillId();
            SveInheritedWeaponEffects.start(payload, asset.id());
            return true;
        }
        actor.skillTick = payload.startGameTick();actor.skillId = payload.skillId();
        actor.begin(clip, now, true);
        if (!SveInheritedWeaponEffects.start(payload, asset.id())) SveWeaponSkillEffects.start(payload, entity);
        return true;
    }

    static void confirmSkill(LivingEntity player, String skill, long castTick, boolean cancel) {
        Actor actor = ACTORS.get(player.getId());
        if (actor == null || !actor.owner.equals(player.getUUID()) || actor.skillTick != castTick
                || !skill.equals(actor.skillId)) return;
        if (cancel) { actor.clip = null; actor.skill = false; }
        else actor.confirm(now(0), skill, false);
    }

    /** No speculative hit particles, damage, targeting or cooldown changes are made here. */
    public static boolean impact(MeleeImpactPayload payload) {
        if (!SveWeaponAssets.IDS.contains(payload.weaponId())) return false;
        ensureLevel();
        if (level == null || !(level.getEntity(payload.casterId()) instanceof LivingEntity entity)) return true;
        var asset = SveWeaponAssets.of(entity.getMainHandItem());
        var mc = Minecraft.getInstance();
        if (asset == null || !asset.id().equals(payload.weaponId()) || mc.player == null
                || entity.distanceToSqr(mc.player) > RANGE_SQUARED) return true;
        Actor actor = ACTORS.get(entity.getId());
        if (actor != null && (actor.asset != asset || !actor.owner.equals(entity.getUUID()))) actor = null;
        if (actor != null) actor.confirm(now(0), payload);
        if (!SveInheritedWeaponEffects.impact(payload)) {
            SveWeaponEffects.impact(payload, asset, actor == null || actor.lastImpactSound != payload.gameTick());
        }
        if (actor != null) actor.lastImpactSound = payload.gameTick();
        return true;
    }

    /** Heavy-hammer skills use their own confirmed-contact packet in the host. Keep its world effects. */
    public static boolean heavyImpact(HeavyHammerFxPayload payload) {
        ensureLevel();
        var mc = Minecraft.getInstance();
        if (level == null || mc.player == null || payload.caster() != mc.player.getId()) return false;
        var asset = SveWeaponAssets.of(mc.player.getMainHandItem());
        if (asset == null || !"hammer".equals(asset.kind())) return false;
        Actor actor = ACTORS.get(payload.caster());
        if (actor != null && actor.asset == asset && actor.owner.equals(mc.player.getUUID())
                && payload.phase() == HeavyHammerFxPayload.HIT) {
            actor.confirm(now(0), payload.skill(), false);
        }
        return true;
    }

    private record Sample(SveWeaponAssets.Asset asset, BladeMotion.Pose pose, BladeMotion.Clip clip,
                          float time, float weight, boolean twoHands, Actor actor) {}

    private static Sample sample(LivingEntity entity, InteractionHand hand, float partial) {
        var asset = SveWeaponAssets.of(entity.getItemInHand(hand));
        if (asset == null || !canPose(entity)) return null;
        if (hand == InteractionHand.OFF_HAND) {
            float guard = asset.shield() && entity.isUsingItem() && entity.getUsedItemHand() == hand
                    ? SveWeaponRig.smooth((entity.getTicksUsingItem() + partial) / 4f) : 0;
            var rest = asset.motion().rest;
            var block = asset.motion().skill("block");
            var pose = guard == 0 || block == null ? rest : rest.lerp(block.sample(block.length()), guard);
            return new Sample(asset, pose, null, 0, guard, false, null);
        }
        Actor actor = ACTORS.get(entity.getId());
        if (actor != null && (actor.asset != asset || !actor.owner.equals(entity.getUUID()))) actor = null;
        double now = now(partial);
        BladeMotion.Pose pose = actor == null ? asset.motion().rest : actor.pose(now);
        float time = actor == null ? 0 : actor.time(now);
        BladeMotion.Clip clip = actor == null || actor.clip == null || time >= actor.clip.length() ? null : actor.clip;
        float weight = clip == null ? 0 : attackWeight(clip, time);
        float block = actor == null ? blocking(entity, asset) ? 1 : 0 : Mth.lerp(partial, actor.previousBlock, actor.block);
        if (asset.shield() && block > 0) {
            var guard = asset.motion().skill("block");
            if (guard != null) pose = pose.lerp(guard.sample(guard.length()), SveWeaponRig.smooth(block));
            weight = Math.max(weight, block);
        }
        return new Sample(asset, pose, clip, time, weight,
                asset.twoHanded() && entity.getOffhandItem().isEmpty(), actor);
    }

    private static float attackWeight(BladeMotion.Clip clip, float time) {
        return SveWeaponRig.smooth(Math.min(time / 45, (clip.length() - time) / 120));
    }

    public static void draw(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.getCameraEntity() != player || player.isScoping()
                || !mc.options.getCameraType().isFirstPerson()) return;
        Sample sample = sample(player, event.getHand(), event.getPartialTick());
        // The hand renderer may still be putting the previous item away during a hotbar switch.
        if (sample == null || sample.asset != SveWeaponAssets.of(event.getItemStack())) return;
        if (event.getHand() == InteractionHand.MAIN_HAND
                && ("tempered_galaxy_sword".equals(sample.asset.id()) && GalaxySwordHands.drawsHand()
                || "tempered_galaxy_dagger".equals(sample.asset.id()) && GalaxyDaggerHands.drawsHand())) return;
        event.setCanceled(true);
        boolean left = (player.getMainArm() == HumanoidArm.LEFT) == (event.getHand() == InteractionHand.MAIN_HAND);
        var asset = sample.asset;
        var arm = BladeRig.arm(asset.motion(), sample.pose);
        var item = BladeRig.item(asset.motion(), sample.pose, asset.anchors());
        if (left) { arm = BladeRig.mirrored(arm);item = SveWeaponRig.leftItem(item); }
        var pose = event.getPoseStack();
        var buffers = event.getMultiBufferSource();
        pose.pushPose();
        float equip = sample.actor == null ? 1 : SveWeaponRig.smooth((float) (now(event.getPartialTick()) - sample.actor.equipped) / 200);
        pose.translate(0, -.45f * (1 - equip), 0);
        if (Config.ENABLE_WEAPON_SPECIAL_EFFECTS.getAsBoolean()) {
            SveWeaponEffects.trail(pose, buffers, asset, sample.clip, sample.time,
                    at -> {
                        var matrix = BladeRig.item(asset.motion(), sample.actor.poseAt(at), asset.anchors());
                        return left ? SveWeaponRig.leftItem(matrix) : matrix;
                    });
        }
        if (!player.isInvisible()) {
            if (sample.twoHands) renderArm(pose, buffers, event.getPackedLight(), player, !left,
                    SveWeaponRig.supportArm(sample.pose, left));
            renderArm(pose, buffers, event.getPackedLight(), player, left, arm);
        }
        renderItem(player, event.getItemStack(), left, pose, buffers, event.getPackedLight(), item);
        pose.popPose();
    }

    private static boolean slim(LivingEntity entity) {
        return entity instanceof AbstractClientPlayer player && player.getSkin().model() == PlayerSkin.Model.SLIM;
    }

    private static void renderArm(PoseStack pose, MultiBufferSource buffers, int light, LocalPlayer player,
                                  boolean left, Matrix4f matrix) {
        boolean slim = slim(player);
        ModelPart root = slim ? slimArms : wideArms;
        if (root == null) return;
        ModelPart arm = root.getChild(left ? "left_arm" : "right_arm");
        ModelPart sleeve = root.getChild(left ? "left_sleeve" : "right_sleeve");
        float centerX = (left ? -1 : 1) * (slim ? -.5f : -1);
        pose.pushPose();pose.mulPose(matrix);
        pose.translate(-(arm.x + centerX) / 16, -(arm.y + 8) / 16, 0);
        var skin = player.getSkin().texture();
        arm.render(pose, buffers.getBuffer(RenderType.entitySolid(skin)), light, OverlayTexture.NO_OVERLAY);
        if (player.isModelPartShown(left ? PlayerModelPart.LEFT_SLEEVE : PlayerModelPart.RIGHT_SLEEVE)) {
            sleeve.render(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), light, OverlayTexture.NO_OVERLAY);
        }
        pose.popPose();
    }

    public static boolean applyBody(HumanoidModel<?> model, LivingEntity entity, float partial) {
        boolean left = entity.getMainArm() == HumanoidArm.LEFT;
        Sample offHand = sample(entity, InteractionHand.OFF_HAND, partial);
        if (offHand != null) {
            var off = body(entity, offHand, !left);
            setArm(left ? model.rightArm : model.leftArm, off.shoulder(), off.arm());
        }
        Sample sample = sample(entity, InteractionHand.MAIN_HAND, partial);
        if (sample == null) return false;
        var frame = body(entity, sample, left);
        setArm(left ? model.leftArm : model.rightArm, frame.shoulder(), frame.arm());
        if (sample.twoHands) setArm(left ? model.rightArm : model.leftArm, frame.supportShoulder(), frame.supportArm());
        return true;
    }

    private static SveWeaponRig.Body body(LivingEntity entity, Sample sample, boolean left) {
        return SveWeaponRig.body(sample.asset, sample.pose, sample.weight, sample.twoHands, slim(entity),
                left, entity.isCrouching());
    }

    private static void setArm(ModelPart arm, Vector3f shoulder, Matrix3f rotation) {
        arm.x = -shoulder.x / SveWeaponRig.SCALE * 16;
        arm.y = (-shoulder.y / SveWeaponRig.SCALE + SveWeaponRig.MODEL_DROP) * 16;
        arm.z = shoulder.z / SveWeaponRig.SCALE * 16;
        var angles = new Matrix4f().set3x3(rotation).getEulerAnglesZYX(new Vector3f());
        arm.xRot = angles.x;arm.yRot = angles.y;arm.zRot = angles.z;
    }

    public static boolean drawThirdPerson(LivingEntity entity, ItemStack stack, HumanoidArm arm,
                                          PoseStack pose, MultiBufferSource buffers, int light) {
        var asset = SveWeaponAssets.of(stack);
        if (asset == null) return false;
        InteractionHand hand = arm == entity.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        Sample sample = sample(entity, hand, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (sample == null || sample.asset != asset) return false;
        pose.pushPose();
        pose.translate(0, SveWeaponRig.MODEL_DROP, 0);
        pose.scale(1 / SveWeaponRig.SCALE, 1 / SveWeaponRig.SCALE, 1 / SveWeaponRig.SCALE);
        pose.scale(-1, -1, 1);
        boolean left = arm == HumanoidArm.LEFT;
        renderItem(entity, stack, left, pose, buffers, light, body(entity, sample, left).item());
        pose.popPose();
        return true;
    }

    private static void renderItem(LivingEntity entity, ItemStack stack, boolean left, PoseStack pose,
                                    MultiBufferSource buffers, int light, Matrix4f matrix) {
        var renderer = Minecraft.getInstance().getItemRenderer();
        pose.pushPose();pose.mulPose(matrix);
        renderer.render(stack, ItemDisplayContext.NONE, left, pose, buffers, light, OverlayTexture.NO_OVERLAY,
                renderer.getModel(stack, entity.level(), entity, entity.getId()));
        pose.popPose();
    }

    public static void renderWorld(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || !Config.ENABLE_WEAPON_SPECIAL_EFFECTS.getAsBoolean()) return;
        ensureLevel();
        var mc = Minecraft.getInstance();
        if (level == null || mc.player == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var camera = event.getCamera();
        var eye = camera.getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        SveWeaponSkillEffects.render(event, buffers, level.getGameTime() + partial);
        for (var entry : ACTORS.entrySet()) {
            if (!(level.getEntity(entry.getKey()) instanceof LivingEntity entity) || entity.isInvisible()
                    || entity.distanceToSqr(mc.player) > RANGE_SQUARED
                    || entity == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) continue;
            Sample sample = sample(entity, InteractionHand.MAIN_HAND, partial);
            if (sample == null || sample.clip == null) continue;
            var position = entity.getPosition(partial);
            pose.pushPose();
            pose.translate(position.x - eye.x, position.y - eye.y - (entity.isCrouching() ? .125 : 0), position.z - eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(180 - Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot)));
            SveWeaponEffects.trail(pose, buffers, sample.asset, sample.clip, sample.time,
                    at -> SveWeaponRig.body(sample.asset, sample.actor.poseAt(at), attackWeight(sample.clip, at), sample.twoHands, slim(entity),
                            entity.getMainArm() == HumanoidArm.LEFT, entity.isCrouching()).item());
            pose.popPose();
        }
    }

    private static double now(float partial) {
        var current = Minecraft.getInstance().level;
        return current == null ? 0 : (current.getGameTime() + partial) * 50d;
    }

    static final class Actor {
        final SveWeaponAssets.Asset asset;
        final UUID owner;
        final double equipped;
        BladeMotion.Clip clip;
        BladeMotion.Pose from;
        double lastStart = -1e9, frozen, freezeAt = -1, freezeDuration;
        long lastSwing = -100, skillTick = -1, lastImpactSound = -1;
        String skillId = "";
        int combo = -1, stopped;
        boolean skill;
        float block, previousBlock;

        Actor(SveWeaponAssets.Asset asset, UUID owner, double now) { this.asset = asset;this.owner = owner;equipped = now; }

        void begin(BladeMotion.Clip next, double now, boolean skill) {
            from = pose(now);clip = next;lastStart = now;this.skill = skill;
            frozen = 0;freezeAt = -1;stopped = 0;
        }

        float time(double now) {
            return (float) Math.max(0, now - lastStart - frozen
                    - (freezeAt < 0 ? 0 : Math.clamp(now - freezeAt, 0, freezeDuration)));
        }

        boolean skillBusy(double now) { return skill && clip != null && time(now) < clip.length() - 80; }

        BladeMotion.Pose pose(double now) {
            return poseAt(time(now));
        }

        BladeMotion.Pose poseAt(float time) {
            if (clip == null || time >= clip.length()) return asset.motion().rest;
            BladeMotion.Pose value = clip.sample(time);
            return from == null ? value : from.lerp(value, SveWeaponRig.smooth(time / asset.motion().blendMs));
        }

        void confirm(double now, MeleeImpactPayload payload) {
            // Delayed starfalls may arrive during a completely different attack.
            String expected = switch (payload.kind()) {
                case GALAXY_JUDGEMENT -> "galaxy_judgement";
                case GALAXY_RIFT -> "startrail_rift";
                case GALAXY_STAB -> "galaxy_dagger_starstab";
                case GALAXY_LEAP -> "galaxy_dagger_starleap";
                default -> null;
            };
            confirm(now, expected, payload.critical());
        }

        void confirm(double now, String expected, boolean critical) {
            if (clip == null || (expected == null ? skill : !skill || !clip.name().equals(expected))) return;
            float time = time(now), contact = clip.contact();
            int index = 0;
            if (!clip.strikes().isEmpty()) {
                float gap = Float.POSITIVE_INFINITY;
                for (int i = 0; i < clip.strikes().size(); i++) {
                    float distance = Math.abs(clip.strikes().get(i).contact() - time);
                    if (distance < gap) { gap = distance;index = i;contact = clip.strikes().get(i).contact(); }
                }
            }
            if ((stopped & 1 << index) != 0 || time > clip.cutEnd() + 150) return;
            stopped |= 1 << index;
            if (freezeAt >= 0) frozen += Math.clamp(now - freezeAt, 0, freezeDuration);
            freezeAt = now + Math.max(0, contact - time);
            freezeDuration = Math.min(80, clip.strikes().isEmpty()
                    ? (critical ? clip.critHitStop() : clip.hitStop())
                    : clip.strikes().get(index).hitStop());
        }
    }
}
