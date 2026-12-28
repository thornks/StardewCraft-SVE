package com.stardew.craft.sve.client.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stardew.craft.client.weapon.firstperson.BladeMotion;
import com.stardew.craft.client.weapon.firstperson.BladeRig;
import com.stardew.craft.item.weapon.WeaponRegistry;
import com.stardew.craft.sve.combat.SveWeaponSkills;
import com.stardew.craft.combat.skill.handler.HeavyHammerRules;
import com.stardew.craft.combat.skill.handler.GalaxyDaggerStarstabSkillHandler;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Headless checks for the exported Blockbench assets, motion and exact fist-to-grip alignment. */
public final class SveWeaponVisualTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/stardewcraftsve");
    private static int poses;

    public static void main(String[] args) throws Exception {
        check(SveWeaponAssets.IDS.size() == 6, "SVE weapon coverage");
        for (String id : SveWeaponAssets.IDS) {
            checkModel(id);
            JsonObject data = json(ASSETS.resolve("weapon_motion/" + id + ".json"));
            var asset = SveWeaponAssets.decode(id, data);
            checkTimings(asset);
            checkPlayback(asset);
            var clips = new ArrayList<>(asset.motion().clips);
            for (var raw : data.getAsJsonArray("skills")) clips.add(asset.motion().skill(raw.getAsJsonObject().get("name").getAsString()));
            for (var clip : clips) for (int i = 0; i <= 40; i++) {
                float time = clip.length() * i / 40;
                BladeMotion.Pose pose = clip.sample(time);
                check(BladeRig.item(asset.motion(), pose, asset.anchors()).isFinite(), id + " first person matrix");
                var rightItem = BladeRig.item(asset.motion(), pose, asset.anchors());
                for (var anchor : List.of(asset.anchors().grip(), asset.anchors().tip())) {
                    var rightPoint = BladeRig.point(rightItem, anchor);
                    var leftPoint = BladeRig.point(SveWeaponRig.leftItem(rightItem), anchor);
                    check(rightPoint.mul(-1, 1, 1).distance(leftPoint) < .0001, id + " mirrored diagonal anchor");
                }
                check(BladeRig.arm(asset.motion(), pose).isFinite(), id + " first person arm");
                for (boolean left : List.of(false, true)) for (boolean slim : List.of(false, true))
                    for (boolean crouch : List.of(false, true)) {
                        for (boolean twoHands : asset.twoHanded() ? List.of(true, false) : List.of(false)) {
                            for (float weight : new float[]{0, .25f, .5f, .75f, 1}) {
                                var frame = SveWeaponRig.body(asset, pose, weight, twoHands, slim, left, crouch);
                                check(frame.item().isFinite() && frame.arm().isFinite() && frame.supportArm().isFinite(), id + " body matrix");
                                Vector3f grip = frame.item().transformPosition(new Vector3f(asset.anchors().grip()));
                                check(grip.distance(frame.palm()) < .0001f, id + " weapon left the fist " + grip + "/" + frame.palm());
                                assertFist(frame.arm(), frame.shoulder(), frame.palm(), slim, left, id + " main fist");
                                if (twoHands) {
                                    assertFist(frame.supportArm(), frame.supportShoulder(), frame.supportPalm(), slim, !left, id + " support fist");
                                    check(Math.abs(frame.palm().distance(frame.supportPalm()) - .16) < .0001, id + " shaft grip spacing");
                                }
                                poses++;
                            }
                        }
                    }
            }
            if (id.startsWith("tempered_")) {
                var source = WeaponRegistry.get(id.substring(9));
                check(source != null, id + " skill source");
                for (var skill : List.of(source.getSkill1(), source.getSkill2())) {
                    check(asset.motion().skill(skill.getId()) != null, id + " missing inherited skill motion " + skill.getId());
                }
            } else {
                for (var spec : SveWeaponSkills.all()) if (spec.weapon().equals(id)) {
                    var skill = asset.motion().skill(spec.id().toString());
                    check(skill != null && skill.contact() == spec.contact() * 50
                            && skill.length() == spec.duration() * 50, id + " skill timing " + spec.path());
                }
            }
            JsonObject invalid = data.deepCopy();
            invalid.getAsJsonObject("presentation").add("tip", invalid.getAsJsonObject("presentation").get("grip"));
            reject(id, invalid, "zero-length grip");
            invalid = data.deepCopy();
            invalid.addProperty("blend_ms", 0);
            reject(id, invalid, "zero blend duration");
            invalid = data.deepCopy();
            invalid.getAsJsonArray("clips").get(0).getAsJsonObject().addProperty("contact", 5001);
            reject(id, invalid, "contact outside the clip");
        }
        System.out.println("SVE weapon visual regression suite passed: weapons=6, poses=" + poses);
    }

    private static void reject(String id, JsonObject data, String label) {
        try {
            SveWeaponAssets.decode(id, data);
            throw new AssertionError(id + " accepted " + label);
        } catch (IllegalArgumentException expected) {
            // Invalid snapshots cannot replace the last valid one.
        }
    }

    private static void checkPlayback(SveWeaponAssets.Asset asset) {
        var clip = asset.motion().clips.getFirst();
        var actor = new SveWeaponPresentation.Actor(asset, UUID.randomUUID(), 0);
        actor.begin(clip, 1_000, false);
        check(actor.stopped == 0 && actor.time(1_040) == 40, "swing does not stop without confirmed damage");
        actor.confirm(1_000 + clip.contact() - 20, (String) null, false);
        double freeze = actor.freezeAt;
        check(actor.time(freeze + clip.hitStop() / 2) == clip.contact(), "hold at the contact pose");
        actor.confirm(freeze + 5, (String) null, true);
        check(actor.freezeAt == freeze, "area hits do not extend the same contact hold");
        check(Math.abs(actor.time(freeze + clip.hitStop() + 10) - clip.contact() - 10) < .001,
                "playback resumes after hit stop");
        actor.begin(clip, 2_000, false);
        actor.confirm(2_050, "galaxy_judgement", true);
        check(actor.stopped == 0 && actor.time(2_050) == 50, "delayed skill cannot stop a new normal swing");
        actor.confirm(2_000 + clip.length() + 200, (String) null, false);
        check(actor.stopped == 0, "expired swing cannot be stopped");
        if ("hammer".equals(asset.kind())) {
            var skill = asset.motion().skill(HeavyHammerRules.QUAKE);
            actor.begin(skill, 3_000, true);
            actor.confirm(3_050, (String) null, true);
            actor.confirm(3_050, HeavyHammerRules.QUAKE + "_echo", false);
            check(actor.stopped == 0, "unrelated hammer contacts cannot stop a skill");
            actor.confirm(3_000 + skill.contact(), HeavyHammerRules.QUAKE, false);
            check(actor.stopped == 1 && actor.freezeDuration == skill.hitStop(), "confirmed hammer skill hold");
        }
        if ("dagger".equals(asset.kind())) {
            var skill = asset.motion().skill("galaxy_dagger_starstab");
            actor.begin(skill, 4_000, true);
            double stopped = 0;
            for (int i = 0; i < skill.strikes().size(); i++) {
                var strike = skill.strikes().get(i);
                double now = 4_000 + strike.contact() + stopped;
                actor.confirm(now, skill.name(), false);
                check(actor.stopped == (1 << (i + 1)) - 1, "each dagger strike confirms once");
                check(Math.abs(actor.time(now + strike.hitStop() / 2) - strike.contact()) < .001,
                        "independent dagger contact hold");
                stopped += strike.hitStop();
            }
        }
    }

    private static void checkTimings(SveWeaponAssets.Asset asset) {
        var motion = asset.motion();
        switch (asset.kind()) {
            case "hammer" -> {
                check(motion.skill(HeavyHammerRules.SWEEP).contact() == 5 * 50, "hammer sweep");
                check(motion.skill(HeavyHammerRules.QUAKE).contact() == HeavyHammerRules.quakeTick(0) * 50, "hammer quake");
            }
            case "dagger" -> {
                var strikes = motion.skill("galaxy_dagger_starstab").strikes();
                check(strikes.size() == GalaxyDaggerStarstabSkillHandler.STRIKE_COUNT, "dagger thrust count");
                for (int i = 1; i < strikes.size(); i++) {
                    check(strikes.get(i).contact() - strikes.get(i - 1).contact()
                            == GalaxyDaggerStarstabSkillHandler.STRIKE_INTERVAL_TICKS * 50, "dagger thrust cadence");
                }
            }
            case "shield" -> {
                var block = motion.skill("block");
                var pose = block.sample(block.length());
                var matrix = BladeRig.item(motion, pose, asset.anchors());
                var top = BladeRig.point(matrix, asset.anchors().tip());
                check(top.y < 0 && top.z < 0, "shield must leave sight above its rim");
            }
            case "greatsword" -> check(motion.comboResetMs > 2000, "greatsword combo must survive recovery");
        }
    }

    private static void assertFist(Matrix3f arm, Vector3f shoulder, Vector3f palm,
                                   boolean slim, boolean left, String label) {
        float center = (slim ? .5f : 1) * (left ? 1 : -1);
        Vector3f nativeFist = new Vector3f(center * SveWeaponRig.PIXEL, 8 * SveWeaponRig.PIXEL, 0);
        Vector3f actual = arm.transform(nativeFist).mul(-1, -1, 1).add(shoulder);
        check(actual.distance(palm) < .0002f, label + " detached " + actual + "/" + palm);
    }

    private static void checkModel(String id) throws Exception {
        JsonObject wrapper = json(ASSETS.resolve("models/item/" + id + ".json"));
        check(wrapper.get("loader").getAsString().equals("neoforge:separate_transforms"), id + " model dispatch");
        JsonObject gui = wrapper.getAsJsonObject("perspectives").getAsJsonObject("gui");
        check(gui.getAsJsonObject("textures").get("layer0").getAsString().equals("stardewcraftsve:item/weapon/" + id),
                id + " original inventory icon changed");
        JsonObject model = json(ASSETS.resolve("models/item/weapon_3d/" + id + ".json"));
        JsonArray elements = model.getAsJsonArray("elements");
        check(elements.size() >= 16 && elements.size() <= 64, id + " geometry budget");
        var texture = ImageIO.read(ASSETS.resolve("textures/item/weapon/" + id + ".png").toFile());
        check(texture != null && texture.getWidth() == 16 && texture.getHeight() == 16, id + " original palette");
        check(model.getAsJsonObject("textures").get("0").getAsString().equals("stardewcraftsve:item/weapon/" + id),
                id + " relief must use the inventory sprite");
        boolean[][] covered = new boolean[16][16];
        for (var raw : elements) {
            JsonObject cube = raw.getAsJsonObject();
            JsonArray from = cube.getAsJsonArray("from"), to = cube.getAsJsonArray("to");
            check(to.get(2).getAsDouble() - from.get(2).getAsDouble() <= 1.5, id + " thick extrusion");
            for (int x = from.get(0).getAsInt(); x < to.get(0).getAsInt(); x++) {
                for (int y = 16 - to.get(1).getAsInt(); y < 16 - from.get(1).getAsInt(); y++) {
                    check(!covered[y][x] && (texture.getRGB(x, y) >>> 24) != 0, id + " invalid pixel " + x + '/' + y);
                    covered[y][x] = true;
                }
            }
            for (int axis = 0; axis < 3; axis++) {
                double lo = from.get(axis).getAsDouble(), hi = to.get(axis).getAsDouble();
                check(lo >= -16 && hi <= 32 && hi > lo, id + " unsupported bounds " + cube.get("name"));
            }
            if (cube.has("rotation")) {
                double angle = cube.getAsJsonObject("rotation").get("angle").getAsDouble();
                check(List.of(-45d, -22.5d, 0d, 22.5d, 45d).contains(angle), id + " unsupported element rotation");
            }
            for (var face : cube.getAsJsonObject("faces").entrySet()) {
                JsonArray uv = face.getValue().getAsJsonObject().getAsJsonArray("uv");
                for (var coordinate : uv) check(coordinate.getAsDouble() >= 0 && coordinate.getAsDouble() <= 16, id + " UV outside atlas");
                int x = (int) ((uv.get(0).getAsDouble() + uv.get(2).getAsDouble()) * texture.getWidth() / 32);
                int y = (int) ((uv.get(1).getAsDouble() + uv.get(3).getAsDouble()) * texture.getHeight() / 32);
                check((texture.getRGB(x, y) >>> 24) != 0, id + " unpainted face " + cube.get("name") + "/" + face.getKey());
            }
        }
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            check(covered[y][x] == ((texture.getRGB(x, y) >>> 24) != 0), id + " incomplete silhouette " + x + '/' + y);
        }
    }

    private static JsonObject json(Path path) throws Exception { return JsonParser.parseString(Files.readString(path)).getAsJsonObject(); }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
