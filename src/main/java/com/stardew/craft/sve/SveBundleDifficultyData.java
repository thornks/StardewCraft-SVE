package com.stardew.craft.sve;

import com.stardew.craft.api.v1.farm.StardewFarmLifecycle;
import com.stardew.craft.api.v1.farm.StardewFarmLifecycleListener;
import com.stardew.craft.communitycenter.network.BundleSyncPayload;
import com.stardew.craft.farm.FarmInstanceRegistry;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nonnull;

/** Persistent farm-level selection for SVE's hard community bundles. */
public final class SveBundleDifficultyData extends SavedData {
    private static final String DATA_NAME = "stardewcraftsve_bundle_difficulty";
    private final Set<UUID> hardFarmOwners = new HashSet<>();

    public boolean isHard(UUID farmOwner) {
        return hardFarmOwners.contains(farmOwner);
    }

    public void setHard(UUID farmOwner, boolean hard) {
        boolean changed = hard ? hardFarmOwners.add(farmOwner) : hardFarmOwners.remove(farmOwner);
        if (changed) setDirty();
    }

    public void transfer(UUID oldOwner, UUID newOwner) {
        if (oldOwner.equals(newOwner)) return;

        boolean wasHard = hardFarmOwners.remove(oldOwner);
        boolean changed = wasHard;
        changed |= wasHard ? hardFarmOwners.add(newOwner) : hardFarmOwners.remove(newOwner);
        if (changed) setDirty();
    }

    public void remove(UUID owner) {
        if (hardFarmOwners.remove(owner)) setDirty();
    }

    public Set<UUID> hardFarmOwners() {
        return Set.copyOf(hardFarmOwners);
    }

    static void register() {
        StardewFarmLifecycle.register(ResourceLocation.fromNamespaceAndPath(
                StardewcraftsveMod.MODID, "bundle_difficulty"), 0, new StardewFarmLifecycleListener() {
            @Override
            public void afterCreate(StardewFarmLifecycle.FarmContext context) {
                MinecraftServer server = context.server();
                if (server == null) return;
                UUID owner = context.farm().ownerUuid();
                Boolean hard = SveBundleSelectionPending.consume(owner);
                if (hard == null) return;
                var farm = FarmInstanceRegistry.get(server).getFarm(owner);
                if (farm == null) return;
                get(server.overworld()).setHard(owner, hard && farm.remixedBundles().isEmpty());
                sync(server, owner);
            }

            @Override
            public void afterTransfer(StardewFarmLifecycle.TransferResult result) {
                MinecraftServer server = result.server();
                if (server == null) return;
                UUID from = result.source().ownerUuid();
                UUID to = result.transferred().ownerUuid();
                get(server.overworld()).transfer(from, to);
                sync(server, to);
                for (UUID member : result.transferred().members()) sync(server, member);
                if (!result.transferred().members().contains(from)) sync(server, from);
            }

            @Override
            public void afterDelete(StardewFarmLifecycle.FarmContext context) {
                MinecraftServer server = context.server();
                if (server == null) return;
                UUID owner = context.farm().ownerUuid();
                get(server.overworld()).remove(owner);
                sync(server, owner);
                for (UUID member : context.farm().members()) sync(server, member);
            }
        });
    }

    private static void sync(MinecraftServer server, UUID farmer) {
        var player = server.getPlayerList().getPlayer(farmer);
        if (player != null) BundleSyncPayload.sendFullSync(player);
    }

    public static SveBundleDifficultyData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(SveBundleDifficultyData::new, SveBundleDifficultyData::load), DATA_NAME);
    }

    static SveBundleDifficultyData load(CompoundTag tag, HolderLookup.Provider registries) {
        SveBundleDifficultyData data = new SveBundleDifficultyData();
        ListTag owners = tag.getList("HardFarmOwners", Tag.TAG_COMPOUND);
        for (int i = 0; i < owners.size(); i++) {
            CompoundTag entry = owners.getCompound(i);
            if (entry.hasUUID("Owner")) data.hardFarmOwners.add(entry.getUUID("Owner"));
        }
        return data;
    }

    @Override
    @Nonnull
    public CompoundTag save(@Nonnull CompoundTag tag, @Nonnull HolderLookup.Provider registries) {
        ListTag owners = new ListTag();
        for (UUID owner : hardFarmOwners) {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Owner", owner);
            owners.add(entry);
        }
        tag.put("HardFarmOwners", owners);
        return tag;
    }
}
