package com.stardew.craft.sve;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Locks in the StardewCraft compatibility fixes that were found by running a
 * dedicated server rather than by compilation alone.
 *
 * <p>Three failure modes are covered:
 * <ol>
 *   <li>A duplicate NPC logical ID makes StardewCraft reject the whole NPC snapshot,
 *       which removes every NPC in game. SVE must therefore never ship a file whose
 *       logical ID collides with a bundled host document.</li>
 *   <li>A complete shop file override silently drops host entries added in a later
 *       version. Every {@code stardewcraft:shops/*.json} override must be a superset
 *       of the active dependency, including prices, duplicate entries and conditions.</li>
 *   <li>Gift tastes that name an item under the wrong namespace are silently
 *       filtered out, so the preference never applies.</li>
 * </ol>
 */
public final class SveHostCompatibilityRegressionTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path SVE_DATA = RESOURCES.resolve("data/stardewcraft");
    private static final Path SVE_NS_DATA = RESOURCES.resolve("data/stardewcraftsve");
    private static final String HOST_NPC = "data/stardewcraft/npc/";

    private SveHostCompatibilityRegressionTest() {
    }

    public static void main(String[] args) throws IOException {
        Set<String> registered = SveTestContentResources.registeredItems();
        // The addon shadows host resources on the test classpath. Open the pinned JAR directly.
        try (ZipFile host = new ZipFile(System.getProperty("sve.test.hostJar"))) {
            verifyNoDuplicateNpcLogicalIds(host);
            verifyShopOverridesKeepHostEntries(host);
            verifyTasteNamespaces(registered, loadHostItems(host));
            verifyNoHostLanguageOverrides(host);
        }
        verifyArchiveTasteIndex();
        verifySveOwnsItsDebugKey();
        verifyAddonAnimalsUsePublicRegistries();
        System.out.println("SVE host compatibility regression suite passed: npc ids, shop overrides, taste namespaces, animal registries");
    }

    /** Bulk display lookups must agree with NpcGiftRules.containsTaste without affecting actual gifts. */
    private static void verifyArchiveTasteIndex() {
        JsonObject table = JsonParser.parseString("""
                {"loved":["StardewCraftSVE:PeAr","stardewcraft:pear",123,true,null,{},[]],
                 "liked":["stardewcraftsve:apple"],"neutral":[],"bad":false}
                """).getAsJsonObject();
        String pear = "stardewcraftsve:pear";
        Runnable check = () -> {
            for (String name : List.of("loved", "liked", "neutral", "hated", "bad")) {
                for (String id : List.of(pear, "stardewcraft:pear", "PEAR", "stardewcraftsve:apple", "123", "true", "")) {
                    boolean expected = false;
                    if (table.has(name) && table.get(name).isJsonArray()) {
                        for (JsonElement value : table.getAsJsonArray(name)) {
                            if (value.isJsonPrimitive() && id.equals(value.getAsString().toLowerCase(java.util.Locale.ROOT))) {
                                expected = true;
                            }
                        }
                    }
                    if (!Boolean.valueOf(expected).equals(SveArchiveTasteIndex.contains(table, name, id))) {
                        throw new AssertionError("Archive taste mismatch: " + name + " / " + id);
                    }
                }
            }
        };
        if (SveArchiveTasteIndex.contains(table, "loved", pear) != null) throw new AssertionError("Gift path intercepted");
        SveArchiveTasteIndex.duringBuild(() -> {
            check.run();
            try {
                SveArchiveTasteIndex.duringBuild(() -> { throw new IllegalStateException("aborted"); });
                throw new AssertionError("Build failure swallowed");
            } catch (IllegalStateException expected) {
                check.run();
            }
            return null;
        });
        if (SveArchiveTasteIndex.contains(table, "loved", pear) != null) throw new AssertionError("Leaked archive index");
        table.getAsJsonArray("loved").remove(0);
        SveArchiveTasteIndex.duringBuild(() -> {
            check.run();
            return null;
        });
    }

    /** No SVE document may reuse a logical ID that the host already defines. */
    private static void verifyNoDuplicateNpcLogicalIds(ZipFile host) throws IOException {
        Set<String> hostIds = new LinkedHashSet<>();
        for (var entry : host.stream().filter(e -> e.getName().startsWith(HOST_NPC))
                .filter(e -> e.getName().endsWith(".json")).toList()) {
            String[] parts = entry.getName().substring(HOST_NPC.length()).split("/");
            if (parts.length != 2 || !Set.of("tastes", "dialogue", "events").contains(parts[0])) continue;
            JsonObject doc = read(host, entry.getName());
            hostIds.add(parts[0] + "/" + logicalId(doc, parts[1]));
        }
        Set<String> logicalIds = new LinkedHashSet<>();
        try (Stream<Path> paths = Files.walk(SVE_DATA.resolve("npc"))) {
            for (Path file : paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".json")).toList()) {
                JsonElement element = JsonParser.parseString(Files.readString(file));
                if (!element.isJsonObject()) continue;
                JsonObject root = element.getAsJsonObject();
                String id = logicalId(root, file.getFileName().toString());
                String family = file.getParent().getFileName().toString();
                String token = family + "/" + id;
                if (!logicalIds.add(token)) {
                    throw new AssertionError("Duplicate NPC logical ID across SVE files: " + token);
                }
                if (hostIds.contains(token)) {
                    throw new AssertionError("SVE data collides with a host NPC document: "
                            + family + "/" + id + " (" + file + ")");
                }
            }
        }
    }

    private static String logicalId(JsonObject root, String name) {
        for (String key : List.of("npc_id", "event_id")) {
            if (root.has(key) && root.get(key).isJsonPrimitive() && !root.get(key).getAsString().isBlank()) {
                return root.get(key).getAsString();
            }
        }
        return name.substring(0, name.length() - ".json".length());
    }

    private static JsonObject read(ZipFile host, String name) throws IOException {
        ZipEntry entry = host.getEntry(name);
        if (entry == null) throw new AssertionError("Missing resource in StardewCraft: " + name);
        try (var reader = new InputStreamReader(host.getInputStream(entry), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static void verifyShopOverridesKeepHostEntries(ZipFile host) throws IOException {
        try (var paths = Files.list(SVE_DATA.resolve("shops"))) {
            for (Path override : paths.filter(p -> p.toString().endsWith(".json")).toList()) {
                JsonObject expected = read(host, "data/stardewcraft/shops/" + override.getFileName());
                JsonObject actual = JsonParser.parseString(Files.readString(override)).getAsJsonObject();
                JsonArray hostRows = expected.remove("entries").getAsJsonArray();
                JsonArray rows = actual.remove("entries").getAsJsonArray();
                if (!expected.equals(actual)) throw new AssertionError("Host shop metadata changed: " + override);
                int next = 0;
                for (JsonElement row : rows) {
                    if (next < hostRows.size() && hostRows.get(next).equals(row)) {
                        next++;
                        continue;
                    }
                    String item = row.getAsJsonObject().get("item").getAsString();
                    if (!item.startsWith("stardewcraftsve:") && !item.startsWith("recipe:stardewcraftsve:")
                            && !(override.endsWith("desert_trade.json") && item.equals("stardewcraft:mine_ladder"))) {
                        throw new AssertionError("Unexpected or modified host row in " + override + ": " + row);
                    }
                }
                if (next != hostRows.size()) {
                    throw new AssertionError("Missing host row in " + override + ": " + hostRows.get(next));
                }
            }
        }
    }

    /**
     * Gift tastes must reference items under the namespace that actually registers
     * them; the host silently drops unknown IDs, so a wrong namespace is a silent
     * loss of the preference rather than an error.
     */
    private static void verifyTasteNamespaces(Set<String> registered, Set<String> hostItems) throws IOException {
        Path tastes = SVE_DATA.resolve("npc/tastes");
        if (!Files.isDirectory(tastes)) return;
        try (Stream<Path> paths = Files.list(tastes)) {
            for (Path file : paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".json")).toList()) {
                JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                for (String category : List.of("loved", "liked", "neutral", "disliked", "hated")) {
                    if (!root.has(category) || !root.get(category).isJsonArray()) continue;
                    for (JsonElement element : root.getAsJsonArray(category)) {
                        if (!element.isJsonPrimitive()) continue;
                        String item = element.getAsString();
                        int separator = item.indexOf(':');
                        if (separator < 0) continue;
                        String namespace = item.substring(0, separator);
                        String path = item.substring(separator + 1);
                        if (namespace.equals(StardewcraftsveMod.MODID)) {
                            if (!registered.contains(item)) {
                                throw new AssertionError("Taste entry " + file.getFileName()
                                        + " references unregistered item " + item);
                            }
                            continue;
                        }
                        if (namespace.equals("stardewcraft") && !hostItems.contains(path)) {
                            throw new AssertionError("Taste entry " + file.getFileName()
                                    + " references " + item + " which is not a host item."
                                    + " SVE-owned items must use the stardewcraftsve namespace,"
                                    + " otherwise the host silently drops the preference.");
                        }
                    }
                }
            }
        }
    }

    /**
     * SVE must not ship language keys that the host already defines in the same
     * namespace. Minecraft merges language files across packs, so an override
     * silently replaces the host text - and can strip dialogue choice markup.
     */
    private static void verifyNoHostLanguageOverrides(ZipFile host) throws IOException {
        Path langDir = RESOURCES.resolve("assets/stardewcraft/lang");
        if (!Files.isDirectory(langDir)) return;
        try (Stream<Path> paths = Files.list(langDir)) {
            for (Path file : paths.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".json")).toList()) {
                JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                Set<String> hostKeys = read(host, "assets/stardewcraft/lang/" + file.getFileName()).keySet();
                for (String key : root.keySet()) {
                    if (hostKeys.contains(key)) {
                        throw new AssertionError("Language override in " + file.getFileName()
                                + " shadows host key " + key
                                + "; SVE resources must use the stardewcraftsve namespace.");
                    }
                }
            }
        }
    }
    /**
     * The host's advance-nearby debug bindings are registered only outside
     * production, so a released build has no key at all. SVE must therefore own
     * its binding rather than relying on the host's.
     */
    private static void verifySveOwnsItsDebugKey() throws IOException {
        Path keybinds = Path.of(
                "src/main/java/com/stardew/craft/sve/client/SveDebugKeybinds.java");
        if (!Files.isRegularFile(keybinds)) {
            throw new AssertionError("Missing SVE debug keybind: " + keybinds);
        }
        String source = Files.readString(keybinds);
        for (String required : List.of(
                "RegisterKeyMappingsEvent",
                "ClientTickEvent",
                "GrowCropsPayload",
                "GrowTreesPayload",
                "AdvanceUtilitiesPayload")) {
            if (!source.contains(required)) {
                throw new AssertionError("SVE debug keybind is missing " + required);
            }
        }
        String clientEvents = Files.readString(Path.of(
                "src/main/java/com/stardew/craft/sve/SveClientEvents.java"));
        if (!clientEvents.contains("SveDebugKeybinds::onRegisterKeyMappings")
                || !clientEvents.contains("SveDebugKeybinds::onClientTick")) {
            throw new AssertionError(
                    "SveClientEvents does not wire the SVE debug keybind, so the"
                            + " key would never be registered or polled.");
        }
    }
    /** Item/block IDs shipped by the pinned host version, from its language file. */
    private static Set<String> loadHostItems(ZipFile host) throws IOException {
        Set<String> items = new LinkedHashSet<>();
        for (String key : read(host, "assets/stardewcraft/lang/en_us.json").keySet()) {
            for (String prefix : List.of("item.stardewcraft.", "block.stardewcraft.")) {
                if (key.startsWith(prefix)) items.add(key.substring(prefix.length()));
            }
        }
        return items;
    }


    /**
     * StardewCraft 0.6 replaced AnimalShopService's legacy SHOP_RULES map with
     * cooperating public registries. Registering only the legacy map keeps the
     * shop list working but leaves the species unknown to the rewritten livestock
     * runtime, which is exactly why goose eggs stopped incubating. Every SVE
     * animal must be present in the new registries, and the mod entrypoint must
     * actually invoke the bridge.
     */
    private static void verifyAddonAnimalsUsePublicRegistries() throws IOException {
        Path registrations = Path.of(
                "src/main/java/com/stardew/craft/sve/animal/SveAnimalRegistrations.java");
        if (!Files.isRegularFile(registrations)) {
            throw new AssertionError("Missing SVE animal registry bridge: " + registrations);
        }
        String source = Files.readString(registrations);
        for (String required : List.of(
                "StardewAnimalTypes.register",
                "StardewAnimalShopEntries.register",
                "StardewAnimalIncubation.register",
                "StardewAnimalQueryDefinitions.register")) {
            if (!source.contains(required)) {
                throw new AssertionError("SVE animals are not registered through " + required
                        + "; the 0.6 livestock runtime cannot see them.");
            }
        }
        String entrypoint = Files.readString(Path.of(
                "src/main/java/com/stardew/craft/sve/StardewcraftsveMod.java"));
        if (!entrypoint.contains("SveAnimalRegistrations.register();")) {
            throw new AssertionError("StardewcraftsveMod never calls"
                    + " SveAnimalRegistrations.register(), so the public animal registries stay empty.");
        }
    }
}
