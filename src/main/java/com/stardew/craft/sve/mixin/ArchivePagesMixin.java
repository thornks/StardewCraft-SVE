package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.stardew.craft.StardewCraft;
import com.stardew.craft.integration.jei.archive.ArchivePages;
import com.stardew.craft.sve.StardewcraftsveMod;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Admit SVE at the 0.7.1 archive's namespace gate, including after a server catalog refresh. */
@Mixin(value = ArchivePages.class, remap = false)
public abstract class ArchivePagesMixin {
    @ModifyExpressionValue(
            method = "basePages",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/resources/ResourceLocation;getNamespace()Ljava/lang/String;"),
            require = 1, allow = 1
    )
    private static String stardewcraftsve$includeAddon(String namespace) {
        return StardewcraftsveMod.MODID.equals(namespace) ? StardewCraft.MODID : namespace;
    }
}
