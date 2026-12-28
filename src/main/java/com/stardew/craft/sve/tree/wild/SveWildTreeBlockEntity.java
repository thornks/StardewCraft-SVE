package com.stardew.craft.sve.tree.wild;

import com.stardew.craft.sve.ModBlockEntities;
import com.stardew.craft.model.AnimatedModel;
import com.stardew.craft.model.ModelAnimation;
import com.stardew.craft.time.StardewTimeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

public final class SveWildTreeBlockEntity extends BlockEntity implements AnimatedModel {
    private SveWildTreeType type = SveWildTreeType.FIR;
    private int lastProcessedDay = -1;
    private int lastShakenDay = Integer.MIN_VALUE;
    private boolean hasSeed;
    private boolean felled;
    private boolean fallComplete;
    private int fallDirection = Direction.NORTH.get2DDataValue();
    private long fallStartedTick;
    static final int SHAKE_TICKS = 16;
    private long shakeStartedTick = -1;
    private boolean shakeAlongX;

    public SveWildTreeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WILD_TREE.get(), pos, state);
        if (state.getBlock() instanceof SveWildTreeBlock tree) type = tree.getType();
        if (state.hasProperty(SveWildTreeBlock.STUMP) && state.getValue(SveWildTreeBlock.STUMP)) {
            felled = true;
            fallComplete = true;
        }
    }

    public SveWildTreeType getTreeType() {
        return getBlockState().getBlock() instanceof SveWildTreeBlock tree ? tree.getType() : type;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SveWildTreeBlockEntity tree) {
        if (tree.felled || state.getValue(SveWildTreeBlock.STUMP)) {
            if (tree.felled && !tree.fallComplete && level instanceof ServerLevel server) {
                long elapsed = level.getGameTime() - tree.fallStartedTick;
                int duration = tree.getTreeType().fallDurationTicks();
                if (elapsed >= duration) {
                    tree.fallComplete = true;
                    if (elapsed <= duration + 1) SveTreeEffects.land(server, tree);
                    tree.syncChanged();
                } else if (elapsed > 0 && elapsed % 2 == 0) {
                    SveTreeEffects.falling(server, tree, (float) elapsed / duration);
                }
            }
            return;
        }
        if (!(level instanceof ServerLevel serverLevel) || level.getGameTime() % 20L != 0L) return;
        int today = absoluteDay();
        if (tree.lastProcessedDay < 0 || today < tree.lastProcessedDay) {
            tree.lastProcessedDay = today;
            tree.rollSeed(serverLevel);
            tree.syncChanged();
            return;
        }
        if (today == tree.lastProcessedDay) return;
        int elapsed = Math.min(1120, today - tree.lastProcessedDay);
        for (int day = 0; day < elapsed; day++) {
            tree.rollSeed(serverLevel);
            if (serverLevel.random.nextFloat() < SveWildTreeType.SEED_SPREAD_CHANCE) {
                SveWildTreeGrowthManager.trySpreadSapling(serverLevel, pos, tree.getTreeType());
            }
        }
        tree.lastProcessedDay = today;
        SveWildTreeBlock.ensureExtensions(serverLevel, pos, tree.getTreeType());
        tree.syncChanged();
    }

    public boolean shake(ServerLevel level, BlockPos pos) {
        return shake(level, pos, Direction.NORTH);
    }

    boolean shake(ServerLevel level, BlockPos pos, Direction facing) {
        if (felled || !SveWildTreeBlock.isLiveTree(getBlockState(), getTreeType())) return false;
        long now = level.getGameTime();
        if (shakeStartedTick >= 0 && now >= shakeStartedTick && now - shakeStartedTick < SHAKE_TICKS) return false;
        shakeStartedTick = now;
        shakeAlongX = facing.getAxis() == Direction.Axis.Z;
        SveTreeEffects.shake(level, pos, getTreeType());

        // Repeated shakes give physical feedback, but never a second seed roll.
        int today = absoluteDay();
        if (lastShakenDay == today) {
            level.sendBlockUpdated(pos, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            return true;
        }
        lastShakenDay = today;
        if (hasSeed) {
            hasSeed = false;
            Block.popResource(level, pos, new ItemStack(getTreeType().seedItem()));
        }
        syncChanged();
        return true;
    }

    public boolean hasSeed() { return hasSeed; }
    public boolean wasShakenToday() { return lastShakenDay == absoluteDay(); }
    public boolean isFelled() { return felled; }
    public boolean isFallComplete() { return fallComplete; }

    public void beginFelling(Direction direction) {
        felled = true;
        fallComplete = false;
        shakeStartedTick = -1;
        fallDirection = direction.get2DDataValue();
        fallStartedTick = level == null ? 0L : level.getGameTime();
        if (level instanceof ServerLevel server) SveTreeEffects.crack(server, worldPosition);
        syncChanged();
    }

    private void rollSeed(ServerLevel level) {
        hasSeed = level.random.nextFloat() < SveWildTreeType.SEED_ON_SHAKE_CHANCE;
    }

    private void syncChanged() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
        }
    }

    private static int absoluteDay() {
        return StardewTimeManager.get().getAbsoluteDay();
    }

    Direction fallDirection() {
        return Direction.from2DDataValue(fallDirection);
    }

    @Override
    public int modelTransitionTicks() {
        // A blend to the zero-scale stump would make a fallen tree shrink back into the log.
        return 0;
    }

    @Override
    public ModelAnimation modelAnimation(boolean moving, float partialTick) {
        if (fallComplete) return ModelAnimation.hold("stump");
        if (!felled && shakeStartedTick < 0) return null;
        long start = felled ? fallStartedTick : shakeStartedTick;
        long elapsed = level == null ? 0 : level.getGameTime() - start;
        double ticks = Math.max(0, elapsed + (double) partialTick);
        if (felled) {
            if (ticks >= getTreeType().fallDurationTicks()) return ModelAnimation.hold("stump");
            return ModelAnimation.at("fall_" + fallDirection().getName(), ticks / 20.0);
        }
        return ticks < SHAKE_TICKS ? ModelAnimation.at(shakeAlongX ? "shake_x" : "shake_z", ticks / 20.0) : null;
    }

    public AABB getRenderBoundingBox() {
        AABB base = new AABB(worldPosition);
        if (fallComplete) return base.inflate(0.75, 0.0, 0.75);
        // While falling, the crown sweeps out horizontally and can dip below the root.
        int height = getTreeType().requiredHeight();
        if (felled) return base.inflate(height, 0.0, height).expandTowards(0, -4, 0).expandTowards(0, height, 0);
        return base.inflate(4.0, 0.0, 4.0).expandTowards(0, height, 0);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Type", getTreeType().id());
        tag.putInt("LastProcessedDay", lastProcessedDay);
        tag.putInt("LastShakenDay", lastShakenDay);
        tag.putBoolean("HasSeed", hasSeed);
        tag.putBoolean("Felled", felled);
        tag.putBoolean("FallComplete", fallComplete);
        tag.putInt("FallDirection", fallDirection);
        tag.putLong("FallStartedTick", fallStartedTick);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        type = SveWildTreeType.byId(tag.getString("Type"));
        lastProcessedDay = tag.contains("LastProcessedDay") ? tag.getInt("LastProcessedDay") : -1;
        lastShakenDay = tag.contains("LastShakenDay") ? tag.getInt("LastShakenDay") : Integer.MIN_VALUE;
        hasSeed = tag.getBoolean("HasSeed");
        felled = tag.getBoolean("Felled")
                || getBlockState().hasProperty(SveWildTreeBlock.STUMP)
                && getBlockState().getValue(SveWildTreeBlock.STUMP);
        fallComplete = tag.contains("FallComplete") ? tag.getBoolean("FallComplete") : felled;
        fallDirection = tag.contains("FallDirection")
                ? tag.getInt("FallDirection")
                : Direction.NORTH.get2DDataValue();
        fallStartedTick = tag.getLong("FallStartedTick");
        shakeStartedTick = tag.contains("ShakeStartedTick") ? tag.getLong("ShakeStartedTick") : -1;
        shakeAlongX = tag.getBoolean("ShakeAlongX");
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        // Ephemeral state travels in the normal block entity update, never in world saves.
        if (!felled && shakeStartedTick >= 0 && level != null && level.getGameTime() - shakeStartedTick < SHAKE_TICKS) {
            tag.putLong("ShakeStartedTick", shakeStartedTick);
            tag.putBoolean("ShakeAlongX", shakeAlongX);
        }
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
