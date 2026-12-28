package com.stardew.craft.sve.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.stardew.craft.network.AdvanceUtilitiesPayload;
import com.stardew.craft.network.GrowCropsPayload;
import com.stardew.craft.network.GrowTreesPayload;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * SVE-owned debug key that advances crops, trees and utility machines nearby.
 *
 * <p>StardewCraft ships the same feature on keypad-7 / F8, but its
 * {@code DebugKeybinds.registerKeyMappings} returns early when
 * {@code FMLLoader.isProduction()}, so those mappings are absent from a
 * released build. SVE registers its own mapping unconditionally and reuses the
 * host's public payloads, so StardewCraft still owns the authoritative work
 * (creative mode plus permission level 2 are checked server side).
 */
public final class SveDebugKeybinds {
    public static final String CATEGORY = "key.categories.stardewcraftsve";

    public static final KeyMapping ADVANCE_NEARBY_KEY = new KeyMapping(
            "key.stardewcraftsve.advance_nearby",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_KP_7,
            CATEGORY
    );

    /** Secondary binding for keyboards without a numeric keypad. */
    public static final KeyMapping ADVANCE_NEARBY_KEY_ALT = new KeyMapping(
            "key.stardewcraftsve.advance_nearby_alt",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F8,
            CATEGORY
    );

    private SveDebugKeybinds() {
    }

    /** Mod bus: registers the two bindings. */
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(ADVANCE_NEARBY_KEY);
        event.register(ADVANCE_NEARBY_KEY_ALT);
    }

    /**
     * Game bus: on each client tick, forward presses to the host's three advance
     * payloads. The server validates creative mode and permission level 2.
     */
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null || minecraft.screen != null) {
            return;
        }
        while (ADVANCE_NEARBY_KEY.consumeClick()
                || ADVANCE_NEARBY_KEY_ALT.consumeClick()) {
            PacketDistributor.sendToServer(new GrowCropsPayload());
            PacketDistributor.sendToServer(new GrowTreesPayload());
            PacketDistributor.sendToServer(new AdvanceUtilitiesPayload());
        }
    }
}
