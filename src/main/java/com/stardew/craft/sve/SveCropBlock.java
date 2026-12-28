package com.stardew.craft.sve;

import com.stardew.craft.block.crop.CropModelShapes;
import com.stardew.craft.block.crop.StardewCropBlock;
import com.stardew.craft.block.decor.GardenPlanterBlock;
import com.stardew.craft.block.shape.LightThreadReads;
import com.stardew.craft.block.shape.ModelVoxelShapeCache;
import com.stardew.craft.block.utility.GardenPotBlock;
import com.stardew.craft.item.quality.QualityHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Supplier;

/**
 * Generic SVE crop block parameterized by its seeds, harvest, growth
 * schedule, and regrow behavior. Avoids one subclass-per-crop boilerplate
 * while hooking into StardewCropBlock's growth-engine (fertilizer, season
 * gating, quality tiers, trellis, giant variants).
 */
public class SveCropBlock extends StardewCropBlock {

    private final Supplier<Item> seedsItem;
    private final Supplier<Item> cropItem;
    private final SveCropData.Definition definition;

    public SveCropBlock(BlockBehaviour.Properties props,
                        Supplier<Item> seedsItem,
                        Supplier<Item> cropItem,
                        SveCropData.Definition definition) {
        super(props, requireDefinition(definition).raised());
        this.seedsItem = seedsItem;
        this.cropItem = cropItem;
        this.definition = definition;
    }

    private static SveCropData.Definition requireDefinition(SveCropData.Definition definition) {
        return java.util.Objects.requireNonNull(definition, "definition");
    }

    SveCropData.Definition definition() {
        return definition;
    }

    // SC 0.7.1's CropModelShapes.shape only accepts stardewcraft:block/crop3d/*.
    // Use the same cached variant and support pose for this add-on's single-block crops.
    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        String key = "age=" + state.getValue(AGE) + ",growth_stage=" + state.getValue(GROWTH_STAGE);
        String model = ModelVoxelShapeCache.variantModel(StardewcraftsveMod.MODID + ":" + definition.blockPath(), key);
        if (model == null) return super.getShape(state, level, pos, context);
        VoxelShape shape = ModelVoxelShapeCache.shape(model);
        if (shape.isEmpty()) return super.getShape(state, level, pos, context);

        BlockPos below = pos.below();
        BlockState support = LightThreadReads.state(level, below);
        if (support.getBlock() instanceof GardenPotBlock) {
            return CropModelShapes.place(shape.bounds(), 0, true, false, false);
        }
        double offset = 0;
        if (support.getBlock() instanceof GardenPlanterBlock) {
            offset = -0.25;
        } else if (support.getBlock() instanceof FarmBlock) {
            VoxelShape soil = support.getCollisionShape(level, below);
            if (!soil.isEmpty()) offset = soil.max(Direction.Axis.Y) - 1;
        }
        return offset == 0 ? shape : shape.move(0, offset, 0);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (!definition.raised() || GardenPotBlock.isPottedPlant(level, pos, state)) return Shapes.empty();
        return getShape(state, level, pos, context);
    }

    @Override
    protected Supplier<Item> getSeedsItem() {
        return seedsItem;
    }

    @Override
    protected Supplier<Item> getCropItem() {
        return cropItem;
    }

    @Override
    protected boolean isInSeason(Level level) {
        return definition.isInSeason(seasonForGrowth());
    }

    @Override
    protected int[] getPhaseDays() {
        return definition.phaseDaysArray();
    }

    @Override
    protected ItemStack getHarvestItem(int quality) {
        Item item = cropItem.get();
        if (item == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(item);
        QualityHelper.setQuality(stack, quality);
        return stack;
    }

    @Override
    protected boolean canRegrow() {
        return definition.regrows();
    }

    @Override
    protected int getRegrowAge() {
        return definition.regrows() ? 1 : 0;
    }

    @Override
    protected int getRegrowDays() {
        return definition.regrowDays();
    }

    @Override
    public String getCropDisplayNameKey() {
        Item item = cropItem.get();
        return item != null ? item.getDescriptionId() : definition.producePath();
    }

    @Override
    protected int getHarvestMinStack() {
        return definition.minHarvest();
    }

    @Override
    protected int getHarvestMaxStack() {
        return definition.maxHarvest();
    }

    @Override
    protected float getHarvestMaxIncreasePerFarmingLevel() {
        return definition.harvestMaxIncreasePerFarmingLevel();
    }

    @Override
    protected double getExtraHarvestChance() {
        return definition.extraHarvestChance();
    }
}
