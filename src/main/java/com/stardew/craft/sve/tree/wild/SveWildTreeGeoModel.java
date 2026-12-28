package com.stardew.craft.sve.tree.wild;

import com.stardew.craft.client.model.nativebb.BlockbenchModel;
import com.stardew.craft.client.model.terrain.TerrainSeasonTextures;
import net.minecraft.resources.ResourceLocation;

import java.util.EnumMap;
import java.util.Map;

/** The host calendar and island climate select a skin; tree state stays server-owned. */
public final class SveWildTreeGeoModel extends BlockbenchModel<SveWildTreeBlockEntity> {
    private record Assets(ResourceLocation model, ResourceLocation animation, ResourceLocation[] seasons) {}

    private final Map<SveWildTreeType, Assets> assets = new EnumMap<>(SveWildTreeType.class);

    public SveWildTreeGeoModel() {
        for (SveWildTreeType type : SveWildTreeType.values()) {
            ResourceLocation[] seasons = new ResourceLocation[4];
            for (int i = 0; i < seasons.length; i++) {
                seasons[i] = type.texture(TerrainSeasonTextures.directory(i));
            }
            assets.put(type, new Assets(type.model(), type.animation(), seasons));
        }
    }

    @Override public ResourceLocation getModelResource(SveWildTreeBlockEntity tree) {
        return assets.get(tree.getTreeType()).model();
    }

    @Override public ResourceLocation getTextureResource(SveWildTreeBlockEntity tree) {
        return assets.get(tree.getTreeType()).seasons()[TerrainSeasonTextures.at(tree)];
    }

    @Override public ResourceLocation getAnimationResource(SveWildTreeBlockEntity tree) {
        return assets.get(tree.getTreeType()).animation();
    }
}
