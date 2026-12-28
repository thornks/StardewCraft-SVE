package com.stardew.craft.sve;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stardew.craft.sve.tree.SveFruitTreeType;
import com.stardew.craft.sve.tree.wild.SveWildTreeType;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Cross-check exported meshes, atlas bounds and runtime clip names without a graphics context. */
public final class SveBlockModelRegressionTest {
    private static final Path ROOT = Path.of("src/main/resources/assets/stardewcraftsve");

    public static void main(String[] args) throws IOException {
        for (SveWildTreeType type : SveWildTreeType.values()) {
            String tree = type.id() + "_tree";
            String path = "block/tree/wild/" + tree;
            var clips = verifyModel(path, List.of("", "summer/", "fall/", "winter/"));
            for (String direction : List.of("north", "south", "east", "west")) {
                var clip = clips.getAsJsonObject("fall_" + direction);
                check(clip.getAsJsonObject("bones").has("falling_tree"), path + ": missing falling branch");
                check(Math.round(clip.get("animation_length").getAsFloat() * 20) == type.fallDurationTicks(),
                        path + ": duration does not match server ticks");
            }
            for (String axis : List.of("x", "z")) {
                var clip = clips.getAsJsonObject("shake_" + axis);
                var targets = clip.getAsJsonObject("bones");
                check(targets.has("falling_tree") && targets.size() > 1 && !targets.has("root"),
                        path + ": shake must move the trunk and boughs, not the root");
                check(Math.round(clip.get("animation_length").getAsFloat() * 20) == 16,
                        path + ": shake duration");
            }
            check(clips.getAsJsonObject("stump").getAsJsonObject("bones").has("falling_tree"),
                    path + ": missing stump clip");
            for (int stage = 0; stage < 4; stage++) verifySapling("block/tree/wild/" + type.id() + "_sapling_stage" + stage, true);
            verifyParticle(path + "_particle", path + "_particle");
        }
        for (SveFruitTreeType type : SveFruitTreeType.values()) {
            String prefix = "block/tree/fruit/" + type.id();
            verifyModel(prefix + "_tree", List.of("", "summer/", "fall/", "winter/"));
            verifyParticle(prefix + "_tree_particle", prefix + "_tree_particle");
            for (int stage = 0; stage < 4; stage++) {
                String path = prefix + "_sapling_stage" + stage;
                verifySapling(path + "_bottom", true);
                verifySapling(path + "_top", stage >= 2);
            }
        }
        verifyMachine(ButterChurnerBlockEntity.ID, "animation.butter_churner.working", "dasher");
        verifyMachine(YarnSpoolerBlockEntity.ID, "animation.winding_machine.working", "winding_drum", "thread_guides");
        SveFieldModelRegressionTest.run();
        SveFoodModelRegressionTest.run();
        System.out.println("SVE block model regression suite passed");
    }

    private static void verifyMachine(String id, String animation, String... movingParts) throws IOException {
        String path = "block/machine/" + id;
        var working = verifyModel(path, List.of("")).getAsJsonObject(animation);
        check(working.get("loop").getAsBoolean() && working.get("animation_length").getAsFloat() > 0, animation);
        for (String bone : movingParts) {
            check(working.getAsJsonObject("bones").has(bone), path + ": missing moving part " + bone);
        }
        verifyParticle("block/" + id + (id.equals(YarnSpoolerBlockEntity.ID) ? "_particle" : ""), path + "_particle");
    }

