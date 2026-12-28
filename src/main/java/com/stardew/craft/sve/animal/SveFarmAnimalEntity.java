package com.stardew.craft.sve.animal;

import com.stardew.craft.animal.data.AnimalWorldData;
import com.stardew.craft.animal.model.AnimalBuildingRecord;
import com.stardew.craft.animal.model.FarmAnimalRecord;
import com.stardew.craft.animal.runtime.LivestockRecord;
import com.stardew.craft.animal.runtime.LivestockWorldData;
import com.stardew.craft.animal.runtime.LivestockHomes;
import com.stardew.craft.animal.runtime.LivestockEntity;
import com.stardew.craft.animal.rule.AnimalParityRules;
import com.stardew.craft.building.runtime.BuildingRecord;
import com.stardew.craft.building.runtime.BuildingWorldData;
import com.stardew.craft.entity.animal.BaseCoopAnimalEntity;
import com.stardew.craft.model.ModelAnimation;
import com.stardew.craft.sve.mixin.LivestockOutdoorsInvoker;
import com.stardew.craft.time.StardewTimeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.Level;

public abstract class SveFarmAnimalEntity extends BaseCoopAnimalEntity {
    private static final EntityDataAccessor<Long> REST =
            SynchedEntityData.defineId(SveFarmAnimalEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> EATING =
            SynchedEntityData.defineId(SveFarmAnimalEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> PET =
            SynchedEntityData.defineId(SveFarmAnimalEntity.class, EntityDataSerializers.LONG);
    private final SveAnimalMotion motion = new SveAnimalMotion();
    private boolean livestockProjection;
    private boolean passingDoor;
    private int nextCall;

    protected SveFarmAnimalEntity(EntityType<? extends Animal> entityType, Level level) {
        super(entityType, level);
        setPathfindingMalus(PathType.WATER, -1);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(REST, 0L);
        builder.define(EATING, -1L);
        builder.define(PET, -1L);
    }

    @Override
    public void tick() {
        boolean narrow = LivestockOutdoorsInvoker.sve$nearOpenDoor(level(), blockPosition());
        if (narrow != passingDoor) {
            passingDoor = narrow;
            refreshDimensions();
        }
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            motion.move(getX(), getZ(), this instanceof CamelEntity, isBaby());
            return;
        }
        if (isRemoved()) return;
        long now = server.getGameTime();
        if (tickCount <= 1 || (tickCount + getId()) % 10 == 0) {
            boolean asleep = resolveSleeping(server);
            if (asleep != isSveSleeping()) {
                long onset = tickCount <= 1 ? SveAnimalMotion.ASLEEP_ON_LOAD : now + 1;
                entityData.set(REST, asleep ? onset : -(now + 1));
                setGrazing(false);
                entityData.set(PET, -1L);
                if (tickCount > 1 && this instanceof CamelEntity) {
                    playSound(asleep ? SoundEvents.CAMEL_SIT : SoundEvents.CAMEL_STAND, .42F, isBaby() ? 1.23F : 1F);
                }
            }
        }
        if (!livestockProjection && isPlayingEatAnimation() && entityData.get(EATING) < 0) {
            setGrazing(true);
        }
        if (entityData.get(EATING) >= 0 && !isSveEating() && (livestockProjection || !isPlayingEatAnimation())) {
            setGrazing(false);
        }
        if (tickCount >= nextCall) {
            nextCall = tickCount + 480 + getRandom().nextInt(720);
            if (tickCount > 1 && !isSveSleeping() && !isSveEating() && !isEmoteActive()
                    && !AnimalParityRules.shouldSleep(StardewTimeManager.get().getCurrentTime())) {
                playSound(this instanceof CamelEntity ? SveAnimalSounds.CAMEL.get() : SveAnimalSounds.GOOSE.get(),
                        .42F, .95F + getRandom().nextFloat() * .1F);
            }
        }
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        EntityDimensions body = getType().getDimensions().scale(isBaby() ? .65F : 1F);
        return passingDoor ? LivestockOutdoorsInvoker.sve$doorwayBody(body) : body;
    }

    @Override
    public void push(Entity other) {
        if (passingDoor && (other instanceof LivestockEntity || other instanceof SveFarmAnimalEntity)) return;
        super.push(other);
    }

    @Override
    public boolean canBeLeashed() {
        return !livestockProjection && super.canBeLeashed();
    }

    public final boolean isSveSleeping() {
        return entityData.get(REST) > 0;
    }

    public final boolean isSveEating() {
        long start = entityData.get(EATING);
        return start >= 0 && level().getGameTime() - start < SveAnimalMotion.BITE_TICKS;
    }

    public final void setGrazing(boolean active) {
        if (!active) entityData.set(EATING, -1L);
        else if (!isSveEating()) entityData.set(EATING, level().getGameTime());
    }

    public final void reactToPet() {
        entityData.set(PET, level().getGameTime());
        nextCall = Math.max(nextCall, tickCount + 280);
    }

    /** Top of the animated head during petting in blocks, before the heart icon's half-height. */
    public final double petHeadHeight() {
        return this instanceof CamelEntity ? (isBaby() ? 1.78 : 2.72) : (isBaby() ? .79 : 1.14);
    }

    @Override
    public boolean isEmoteActive() {
        return getCurrentEmoteFrameIndex() >= 0;
    }

    @Override
    public int getCurrentEmoteFrameIndex() {
        long start = entityData.get(PET);
        return start < 0 ? super.getCurrentEmoteFrameIndex()
                : SveAnimalMotion.heartFrame(level().getGameTime() - start);
    }

    @Override
    public int modelTransitionTicks() { return 2; }

    @Override
    public ModelAnimation modelAnimation(boolean moving, float partialTick) {
        return motion.sample(this instanceof CamelEntity, getUUID().hashCode(), level().getGameTime(), partialTick,
                entityData.get(REST), entityData.get(EATING), entityData.get(PET));
    }

    @Override
    public void playSound(SoundEvent sound, float volume, float pitch) {
        if (isBaby()) {
            if (sound == SveAnimalSounds.GOOSE.get()) sound = SveAnimalSounds.GOSLING.get();
            if (sound == SveAnimalSounds.CAMEL.get()) sound = SveAnimalSounds.CALF.get();
        }
        super.playSound(sound, volume, pitch);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        if (isSveSleeping() || isInWater() || state.liquid()) return;
        boolean camel = this instanceof CamelEntity;
        playSound(camel ? SoundEvents.CAMEL_STEP : SoundEvents.CHICKEN_STEP,
                camel ? .18F : .12F, (isBaby() ? 1.22F : .9F) + getRandom().nextFloat() * .1F);
    }

    public void playBiteSound() {
        boolean camel = this instanceof CamelEntity;
        playSound(camel ? SoundEvents.CAMEL_EAT : SoundEvents.GRASS_BREAK,
                camel ? .45F : .32F, (isBaby() ? 1.23F : 1F) + getRandom().nextFloat() * .1F);
    }

    /** Called by StardewCraft's LivestockProjection when this entity is a
     * projection of the data-driven livestock runtime rather than a legacy
     * FarmAnimalRecord entity. */
    @Override
    public void bindLivestockProjection() {
        super.bindLivestockProjection();
        livestockProjection = true;
    }

    private boolean resolveSleeping(ServerLevel level) {
        if (!AnimalParityRules.shouldSleep(StardewTimeManager.get().getCurrentTime())) {
            return false;
        }

        // Livestock projections deliberately use managedAnimalId == 0 and are
        // controlled by LivestockBrain. Resolve their authoritative record by
        // entity UUID and only show the sleeping state while the animal is
        // actually inside its current building. A projection can remain in the
        // world for a short time while a building is moved or removed; treating
        // every such entity as asleep caused outdoor animals to use the sleep
        // pose and made the client disagree with the livestock brain.
        if (livestockProjection) {
            LivestockRecord animal = LivestockWorldData.get(level.getServer()).find(getUUID());
            if (animal == null) {
                return false;
            }
            BuildingRecord home = BuildingWorldData.get(level.getServer()).find(animal.home());
            return home != null
                    && home.dimension().equals(level.dimension().location())
                    && home.phase() != BuildingRecord.Phase.MISSING
                    && LivestockHomes.accepts(home)
                    && LivestockHomes.bounds(home).contains(blockPosition());
        }

        if (getManagedAnimalId() <= 0L) {
            return false;
        }

        AnimalWorldData worldData = AnimalWorldData.get(level);
        FarmAnimalRecord record = worldData.getAnimal(getManagedAnimalId()).orElse(null);
        if (record == null) {
            return false;
        }
        AnimalBuildingRecord building = worldData.getBuilding(record.buildingId()).orElse(null);
        return building != null && building.isInBounds(blockPosition());
    }
}
