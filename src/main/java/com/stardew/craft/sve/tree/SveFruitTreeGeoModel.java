package com.stardew.craft.sve.tree;

import com.stardew.craft.client.model.nativebb.BlockbenchModel;
import com.stardew.craft.client.model.terrain.TerrainSeasonTextures;
import com.stardew.craft.client.npcnative.NativeNpcPose;
import com.stardew.craft.farming.SeasonLocationRules;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;

public class SveFruitTreeGeoModel extends BlockbenchModel<SveFruitTreeBlockEntity> {
    // Three evenly distributed clusters of three fruit. All four skins use exactly the same UVs.
    private static final String[] FRUIT = {
            "fruit1", "fruit2", "fruit3", "fruit4", "fruit5", "fruit6", "fruit7", "fruit8", "fruit9"
    };
    private record Assets(ResourceLocation model, ResourceLocation[] seasons) {}
    private final EnumMap<SveFruitTreeType, Assets> assets = new EnumMap<>(SveFruitTreeType.class);

    public SveFruitTreeGeoModel() {
        for (var type : SveFruitTreeType.values()) {
            var textures = new ResourceLocation[4];
            for (int i = 0; i < textures.length; i++) {
                textures[i] = type.matureTexture(TerrainSeasonTextures.directory(i));
            }
            assets.put(type, new Assets(type.matureModel(), textures));
        }
    }

    @Override public ResourceLocation getModelResource(SveFruitTreeBlockEntity tree) {
        return assets.get(tree.getFruitTreeType()).model();
    }

    @Override public ResourceLocation getTextureResource(SveFruitTreeBlockEntity tree) {
        int season = TerrainSeasonTextures.at(tree);
        if (season != 1 && SeasonLocationRules.seedsIgnoreSeasonsHere(tree.getLevel(), tree.getBlockPos())) {
            season = 1; // A greenhouse stays leafy, even during the valley winter.
        }
        return assets.get(tree.getFruitTreeType()).seasons()[season];
    }

    @Override public ResourceLocation getAnimationResource(SveFruitTreeBlockEntity tree) {
        return null;
    }

    @Override public void pose(SveFruitTreeBlockEntity tree, NativeNpcPose pose, float partialTick) {
        // Model data is shared. The native playback resets this per-tree pose on every frame.
        int count = tree.getFruitCount();
        if (count == 0 || tree.getLightningDays() > 0) {
            if (pose.hasBone("fruit")) pose.setScale("fruit", 0, 0, 0);
            return;
        }
        int visible = visibleFruitCount(tree);
        for (int i = visible; i < FRUIT.length; i++) {
            if (pose.hasBone(FRUIT[i])) pose.setScale(FRUIT[i], 0, 0, 0);
        }
    }

    static int visibleFruitCount(SveFruitTreeBlockEntity tree) {
        int max = Math.max(1, tree.getMaxStoredFruit());
        return (int) Math.ceil((double) FRUIT.length * Math.clamp(tree.getFruitCount(), 0, max) / max);
    }

    static String fruitBone(int index) {
        return FRUIT[index];
    }
}
