package com.stardew.craft.sve.animal;

import com.stardew.craft.entity.animal.CoopAnimalVariant;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

public class CamelEntity extends SveFarmAnimalEntity {
    private static final Ingredient BREED_INGREDIENT = Ingredient.of(Items.WHEAT);
    public CamelEntity(EntityType<? extends Animal> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public CoopAnimalVariant getVariant() {
        return CoopAnimalVariant.COW;
    }

    @Override
    protected Ingredient getBreedIngredient() {
        return BREED_INGREDIENT;
    }

    @Override
    protected EntityType<? extends Animal> getOffspringType() {
        return SveAnimalEntities.CAMEL.get();
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return false;
    }

    @Override
    public boolean canMate(Animal otherAnimal) {
        return false;
    }

    public boolean canReachGrass(ServerLevel level, BlockPos patch) {
        if (blockPosition().getY() != patch.getY() || !level.hasChunkAt(patch)) return false;
        var target = patch.getBottomCenter();
        double reach = isBaby() ? 1.04 : 1.58;
        if (position().distanceToSqr(target) > reach * reach) return false;
        var hit = level.clip(new ClipContext(position().add(0, .45, 0), target.add(0, .25, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(patch);
    }
}
