package com.stardew.craft.sve.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.stardew.craft.fishing.PlacedFishLayout;
import com.stardew.craft.sve.StardewcraftsveMod;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Offsets from the centre in units of the model's full width/height/depth. The host reads only
 * its own unqualified hook table. Retain that table and load an independent set for the addon.
 */
public record SveFishGrip(float x, float y, float z, boolean upright, String surface, boolean faceOut) {
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(
            StardewcraftsveMod.MODID, "fishing_native/catch_anchors.json");
    private static volatile Map<ResourceLocation, SveFishGrip> grips = Map.of();

    public static void register(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> {
            try (var reader = resources.openAsReader(FILE)) {
                var type = new TypeToken<Map<String, SveFishGrip>>() {};
                var next = new HashMap<ResourceLocation, SveFishGrip>();
                new Gson().fromJson(reader, type).forEach((name, grip) -> {
                    if (grip == null || !(Math.abs(grip.x) <= .5 && Math.abs(grip.y) <= .5
                            && Math.abs(grip.z) <= .5)) {
                        throw new IllegalArgumentException("Invalid fish grip " + name);
                    }
                    next.put(ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, name), grip);
                });
                grips = Map.copyOf(next);
            } catch (IOException | RuntimeException e) {
                org.slf4j.LoggerFactory.getLogger("stardewcraftsve/client-models")
                        .warn("Cannot load {}; retaining previous grip data", FILE, e);
            }
        });
    }

    public static SveFishGrip of(ItemStack fish) {
        return grips.get(BuiltInRegistries.ITEM.getKey(fish.getItem()));
    }

    public PlacedFishLayout.Pose hanging(Vector3f size) {
        if (faceOut) {
            // A flat seabed species hangs by the tip of its +Z arm. Rotate the upper surface
            // toward the viewer, and fit the rotated bounds rather than the original depth.
            var pose = PlacedFishLayout.hanging(
                    new double[]{-size.x / 2, -size.z / 2, -size.y / 2},
                    new double[]{size.x / 2, size.z / 2, size.y / 2},
                    new double[]{size.x * x, size.z * z, -size.y * y}, true);
            return new PlacedFishLayout.Pose(pose.scale(), pose.centerX(), pose.centerY(),
                    pose.centerZ(), -90, 0);
        }
        return PlacedFishLayout.hanging(
                new double[]{-size.x / 2, -size.y / 2, -size.z / 2},
                new double[]{size.x / 2, size.y / 2, size.z / 2},
                new double[]{size.x * x, size.y * y, size.z * z}, upright);
    }
}
