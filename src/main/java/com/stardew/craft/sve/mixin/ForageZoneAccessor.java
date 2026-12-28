package com.stardew.craft.sve.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.stardew.craft.manager.ForageSpawnService$ForageZone", remap = false)
public interface ForageZoneAccessor {
    @Accessor("name")
    String stardewcraftsve$zoneName();
}
