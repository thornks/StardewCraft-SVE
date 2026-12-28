package com.stardew.craft.sve.mixin;

import com.stardew.craft.client.gui.archive.ArchiveKit;
import com.stardew.craft.integration.jei.archive.ArchivePage;
import com.stardew.craft.integration.jei.archive.ItemArchiveCategory;
import com.stardew.craft.sve.client.SveTailoringCard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ItemArchiveCategory.class, remap = false)
public abstract class ItemArchiveCategoryMixin {
    @Unique private final SveTailoringCard stardewcraftsve$tailoring = new SveTailoringCard();

    @Inject(method = "overview", at = @At("TAIL"), require = 1)
    private void stardewcraftsve$tailoringCard(ArchiveKit kit, ArchivePage page, int y, CallbackInfo ci) {
        stardewcraftsve$tailoring.draw(kit, page);
    }
}
