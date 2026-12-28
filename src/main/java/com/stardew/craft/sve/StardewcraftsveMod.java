package com.stardew.craft.sve;

import com.stardew.craft.core.ModDimensions;
import com.stardew.craft.shop.SaloonService;
import com.stardew.craft.sve.animal.SveAnimalData;
import com.stardew.craft.sve.animal.SveAnimalEntities;
import com.stardew.craft.sve.animal.SveAnimalSounds;
import com.stardew.craft.sve.animal.SveAnimalRegistrations;
import com.stardew.craft.sve.client.SveAnimalClientCompatibility;
import com.stardew.craft.sve.network.SveNetwork;
import com.stardew.craft.sve.tree.SveFruitTreeGrowthManager;
import com.stardew.craft.sve.tree.SveTreeData;
import com.stardew.craft.sve.tree.wild.SveFarmWildTreeGeneration;
import com.stardew.craft.sve.tree.wild.SveWildTreeGrowthManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@Mod(StardewcraftsveMod.MODID)
public class StardewcraftsveMod {
    public static final String MODID = "stardewcraftsve";
    private static final ResourceManagerReloadListener BUNDLE_RELOAD_LISTENER =
            resourceManager -> SveCommunityBundles.apply();

    public StardewcraftsveMod(IEventBus modEventBus) {
        if (FMLEnvironment.dist == Dist.CLIENT) {
            SveClientEvents.register(modEventBus);
        }

        SveActions.register();
        SveCommunityBundles.register();
        SveBundleDifficultyData.register();
        verifyRecipeShopNamespaceCompatibility();
        SveWeaponData.register();
        com.stardew.craft.sve.combat.SveWeaponSkills.register();
        SveCaskAgingResolver.register();
        SveArtisanMachines.register();
        SveHeavyShieldHandler.register();
        SveCropData.register();
        SveIslandCrops.register();
        SveFishing.register();
        SveTreeData.register();
        SveFarmCaveFruits.register();
        SveLocationArtifactDrops.register();
        SveFarmWildTreeGeneration.register();
        SveAnimalData.register();
        SveAnimalRegistrations.register();
        // Purchase-display entries are consumed only by the client livestock
        // screen.  Do not register the client catalogue on a dedicated server:
        // the public API is common, but its display snapshot is a client view
        // and should not be populated in the server process.
        if (FMLEnvironment.dist == Dist.CLIENT) {
            SveAnimalClientCompatibility.register();
        }
        SveDebugSeasonState.registerSeasonRule();
        SveInteractionHintProvider.register();

        ModItems.ITEMS.register(modEventBus);
        ModItems.STARDEWCRAFT_ITEMS.register(modEventBus);
        ModItems.SMOKED_FISH_ITEMS.register(modEventBus);
        ModItems.ARTISAN_ITEMS.register(modEventBus);
        SvePlacedFoodBlock.register(ModBlocks.BLOCKS, modEventBus);
        ModBlocks.BLOCKS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        ModMenuTypes.MENUS.register(modEventBus);
        ModCreativeTabs.TABS.register(modEventBus);
        SveAnimalEntities.ENTITY_TYPES.register(modEventBus);
        SveAnimalSounds.SOUNDS.register(modEventBus);
        modEventBus.addListener(SveAnimalEntities::onEntityAttributeCreation);
        modEventBus.addListener(SveNetwork::register);

        NeoForge.EVENT_BUS.addListener(
                PlayerEvent.PlayerLoggedInEvent.class,
                SveFriendshipRewards::onPlayerLoggedIn);
        NeoForge.EVENT_BUS.addListener(
                PlayerEvent.PlayerLoggedOutEvent.class,
                event -> SveBundleSelectionPending.remove(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener(
                EventPriority.LOWEST,
                StardewcraftsveMod::onAddReloadListeners);

        // Service NPCs route to shops before the generic gift flow.
        SveNpcGiftInteractionProvider.register();
        MorrisDialogueInterceptor.register();

        // The host supplies artifact drops; SVE still schedules its own spawn zones.
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> {
            if (event.getServer().getTickCount() % 20 != 0) return;
            ServerLevel svLevel = event.getServer().getLevel(ModDimensions.STARDEW_VALLEY);
            if (svLevel != null) {
                SveArtifactSpotSpawnService.tick(svLevel);
                SveForageSpawnService.ensureVisitedZones(svLevel);
            }
            ServerLevel storage = event.getServer().overworld();
            SveFruitTreeGrowthManager.get(storage).tick(event.getServer());
            SveWildTreeGrowthManager.get(storage).tick(event.getServer());
        });

        NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event ->
                SveDebugCommand.register(event.getDispatcher()));
    }

    private static void verifyRecipeShopNamespaceCompatibility() {
        String expected = MODID + ":compatibility_probe";
        String actual = SaloonService.extractRecipeId("recipe:" + expected);
        if (!expected.equals(actual)) {
            throw new IllegalStateException(
                    "StardewCraft recipe shops discarded the addon namespace: " + actual);
        }
    }

    private static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(BUNDLE_RELOAD_LISTENER);
    }
}