    private static JsonObject verifyModel(String path, List<String> seasons) throws IOException {
        var mesh = json("geo/" + path + ".geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        var desc = mesh.getAsJsonObject("description");
        int width = desc.get("texture_width").getAsInt(), height = desc.get("texture_height").getAsInt();
        for (String season : seasons) {
            String name = path.substring(0, path.lastIndexOf('/') + 1) + season + path.substring(path.lastIndexOf('/') + 1);
            var image = ImageIO.read(ROOT.resolve("textures/" + name + ".png").toFile());
            check(image.getWidth() == width && image.getHeight() == height, name + ": wrong texture dimensions");
        }
        Set<String> bones = new HashSet<>();
        for (var element : mesh.getAsJsonArray("bones")) {
            var bone = element.getAsJsonObject();
            check(bones.add(bone.get("name").getAsString()), path + ": duplicate bone");
            if (!bone.has("cubes")) continue;
            for (var box : bone.getAsJsonArray("cubes")) {
                var faces = box.getAsJsonObject().getAsJsonObject("uv");
                for (var face : faces.entrySet()) {
                    var uv = face.getValue().getAsJsonObject();
                    for (int i = 0; i < 2; i++) {
                        float start = uv.getAsJsonArray("uv").get(i).getAsFloat();
                        float end = start + uv.getAsJsonArray("uv_size").get(i).getAsFloat();
                        check(start != end && Math.min(start, end) >= 0 && Math.max(start, end) <= (i == 0 ? width : height),
                                path + ": invalid UV " + uv);
                    }
                }
            }
        }
        for (var element : mesh.getAsJsonArray("bones")) {
            var parent = element.getAsJsonObject().get("parent");
            check(parent == null || bones.contains(parent.getAsString()), path + ": missing parent " + parent);
        }
        if (path.startsWith("block/tree/fruit/")) {
            check(bones.contains("fruit"), path + ": missing fruit group");
            Set<String> clusters = new HashSet<>();
            for (var element : mesh.getAsJsonArray("bones")) {
                var bone = element.getAsJsonObject();
                if (bone.has("parent") && "fruit".equals(bone.get("parent").getAsString())) {
                    clusters.add(bone.get("name").getAsString());
                }
            }
            for (int i = 1; i <= 9; i++) check(clusters.contains("fruit" + i), path + ": missing cluster " + i);
            return new JsonObject();
        }
        var clips = json("animations/" + path + ".animation.json").getAsJsonObject("animations");
        for (var clip : clips.entrySet()) {
            var targets = clip.getValue().getAsJsonObject().getAsJsonObject("bones");
            check(bones.containsAll(targets.keySet()), path + ": unresolved bones in " + clip.getKey());
        }
        return clips;
    }

    private static void verifySapling(String path, boolean required) throws IOException {
        var model = json("models/" + path + ".json");
        check(model.has("elements") && (!required || model.getAsJsonArray("elements").size() > 1), path + ": no 3D model");
        for (var element : model.getAsJsonArray("elements")) {
            var box = element.getAsJsonObject();
            for (int i = 0; i < 3; i++) {
                double lo = box.getAsJsonArray("from").get(i).getAsDouble();
                double hi = box.getAsJsonArray("to").get(i).getAsDouble();
                check(lo >= -16 && lo < hi && hi <= 32, path + ": degenerate or out-of-range element");
            }
            if (box.has("rotation")) {
                double angle = box.getAsJsonObject("rotation").get("angle").getAsDouble();
                check(angle % 22.5 == 0 && Math.abs(angle) <= 45, path + ": unsupported Java rotation");
            }
        }
        for (var texture : model.getAsJsonObject("textures").entrySet()) {
            String name = texture.getValue().getAsString();
            check(Files.isRegularFile(ROOT.resolve("textures/" + name.substring(name.indexOf(':') + 1) + ".png")),
                    path + ": unresolved texture " + name);
        }
    }

    private static void verifyParticle(String blockModel, String expected) throws IOException {
        var model = json("models/" + blockModel + ".json");
        check(("stardewcraftsve:" + expected).equals(model.getAsJsonObject("textures").get("particle").getAsString()),
                blockModel + ": wrong particle texture");
        check(Files.isRegularFile(ROOT.resolve("textures/" + expected + ".png")), expected);
    }

    private static JsonObject json(String path) throws IOException {
        return JsonParser.parseString(Files.readString(ROOT.resolve(path))).getAsJsonObject();
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
