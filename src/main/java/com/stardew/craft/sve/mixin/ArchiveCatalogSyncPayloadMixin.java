package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.stardew.craft.StardewCraft;
import com.stardew.craft.network.ArchiveCatalogSyncPayload;
import com.stardew.craft.sve.StardewcraftsveMod;
import com.stardew.craft.sve.SveArchiveTasteIndex;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Use the host's real gift resolver for SVE items in the server-sent archive, too. */
@Mixin(value = ArchiveCatalogSyncPayload.class, remap = false)
public abstract class ArchiveCatalogSyncPayloadMixin {
    @WrapMethod(method = "current", require = 0)
    private static ArchiveCatalogSyncPayload stardewcraftsve$buildArchive(
            ServerLevel level, Operation<ArchiveCatalogSyncPayload> original) {
        return SveArchiveTasteIndex.duringBuild(() -> original.call(level));
    }

    @ModifyExpressionValue(
            method = "current",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/ResourceLocation;getNamespace()Ljava/lang/String;"),
            require = 1, allow = 1
    )
    private static String stardewcraftsve$includeAddon(String namespace) {
        return StardewcraftsveMod.MODID.equals(namespace) ? StardewCraft.MODID : namespace;
    }
}
