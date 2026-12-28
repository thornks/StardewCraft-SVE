package com.stardew.craft.sve.animal;

import com.stardew.craft.entity.animal.CoopAnimalVariant;
import com.stardew.craft.animal.runtime.LivestockRecord;
import com.stardew.craft.building.runtime.BuildingRecord;
import com.stardew.craft.farm.FarmInstance;
import com.stardew.craft.model.ModelAnimation;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;

public class GooseEntity extends SveFarmAnimalEntity {
    private static final EntityDataAccessor<String> WATER =
            SynchedEntityData.defineId(GooseEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Long> SINCE =
            SynchedEntityData.defineId(GooseEntity.class, EntityDataSerializers.LONG);
    private final GoosePond pond = new GoosePond();
    private static final Ingredient BREED_INGREDIENT = Ingredient.of(
            Items.WHEAT_SEEDS,
            Items.BEETROOT_SEEDS,
            Items.PUMPKIN_SEEDS,
            Items.MELON_SEEDS
    );
    public GooseEntity(EntityType<? extends Animal> entityType, Level level) {
        super(entityType, level);
    }

    @Override
    public CoopAnimalVariant getVariant() {
        return CoopAnimalVariant.DUCK;
    }

    @Override
    protected Ingredient getBreedIngredient() {
        return BREED_INGREDIENT;
    }

    @Override
    protected EntityType<? extends Animal> getOffspringType() {
        return SveAnimalEntities.GOOSE.get();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(WATER, "");
        builder.define(SINCE, 0L);
    }

    void waterPose(String clip) {
        if (clip.equals(entityData.get(WATER))) return;
        entityData.set(WATER, clip);
        entityData.set(SINCE, level().getGameTime());
    }

    public boolean seekWater(ServerLevel level, FarmInstance farm, BuildingRecord home, LivestockRecord animal) {
        return pond.seek(level, this, farm, home, animal);
    }

    public boolean tickWater() {
        return level() instanceof ServerLevel server && pond.tick(server, this);
    }

    public boolean isAfloat(LivestockRecord animal) {
        return pond.controls(this, animal);
    }

    GoosePond pond() { return pond; }

    @Override
    public void travel(Vec3 input) {
        if (!level().isClientSide() && pond.active()) {
            setDeltaMovement(Vec3.ZERO);
            fallDistance = 0;
        } else super.travel(input);
    }

    @Override
    public ModelAnimation modelAnimation(boolean moving, float partialTick) {
        String clip = entityData.get(WATER);
        if (clip.isEmpty()) return super.modelAnimation(moving, partialTick);
        double seconds = (Math.max(0, level().getGameTime() - entityData.get(SINCE)) + partialTick) / 20;
        return switch (clip) {
            case "float", "swim" -> ModelAnimation.loop(clip).withTime(seconds);
            default -> ModelAnimation.at(clip, seconds);
        };
    }
}
