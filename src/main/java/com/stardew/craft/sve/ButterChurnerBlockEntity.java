package com.stardew.craft.sve;

import com.stardew.craft.model.ModelAnimation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public class ButterChurnerBlockEntity extends SveTimedMachineBlockEntity {
    static final String ID = "butter_churner";
    private static final ModelAnimation WORKING = ModelAnimation.loop("animation.butter_churner.working");

    public ButterChurnerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.BUTTER_CHURNER.get(), pos, state, ID, 60);
    }

    @Override
    public ModelAnimation modelAnimation(boolean moving, float partialTick) {
        return isWorking() ? WORKING : null;
    }
}
