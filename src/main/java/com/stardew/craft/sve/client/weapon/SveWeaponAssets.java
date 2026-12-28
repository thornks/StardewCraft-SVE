package com.stardew.craft.sve.client.weapon;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stardew.craft.client.weapon.firstperson.BladeMotion;
import com.stardew.craft.client.weapon.firstperson.BladeRig;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.SveWeaponData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Vector3f;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** One immutable, reloadable presentation snapshot. Combat definitions remain in SveWeaponData. */
public final class SveWeaponAssets {
    public static final Set<String> IDS = SveWeaponData.paths();
    private static volatile Map<String, Asset> assets = Map.of();

    private SveWeaponAssets() {}

    public record Asset(String id, String kind, BladeMotion motion, BladeRig.Anchors anchors,
                        int color, boolean twoHanded) {
        public boolean shield() { return "shield".equals(kind); }
        public boolean heavy() { return twoHanded; }
    }

    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> {
            var candidate = new LinkedHashMap<String, Asset>();
            try {
                for (String id : IDS.stream().sorted().toList()) {
                    var location = ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID,
                            "weapon_motion/" + id + ".json");
                    try (var reader = resources.openAsReader(location)) {
                        candidate.put(id, decode(id, JsonParser.parseReader(reader).getAsJsonObject()));
                    }
                }
                assets = Map.copyOf(candidate);
                Minecraft.getInstance().execute(SveWeaponPresentation::clear);
            } catch (Exception error) {
                LoggerFactory.getLogger("stardewcraftsve/weapon-presentation")
                        .warn("Could not reload SVE weapon motion, retaining the previous complete snapshot", error);
            }
        });
    }

    public static Asset of(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return StardewcraftsveMod.MODID.equals(id.getNamespace()) ? assets.get(id.getPath()) : null;
    }

    static Asset decode(String id, JsonObject json) {
        if (!IDS.contains(id)) throw new IllegalArgumentException("Unknown SVE weapon " + id);
        JsonObject presentation = json.getAsJsonObject("presentation");
        var anchors = new BladeRig.Anchors(vector(presentation.getAsJsonArray("grip")),
                vector(presentation.getAsJsonArray("tip")));
        if (anchors.grip().distanceSquared(anchors.tip()) < .01f
                || Math.abs(anchors.grip().z - anchors.tip().z) > .0001f) {
            throw new IllegalArgumentException("Degenerate grip " + id);
        }
        vector(json.getAsJsonObject("rig").getAsJsonArray("shoulder"));
        validatePose(id, json.getAsJsonObject("rest"));
        var names = new HashSet<String>();
        for (String section : new String[]{"clips", "skills"}) {
            JsonArray clips = json.getAsJsonArray(section);
            if (clips == null || clips.size() > 12) throw new IllegalArgumentException("Invalid clips " + id);
            for (var entry : clips) {
                JsonObject clip = entry.getAsJsonObject();
                float length = clip.get("length").getAsFloat();
                JsonArray keys = clip.getAsJsonArray("keys");
                String name = clip.get("name").getAsString();
                if (name.isBlank() || !names.add(name)) throw new IllegalArgumentException("Invalid clip name " + id);
                if (!(length > 0 && length <= 5_000) || keys.size() < 2 || keys.size() > 64) {
                    throw new IllegalArgumentException("Invalid motion length " + id);
                }
                if (clip.has("strikes") && clip.getAsJsonArray("strikes").size() > 12) {
                    throw new IllegalArgumentException("Too many strikes " + id);
                }
                for (var element : keys) {
                    var key = element.getAsJsonObject();
                    float time = key.get("t").getAsFloat();
                    if (!(time >= 0 && time <= length)) throw new IllegalArgumentException("Invalid key time " + id);
                    validatePose(id, key);
                }
            }
        }
        BladeMotion motion = BladeMotion.parse(json);
        if (!(motion.itemScale >= .1f && motion.itemScale <= 2 && motion.blendMs > 0 && motion.blendMs <= 500
                && motion.comboResetMs > 0 && motion.comboResetMs <= 10_000)) {
            throw new IllegalArgumentException("Invalid rig or timing " + id);
        }
        for (String name : names) {
            var skill = motion.skill(name);
            if (skill != null) validateClip(skill);
        }
        motion.clips.forEach(SveWeaponAssets::validateClip);
        int color = Integer.parseInt(presentation.get("color").getAsString().substring(1), 16);
        return new Asset(id, presentation.get("kind").getAsString(), motion, anchors, color,
                presentation.get("two_handed").getAsBoolean());
    }

    private static void validateClip(BladeMotion.Clip clip) {
        if (!(clip.cutStart() >= 0 && clip.cutStart() <= clip.contact() && clip.contact() <= clip.cutEnd()
                && clip.cutEnd() <= clip.length() && clip.hitStop() >= 0 && clip.hitStop() <= 80
                && clip.critHitStop() >= 0 && clip.critHitStop() <= 80)) {
            throw new IllegalArgumentException("Invalid contact timing " + clip.name());
        }
        for (var strike : clip.strikes()) validateClip(clip.strike(strike));
    }

    private static void validatePose(String id, JsonObject key) {
        Vector3f palm = vector(key.getAsJsonArray("palm")), aim = vector(key.getAsJsonArray("tip"));
        if (palm.distanceSquared(aim) < .001f || vector(key.getAsJsonArray("edge")).lengthSquared() < .01f) {
            throw new IllegalArgumentException("Degenerate pose " + id);
        }
    }

    private static Vector3f vector(JsonArray values) {
        if (values == null || values.size() != 3) throw new IllegalArgumentException("Expected a vector");
        var result = new Vector3f(values.get(0).getAsFloat(), values.get(1).getAsFloat(), values.get(2).getAsFloat());
        if (!result.isFinite() || result.lengthSquared() > 100) throw new IllegalArgumentException("Invalid vector");
        return result;
    }
}
