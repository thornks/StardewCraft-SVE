package com.stardew.craft.sve;

import com.stardew.craft.block.crop.CropModelShapes;
import com.stardew.craft.block.nature.ForageBlock;
import com.stardew.craft.block.shape.LightThreadReads;
import com.stardew.craft.block.shape.ModelVoxelShapeCache;
import com.stardew.craft.block.utility.GardenPotBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** SC 0.7.1 only consults authored forage bounds for models in its own namespace. */
final class SveForageBlock extends ForageBlock {
    SveForageBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        String model = ModelVoxelShapeCache.variantModel(BuiltInRegistries.BLOCK.getKey(this).toString(), "");
        if (model == null || !ModelVoxelShapeCache.hasCollisionProfile(model)) {
            return super.getShape(state, level, pos, context);
        }
        VoxelShape box = ModelVoxelShapeCache.shape(model);
        if (box.isEmpty()) return super.getShape(state, level, pos, context);

        BlockPos below = pos.below();
        BlockState support = LightThreadReads.state(level, below);
        if (support.getBlock() instanceof GardenPotBlock) {
            return CropModelShapes.place(box.bounds(), 0, true, false, false);
        }
        if (support.getBlock() instanceof FarmBlock) {
            VoxelShape floor = support.getCollisionShape(level, below);
            if (!floor.isEmpty()) return box.move(0, floor.max(Direction.Axis.Y) - 1, 0);
        }
        // GardenPlanterPlantShapeMixin already offsets non-crop plants in planters.
        return box;
    }
}
