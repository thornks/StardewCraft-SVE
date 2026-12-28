package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.stardew.craft.client.gui.menu.StardewGameMenuScreen;
import com.stardew.craft.data.VanillaObjectCatalog;
import com.stardew.craft.sve.collection.SveCollectionCatalog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(value = StardewGameMenuScreen.class, remap = false)
public abstract class CollectionPagesMixin {
    @ModifyExpressionValue(method = "collectionEntries(I)Ljava/util/List;",
            at = @At(value = "INVOKE",
                    target = "Lcom/stardew/craft/data/VanillaObjectCatalog;entriesForCollection(I)Ljava/util/List;"),
            require = 1, allow = 1)
    private List<VanillaObjectCatalog.Entry> stardewcraftsve$showFullCatalog(
            List<VanillaObjectCatalog.Entry> entries, int tab) {
        return SveCollectionCatalog.displayEntries(entries, tab);
    }
}
