package com.stardew.craft.sve.animal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stardew.craft.client.model.nativebb.BlockbenchDecoder;
import com.stardew.craft.client.model.nativebb.BlockbenchPlayback;
import com.stardew.craft.client.npcnative.NativeNpcModel;
import com.stardew.craft.client.npcnative.NativeNpcPose;
import com.stardew.craft.model.ModelAnimation;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.imageio.ImageIO;

/** Exercise the runtime's decoder as well as timing, rig ownership, and exact loop seams. */
final class SveAnimalMotionTest {
    private static final Path ROOT = Path.of("src/main/resources/assets/stardewcraftsve");
    private static final Set<String> LOOP = Set.of("walk", "follow", "idle", "sleep", "float", "swim");

    private SveAnimalMotionTest() {}

    static void verify() throws IOException {
        for (String variant : List.of("goose", "baby_goose", "camel", "baby_camel")) {
            verifyRig(variant);
        }
        for (boolean camel : List.of(false, true)) {
            var motion = new SveAnimalMotion();
            motion.move(100, 0, camel, false);
            check(motion.sample(camel, 75, 0, 0, 0, -1, -1).clip().equals("idle"), "initial pose");
            motion.move(100.052, 0, camel, false);
            check(motion.sample(camel, 75, 1, .5F, 0, -1, -1).clip().equals("walk"), "walk");
            motion.move(100.16, 0, camel, false);
            check(motion.sample(camel, 75, 2, .5F, 0, -1, -1).clip().equals("follow"), "hurry");
            motion.move(105, 0, camel, false);
            check(motion.sample(camel, 75, 3, .5F, 0, -1, -1).clip().equals("idle"), "teleport");
            check(motion.sample(camel, 75, 5, 0, 0, 1, -1).clip().equals("eat"), "first bite");
            check(!motion.sample(camel, 75, 21, 0, 0, 1, -1).clip().equals("eat"), "no stuck bites");
            check(motion.sample(camel, 75, 22, 0, 0, -1, 22).clip().equals("pet"), "pet");
            check(motion.sample(camel, 75, 22, 0, 23, -1, 22).clip().equals("settle"), "sleep wins");
            check(motion.sample(camel, 75, 55, 0, 23, -1, -1).clip().equals("sleep"), "asleep");
            check(motion.sample(camel, 75, 0, 0, SveAnimalMotion.ASLEEP_ON_LOAD, -1, -1).clip().equals("sleep"),
                    "reloaded after bedtime");
            check(motion.sample(camel, 75, 56, 0, -57, -1, -1).clip().equals("wake"), "waking");
            check(!motion.sample(camel, 75, 84, 0, -57, -1, -1).clip().equals("wake"), "awake");
        }
        check(SveAnimalMotion.heartFrame(4) == 20 && SveAnimalMotion.heartFrame(23) == 23
                && SveAnimalMotion.heartFrame(27) == 0 && SveAnimalMotion.heartFrame(28) == -1, "heart timing");
        var audio = json("sounds.json");
        for (String voice : List.of("goose", "gosling", "camel", "camel_calf")) {
            var entry = audio.getAsJsonObject("entity." + voice + ".call");
            for (String locale : List.of("en_us", "zh_cn")) {
                check(json("lang/" + locale + ".json").has(entry.get("subtitle").getAsString()), "subtitle " + voice);
            }
            for (var sound : entry.getAsJsonArray("sounds")) {
                if (sound.isJsonObject()) {
                    check(sound.getAsJsonObject().get("type").getAsString().equals("event"), "camel sound alias");
                } else {
                    var file = ROOT.resolve("sounds/" + sound.getAsString().split(":")[1] + ".ogg");
                    check(Files.size(file) > 512, "voice missing " + file);
                }
            }
        }
    }

