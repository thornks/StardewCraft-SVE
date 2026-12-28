package com.stardew.craft.sve.mixin;

import com.stardew.craft.animal.runtime.LivestockOutdoors;
import com.stardew.craft.farm.FarmInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = LivestockOutdoors.class, remap = false)
public interface LivestockOutdoorsInvoker {
    @Invoker("nearOpenDoor")
    static boolean sve$nearOpenDoor(Level level, BlockPos pos) { throw new AssertionError(); }

    @Invoker("doorwayBody")
    static EntityDimensions sve$doorwayBody(EntityDimensions body) { throw new AssertionError(); }

    @Invoker("standable")
    static boolean sve$standable(ServerLevel level, FarmInstance farm, BlockPos pos, EntityDimensions body) {
        throw new AssertionError();
    }
}
