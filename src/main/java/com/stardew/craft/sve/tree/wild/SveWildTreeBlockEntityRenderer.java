package com.stardew.craft.sve.tree.wild;

import com.stardew.craft.client.render.StardewGeoBlockRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

public final class SveWildTreeBlockEntityRenderer extends StardewGeoBlockRenderer<SveWildTreeBlockEntity> {
    public SveWildTreeBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new SveWildTreeGeoModel());
    }

    @Override
    public AABB getRenderBoundingBox(SveWildTreeBlockEntity tree) {
        return tree.getRenderBoundingBox();
    }
}
