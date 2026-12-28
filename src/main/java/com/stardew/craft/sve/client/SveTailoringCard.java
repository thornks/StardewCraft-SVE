package com.stardew.craft.sve.client;

import com.stardew.craft.client.gui.archive.ArchiveKit;
import com.stardew.craft.integration.jei.archive.ArchivePage;
import com.stardew.craft.integration.jei.archive.ItemArchiveCategory;
import com.stardew.craft.inventory.InventoryTrashPolicy;
import com.stardew.craft.item.ModItems;
import com.stardew.craft.item.SpecificBaitItem;
import com.stardew.craft.item.artisan.FlavoredArtisanDrinkItem;
import com.stardew.craft.item.artisan.PreservesItem;
import com.stardew.craft.menu.DyePotsMenu;
import com.stardew.craft.menu.TailoringMenu;
import com.stardew.craft.sve.SveTailoring;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** One overview per JEI layout. Do not run the recipe search every render frame. */
public final class SveTailoringCard {
    private static final List<String> POTS = List.of("red", "orange", "yellow", "green", "blue", "purple");
    private ArchivePage last;
    private boolean spoilers;
    private List<Component[]> rows = List.of();

    public void draw(ArchiveKit kit, ArchivePage page) {
        boolean reveal = ItemArchiveCategory.spoilers();
        if (last != page || spoilers != reveal) {
            rows = describe(page.subject(), reveal);
            last = page;
            spoilers = reveal;
        }
        if (rows.isEmpty()) return;
        int x = 9, width = ItemArchiveCategory.W - 2 * x;
        int y = kit.open(x, kit.bottom + ArchiveKit.GAP, width, null, 0, 0, tr("title"), null);
        kit.close(kit.rows(x, y, width, rows) + 2);
    }

    private static List<Component[]> describe(ItemStack item, boolean reveal) {
        var tags = SveTailoring.material(item);
        var player = Minecraft.getInstance().player;
        if (tags.isEmpty() || player == null || !InventoryTrashPolicy.canTrash(item)) return List.of();
        List<Component[]> lines = new ArrayList<>();
        int pot = DyePotsMenu.potIndex(item);
        if (pot >= 0) lines.add(new Component[]{tr("pot"), Component.translatable("color.minecraft." + POTS.get(pot))});
        String color = tags.stream().filter(t -> t.startsWith("color_")).findFirst().orElse(null);
        if ("color_prismatic".equals(color)) {
            lines.add(new Component[]{tr("dye"), tr("picker")});
        } else if (color != null) {
            String strength = tags.contains("dye_strong") ? "strong" : tags.contains("dye_medium") ? "medium" : "weak";
            // Dynamic artisan products may use their stored RGB instead of the input's dye tag.
            boolean dynamic = item.getItem() instanceof PreservesItem || item.getItem() instanceof FlavoredArtisanDrinkItem
                    || item.getItem() instanceof SpecificBaitItem;
            var tint = dynamic ? tr("source") : switch (color) {
                case "color_aquamarine", "color_dark_cyan", "color_dark_green", "color_dark_orange",
                        "color_gold", "color_light_cyan", "color_yellow_green" -> tr(color);
                default -> Component.translatable("color.minecraft." + color.substring("color_".length()));
            };
            lines.add(new Component[]{tr("dye"), tr("tint", tint, tr(strength))});
        }

        // Use the actual host preview, including ordered rules and multi-result recipes.
        // Only the two private input slots are touched, never the player's inventory or menu.
        var menu = new TailoringMenu(-1, player.getInventory());
        menu.getSlot(0).set(new ItemStack(ModItems.CLOTH.get()));
        if (menu.acceptsIngredient(1, item)) {
            menu.getSlot(1).set(item.copyWithCount(1));
            if (menu.validRecipe()) {
                Component result = reveal && !menu.multipleResults() ? menu.preview().getHoverName() : tr("sew");
                lines.add(new Component[]{tr("cloth"), result});
            }
        }
        return lines;
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("jei.stardewcraftsve.tailoring." + key, args);
    }
}
