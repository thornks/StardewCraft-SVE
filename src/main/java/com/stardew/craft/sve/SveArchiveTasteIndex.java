package com.stardew.craft.sve;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;

/** Index immutable taste arrays once per archive build, never across reloads or gameplay. */
public final class SveArchiveTasteIndex {
    private static final ThreadLocal<IdentityHashMap<JsonArray, Set<String>>> ACTIVE = new ThreadLocal<>();

    private SveArchiveTasteIndex() {}

    public static <T> T duringBuild(Supplier<T> build) {
        var previous = ACTIVE.get();
        ACTIVE.set(new IdentityHashMap<>());
        try {
            return build.get();
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    /** Null delegates to StardewCraft. Only the case-normalized membership test is accelerated. */
    public static Boolean contains(JsonObject tastes, String category, String itemId) {
        var index = ACTIVE.get();
        if (index == null || itemId == null) return null;
        JsonElement field = tastes == null ? null : tastes.get(category);
        if (field == null || !field.isJsonArray()) return false;
        return index.computeIfAbsent(field.getAsJsonArray(), SveArchiveTasteIndex::values).contains(itemId);
    }

    private static Set<String> values(JsonArray array) {
        Set<String> result = new HashSet<>();
        for (JsonElement entry : array) {
            if (entry.isJsonPrimitive()) result.add(entry.getAsString().toLowerCase(Locale.ROOT));
        }
        return result;
    }
}
