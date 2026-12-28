package com.stardew.craft.sve;

import com.stardew.craft.client.model.nativebb.BlockbenchModel;
import net.minecraft.resources.ResourceLocation;

final class SveTimedMachineGeoModel<T extends SveTimedMachineBlockEntity> extends BlockbenchModel<T> {
    private final ResourceLocation model;
    private final ResourceLocation texture;
    private final ResourceLocation animation;

    SveTimedMachineGeoModel(String id) {
        String path = "block/machine/" + id;
        model = ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "geo/" + path + ".geo.json");
        texture = ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "textures/" + path + ".png");
        animation = ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "animations/" + path + ".animation.json");
    }

    @Override public ResourceLocation getModelResource(T machine) { return model; }
    @Override public ResourceLocation getTextureResource(T machine) { return texture; }
    @Override public ResourceLocation getAnimationResource(T machine) { return animation; }
}
