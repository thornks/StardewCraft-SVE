package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.stardew.craft.client.gui.archive.ArchiveKit;
import com.stardew.craft.integration.jei.archive.ArchivePage;
import com.stardew.craft.integration.jei.archive.ItemArchiveCategory;
import com.stardew.craft.sve.SveLocationArchive;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Keep SC's place identity, search index, scroll area and row renderer. SVE rolls separately. */
@Mixin(targets = "com.stardew.craft.integration.jei.archive.LocationPages", remap = false)
public abstract class LocationPagesMixin {
    @Shadow private static int groupLabel(ArchiveKit kit, int y, Component label, ResourceLocation icon) {
        throw new AssertionError();
    }
    @Shadow private static int itemRow(ArchiveKit kit, int y, int row, ItemStack stack, String mark, Component right, int cw) {
        throw new AssertionError();
    }
    @Shadow private static Component pct(double chance) {
        throw new AssertionError();
    }

    @ModifyReturnValue(method = "outputs", at = @At("RETURN"), require = 1)
    private static List<ItemStack> stardewcraftsve$index(List<ItemStack> original, ArchivePage page) {
        var place = SveLocationArchive.lookup(page.id().getPath());
        return place == null ? original : place.outputs(original);
    }

    @Inject(method = "draw", at = @At("TAIL"), require = 1)
    private static void stardewcraftsve$draw(ArchiveKit kit, ArchivePage page, CallbackInfo ci) {
        var place = SveLocationArchive.lookup(page.id().getPath());
        if (place == null) return;
        if (!place.forage().isEmpty()) {
            stardewcraftsve$section(kit, place.forage(), ArchiveKit.gui("common/skill_icon_foraging.png"),
                    Component.translatable("jei.stardewcraftsve.location.forage"),
                    Component.translatable("jei.stardewcraftsve.location.cap", place.cap()),
                    Component.translatable("jei.stardewcraftsve.location.forage_note"));
        }
        if (!place.digs().isEmpty()) {
            stardewcraftsve$section(kit, place.digs(), ArchiveKit.gui("common/skill_icon_mining.png"),
                    Component.translatable("jei.stardewcraftsve.location.digs"), null,
                    Component.translatable("jei.stardewcraft.archive.dig_note"));
        }
    }

    @Unique
    private static void stardewcraftsve$section(ArchiveKit kit, List<SveLocationArchive.Group> groups,
            ResourceLocation icon, Component title, Component detail, Component note) {
        int x = 9, width = ItemArchiveCategory.W - 2 * x;
        int y = kit.open(x, kit.bottom + ArchiveKit.GAP, width, icon, 10, 10, title, detail);
        int cw = 0;
        for (var group : groups) for (var row : group.rows()) cw = Math.max(cw, kit.width(pct(row.chance())));
        for (var group : groups) {
            if (!group.labels().isEmpty()) {
                var label = Component.empty();
                for (var key : group.labels()) {
                    if (!label.getSiblings().isEmpty()) label.append(" / ");
                    label.append(Component.translatable(key));
                }
                y = groupLabel(kit, y, label, null);
            } else {
                y -= 4;
            }
            int i = 0;
            for (var row : group.rows()) y = itemRow(kit, y, i++, row.stack(), null, pct(row.chance()), cw);
        }
        y = kit.wrap(note, x + 4, y + 3, width - 8, kit.theme.hint(), kit.split(note, width - 8).size(), 10);
        kit.close(y + 2);
    }
}