    private static void verifyRig(String variant) throws IOException {
        String path = "entity/animal/" + variant + "_entity";
        var geometry = json("geo/" + path + ".geo.json");
        var file = json("animations/" + path + ".animation.json");
        var model = BlockbenchDecoder.decode(geometry, file);
        var atlas = ImageIO.read(ROOT.resolve("textures/" + path + ".png").toFile());
        var description = geometry.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                .getAsJsonObject("description");
        check(atlas.getWidth() == description.get("texture_width").getAsInt()
                && atlas.getHeight() == description.get("texture_height").getAsInt(), "atlas dimensions " + variant);
        for (var face : model.quads()) {
            float u = 0, v = 0;
            for (var vertex : face.vertices()) {
                check(vertex[3] >= 0 && vertex[3] <= 1 && vertex[4] >= 0 && vertex[4] <= 1,
                        "out-of-bounds UV " + variant);
                u += vertex[3];
                v += vertex[4];
            }
            int px = (int) (atlas.getWidth() * u / face.vertices().length);
            int py = (int) (atlas.getHeight() * v / face.vertices().length);
            check((atlas.getRGB(px, py) >>> 24) != 0, "unpainted face " + variant + "/" + face.bone());
        }
        var playback = new BlockbenchPlayback(model);
        var clips = file.getAsJsonObject("animations");
        var expected = new HashSet<>(Set.of("walk", "follow", "idle", "pet", "eat", "look", "settle", "sleep", "wake"));
        if (variant.contains("goose")) expected.addAll(List.of("preen", "float", "swim", "enter_water", "leave_water"));
        else expected.add("shake");
        check(clips.keySet().equals(expected), "clips " + variant);
        var bones = new HashSet<String>();
        model.bones().forEach(bone -> bones.add(bone.name()));
        double now = 0;
        for (String name : clips.keySet()) {
            var clip = clips.getAsJsonObject(name);
            boolean loop = LOOP.contains(name);
            check(loop == (clip.has("loop") && clip.get("loop").getAsBoolean()), "loop flag " + name);
            var tracks = clip.getAsJsonObject("bones");
            check(bones.containsAll(tracks.keySet()), "unknown bone " + variant + " " + name);
            if (name.equals("eat")) check(tracks.has("jaw"), "missing chewing " + variant);
            if (name.equals("sleep")) check(tracks.has("eyes"), "open eyes " + variant);
            double length = clip.get("animation_length").getAsDouble();
            if (loop) {
                for (String part : tracks.keySet()) {
                    for (var channel : tracks.getAsJsonObject(part).entrySet()) {
                        var keys = channel.getValue().getAsJsonObject();
                        check(keys.get("0.0").equals(keys.get(Double.toString(length))), "seam " + name + "/" + part);
                    }
                }
            }
            for (int frame = 0; frame <= 32; frame++) {
                var sample = playback.sample(ModelAnimation.at(name, frame * length / 32), now, 2);
                for (var matrix : sample.matrices()) check(matrix.isFinite(), "matrix " + variant + " " + name);
                now += .05;
            }
            if (Set.of("walk", "follow", "eat", "settle", "wake", "sleep").contains(name)) {
                verifyContact(model, variant, name, length);
            }
        }
    }

    /** Measure the decoded vertices in Bedrock pixels. A tucked goose rests on its belly. */
    private static void verifyContact(NativeNpcModel model, String variant, String clip, double duration) {
        var pose = new NativeNpcPose(model);
        int count = (int) Math.round(duration * 40);
        for (int frame = 0; frame <= count; frame++) {
            pose.reset();
            pose.applyAt(clip, frame / 40.0);
            var matrices = pose.matrices();
            float contact = Float.POSITIVE_INFINITY, mouth = Float.POSITIVE_INFINITY;
            for (var face : model.quads()) {
                String bone = model.bones().get(face.bone()).name();
                var m = matrices[face.bone()];
                for (var p : face.vertices()) {
                    float y = m.m01() * p[0] + m.m11() * p[1] + m.m21() * p[2] + m.m31();
                    if (bone.equals("head") || bone.equals("jaw")) mouth = Math.min(mouth, y);
                    else contact = Math.min(contact, y);
                }
            }
            String label = variant + "/" + clip + " at " + frame + "/" + count;
            check(Math.abs(contact) < .45, "contact " + label + " = " + contact);
            check(mouth > -.25, "mouth below ground " + label + " = " + mouth);
            if (clip.equals("eat") && frame == 8) check(mouth < .55, "grass out of reach " + label + " = " + mouth);
        }
    }

    private static JsonObject json(String relative) throws IOException {
        return JsonParser.parseString(Files.readString(ROOT.resolve(relative))).getAsJsonObject();
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
