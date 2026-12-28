package com.stardew.craft.sve;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Exercise both native SC fish meshes and Java block models, without booting the client. */
final class SveFieldModelRegressionTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/stardewcraftsve");

    static void run() throws IOException {
        var fish = Set.copyOf(SveFishData.SVE_FISH);
        check(paths("pond_fish", "", ".json").equals(fish), "Fish model set differs from the fishing catalog");
        check(paths("textures/entity/pond_fish", "", ".png").equals(fish), "Fish atlas set differs from the fishing catalog");
        var anchors = json("fishing_native/catch_anchors.json");
        check(fish.containsAll(anchors.keySet()), "Unknown fish in catch anchors");
        var star = anchors.getAsJsonObject("starfish");
        check(star.get("faceOut").getAsBoolean() && star.get("upright").getAsBoolean()
                && star.get("z").getAsDouble() > .4, "Starfish should hang face-out from the tip of a ray");
        check(SveFishData.aquariumMovement("pear").isEmpty(), "A non-fish was classified as a swimmer");
        for (var name : fish) verifyFish(name, anchors.getAsJsonObject(name));

        var forage = paths("blockstates", "forage_", ".json");
        check(forage.size() == 22 && forage.equals(paths("models/block/forage", "", ".json")),
                "Check forage model coverage against blockstates");
        var missing = new java.util.TreeSet<String>();
        for (var name : forage) {
            var model = json("models/block/forage/" + name + ".json");
            if (model.has("elements") && model.has("stardewcraft:collision")) verifyForage(name, model);
            else missing.add(name);
        }
        check(missing.isEmpty(), "Missing 3D forage mesh or selection profile: " + missing);
        System.out.println("Validated " + fish.size() + " fish meshes and " + forage.size() + " forage models");
    }

    private static void verifyFish(String name, JsonObject anchor) throws IOException {
        var mesh = json("pond_fish/" + name + ".json");
        String texture = "textures/entity/pond_fish/" + name + ".png";
        check(mesh.get("version").getAsInt() == 1 && mesh.get("texture").getAsString().equals("stardewcraftsve:" + texture),
                name + ": wrong mesh version or texture");
        var image = ImageIO.read(ASSETS.resolve(texture).toFile());
        check(image.getWidth() == mesh.get("textureWidth").getAsInt() && image.getHeight() == mesh.get("textureHeight").getAsInt(),
                name + ": atlas size");
        String expected = switch (SveFishData.aquariumMovement(name)) {
            case "static" -> "still";
            case "crawl", "front_crawl", "ground" -> "bottom";
            case "fish", "float", "eel" -> "swim";
            default -> throw new AssertionError(name + ": missing aquarium movement");
        };
        check(expected.equals(mesh.get("locomotion").getAsString()), name + ": aquarium/pond mismatch");
        var bones = mesh.getAsJsonArray("bones");
        var quads = mesh.getAsJsonArray("quads");
        check(bones.size() > 0 && quads.size() > 6, name + ": incomplete mesh");
        for (int index = 0; index < bones.size(); index++) {
            int parent = bones.get(index).getAsJsonObject().get("parent").getAsInt();
            check(parent >= -1 && parent < index, name + ": bone order");
        }
        boolean attached = false;
        for (var element : quads) {
            var quad = element.getAsJsonObject();
            if (anchor != null && quad.get("sourcePart").equals(anchor.get("surface"))) attached = true;
            int bone = quad.get("bone").getAsInt();
            var vertices = quad.getAsJsonArray("vertices");
            check(bone >= 0 && bone < bones.size() && vertices.size() == 4, name + ": invalid quad");
            double length = 0;
            for (var n : quad.getAsJsonArray("normal")) length += n.getAsDouble() * n.getAsDouble();
            check(Math.abs(length - 1) < .001, name + ": invalid normal");
            for (var v : vertices) {
                var row = v.getAsJsonArray();
                check(row.size() == 5, name + ": expected xyzuv");
                for (int i = 0; i < row.size(); i++) {
                    double value = row.get(i).getAsDouble();
                    check(Double.isFinite(value) && (i < 3 || (value >= 0 && value <= 1)), name + ": invalid vertex or UV");
                }
            }
        }
        if (anchor != null) {
            check(attached, name + ": catch surface no longer exists");
            for (String axis : List.of("x", "y", "z")) {
                check(Math.abs(anchor.get(axis).getAsDouble()) <= .5, name + ": catch point outside model");
            }
        }
    }

    private static void verifyForage(String name, JsonObject model) throws IOException {
        String path = "block/forage/" + name;
        var variant = json("blockstates/forage_" + name + ".json").getAsJsonObject("variants").getAsJsonObject("");
        check(variant.get("model").getAsString().equals("stardewcraftsve:" + path), name + ": wrong variant");
        check(model.getAsJsonArray("elements").size() > 1 && model.has("render_type") && "minecraft:cutout".equals(model.get("render_type").getAsString()),
                name + ": missing 3D forage or cutout");
        var collision = model.getAsJsonObject("stardewcraft:collision");
        check("custom".equals(collision.get("mode").getAsString()) && "aabb".equals(collision.get("policy").getAsString())
                && collision.getAsJsonArray("boxes").size() == 1, name + ": expected a single selection box");
        var bounds = collision.getAsJsonArray("boxes").get(0).getAsJsonObject();
        for (int axis = 0; axis < 3; axis++) {
            double min = bounds.getAsJsonArray("from").get(axis).getAsDouble();
            double max = bounds.getAsJsonArray("to").get(axis).getAsDouble();
            check(min >= -16 && min < max && max <= 32, name + ": invalid selection box");
        }
        for (String key : List.of("skin", "particle")) {
            String texture = path + (key.equals("particle") ? "_particle" : "");
            check(model.getAsJsonObject("textures").get(key).getAsString().equals("stardewcraftsve:" + texture)
                    && Files.isRegularFile(ASSETS.resolve("textures/" + texture + ".png")), name + ": unresolved " + key);
        }
    }

    private static Set<String> paths(String directory, String prefix, String suffix) throws IOException {
        try (var files = Files.list(ASSETS.resolve(directory))) {
            return files.map(p -> p.getFileName().toString())
                    .filter(f -> f.startsWith(prefix) && f.endsWith(suffix))
                    .map(f -> f.substring(prefix.length(), f.length() - suffix.length())).collect(Collectors.toSet());
        }
    }

    private static JsonObject json(String file) throws IOException {
        return JsonParser.parseString(Files.readString(ASSETS.resolve(file))).getAsJsonObject();
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
