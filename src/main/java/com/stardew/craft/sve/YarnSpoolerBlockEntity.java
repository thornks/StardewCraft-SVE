package com.stardew.craft.sve;

import com.stardew.craft.model.ModelAnimation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public class YarnSpoolerBlockEntity extends SveTimedMachineBlockEntity {
    static final String ID = "yarn_spooler";
    private static final ModelAnimation WORKING = ModelAnimation.loop("animation.winding_machine.working");

    public YarnSpoolerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.YARN_SPOOLER.get(), pos, state, ID, 120);
    }

    @Override
    public ModelAnimation modelAnimation(boolean moving, float partialTick) {
        return isWorking() ? WORKING : null;
    }
}
