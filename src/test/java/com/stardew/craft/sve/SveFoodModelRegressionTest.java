package com.stardew.craft.sve;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Only finished dishes get their own blocks. Ordinary keg drinks reuse SC's wine/juice bottle. */
final class SveFoodModelRegressionTest {
    private static final Path ROOT = Path.of("src/main/resources/assets/stardewcraftsve");
    private static final List<String> FACING = List.of("north", "east", "south", "west");

    static void run() throws IOException {
        Set<String> expected = new HashSet<>(SveItemCatalog.COOKING);
        expected.addAll(List.of("grampleton_orange_chicken", "seed_cookie", "void_mayo_sandwich",
                "blue_moon_wine", "aged_blue_moon_wine"));
        var drinks = SveKegData.all().stream().map(SveKegData.Product::outputPath).collect(Collectors.toSet());
        check(java.util.Collections.disjoint(expected, drinks), "A beverage shadows a dedicated model");
        expected.addAll(drinks);
        check(Set.copyOf(SveItemCatalog.PLACED_FOOD).equals(expected), "Prepared food list changed");
        try (var states = Files.list(ROOT.resolve("blockstates"))) {
            var actual = states.map(p -> p.getFileName().toString()).filter(n -> n.startsWith("placed_food_"))
                    .collect(Collectors.toSet());
            check(actual.equals(expected.stream().map(k -> "placed_food_" + k + ".json").collect(Collectors.toSet())),
                    "Stale or missing placed food blockstates");
        }
        for (var name : expected) serving(name, drinks.contains(name));
        System.out.println("SVE placed food model checks passed: " + expected.size() + " servings");
    }

    private static void serving(String name, boolean bottle) throws IOException {
        String path = "block/cooking/" + name;
        String key = "stardewcraftsve:" + path;
        if (bottle) key = "stardewcraft:block/artisan/" + (name.endsWith("_wine") ? "wine" : "juice");
        var variants = json("blockstates/placed_food_" + name + ".json").getAsJsonObject("variants");
        check(variants.size() == 4, name + " facings");
        for (int i = 0; i < 4; i++) {
            var v = variants.getAsJsonObject("facing=" + FACING.get(i));
            check(key.equals(v.get("model").getAsString()) && (v.has("y") ? v.get("y").getAsInt() : 0) == i * 90,
                    name + " wrong orientation for " + FACING.get(i));
        }
        if (bottle) return;
        var mesh = json("models/" + path + ".json");
        var textures = mesh.getAsJsonObject("textures");
        check(key.equals(textures.get("skin").getAsString())
                && (key + "_particle").equals(textures.get("particle").getAsString()), name + " textures");
        for (var suffix : List.of("", "_particle")) {
            int size = suffix.isEmpty() ? 64 : 16;
            var png = ImageIO.read(ROOT.resolve("textures/" + path + suffix + ".png").toFile());
            check(png != null && png.getWidth() == size && png.getHeight() == size, path + suffix + " dimensions");
        }
        var collision = mesh.getAsJsonObject("stardewcraft:collision");
        var boxes = collision.getAsJsonArray("boxes");
        check(boxes.size() == 1 && "aabb".equals(collision.get("policy").getAsString()), name + " outline");
        var box = boxes.get(0).getAsJsonObject();
        for (int i = 0; i < 3; i++) {
            double lo = box.getAsJsonArray("from").get(i).getAsDouble();
            double hi = box.getAsJsonArray("to").get(i).getAsDouble();
            check(0 <= lo && lo < hi && hi <= 16 && (i != 1 || lo == 0), name + " bounds");
        }
        var elements = mesh.getAsJsonArray("elements");
        check(elements.size() > 1, name + " missing serving geometry");
        for (var element : elements) {
            var faces = element.getAsJsonObject().getAsJsonObject("faces");
            check(faces.size() > 0, name + " empty element");
            for (var face : faces.entrySet()) {
                var quad = face.getValue().getAsJsonObject();
                check("#skin".equals(quad.get("texture").getAsString()), name + " face material");
                var uv = quad.getAsJsonArray("uv");
                for (int i = 0; i < 2; i++) {
                    float a = uv.get(i).getAsFloat(), b = uv.get(i + 2).getAsFloat();
                    check(a != b && Math.min(a, b) >= 0 && Math.max(a, b) <= 16, name + " invalid UV " + uv);
                }
            }
        }
    }

    private static JsonObject json(String file) throws IOException {
        return JsonParser.parseString(Files.readString(ROOT.resolve(file))).getAsJsonObject();
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}
