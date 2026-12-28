package com.stardew.craft.sve.client;

import com.stardew.craft.api.v1.farm.StardewFarmSelectionOptions;
import com.stardew.craft.sve.network.BundleDifficultySelectionPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Registers SVE's "hard bundles" checkbox on StardewCraft's farm creation screen.
 *
 * <p>StardewCraft 0.6.2 replaced the old {@code sendSelection} method and its
 * {@code rightX}/{@code rightW}/{@code nameField} fields, which invalidated the
 * previous Mixin. The host now ships a first-class option registry for addons,
 * so SVE registers through that public facade instead of injecting into the
 * screen. The handler forwards the choice to the server with SVE's own payload
 * and the server keeps validating it before it is stored.
 */
public final class SveFarmDifficultyOption {
    public static final ResourceLocation OPTION_ID =
            ResourceLocation.fromNamespaceAndPath("stardewcraftsve", "hard_bundles");

    private static boolean registered;

    private SveFarmDifficultyOption() {
    }

    /** Registers the option once. Must run on the client, before the screen opens. */
    public static void register() {
        if (registered) return;
        registered = true;
        StardewFarmSelectionOptions.register(
                OPTION_ID,
                1000,
                Component.translatable("gui.stardewcraftsve.farm_selection.hard_bundles"),
                Component.translatable("gui.stardewcraftsve.farm_selection.hard_bundles.tooltip"),
                false,
                SveFarmDifficultyOption::onSelected);
    }

    private static void onSelected(StardewFarmSelectionOptions.Selection selection) {
        PacketDistributor.sendToServer(new BundleDifficultySelectionPayload(selection.selected()));
    }
}
