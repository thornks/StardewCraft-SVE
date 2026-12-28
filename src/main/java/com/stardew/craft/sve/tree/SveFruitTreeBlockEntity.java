package com.stardew.craft.sve.tree;

import com.stardew.craft.api.v1.agriculture.StardewAgricultureDataApi;
import com.stardew.craft.api.v1.agriculture.StardewTreeData;
import com.stardew.craft.farming.SeasonLocationRules;
import com.stardew.craft.item.ModItems;
import com.stardew.craft.item.quality.QualityHelper;
import com.stardew.craft.model.AnimatedModel;
import com.stardew.craft.sound.ModSounds;
import com.stardew.craft.sve.ModBlockEntities;
import com.stardew.craft.time.StardewTimeManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;

public class SveFruitTreeBlockEntity extends BlockEntity implements AnimatedModel {
    private static final String TAG_TYPE = "Type";
    private static final String TAG_FRUIT_COUNT = "FruitCount";
    private static final String TAG_DAYS_SINCE_MATURE = "DaysSinceMature";
    private static final String TAG_LAST_PROCESSED_DAY = "LastProcessedDay";
    private static final String TAG_LIGHTNING_DAYS = "LightningDays";
    static final Vec3[] FRUIT_OFFSETS = {
            new Vec3(-1, .25, 0), new Vec3(1, .25, -.5), new Vec3(0, .25, .65)
    };

    private SveFruitTreeType type = SveFruitTreeType.PEAR;
    private int fruitCount;
    private int daysSinceMature;
    private int lastProcessedDay = -1;
    private int lightningDays;

    public SveFruitTreeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.FRUIT_TREE.get(), pos, state);
        if (state.getBlock() instanceof SveFruitTreeBlock treeBlock) {
            type = treeBlock.getType();
        }
    }

    public SveFruitTreeType getFruitTreeType() {
        if (getBlockState().getBlock() instanceof SveFruitTreeBlock treeBlock) {
            return treeBlock.getType();
        }
        return type;
    }

    public int getFruitCount() {
        return fruitCount;
    }

    public int getMaxStoredFruit() {
        StardewTreeData data = resolvePublicData();
        return data == null ? SveFruitTreeType.MAX_FRUIT : data.maxStoredProduct();
    }

    public int getDaysSinceMature() {
        return daysSinceMature;
    }

    public int getCurrentFruitQuality() {
        return getFruitQuality();
    }

    public int getLightningDays() {
        return lightningDays;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) SveFruitTreeLightning.track(server, worldPosition);
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel server) SveFruitTreeLightning.forget(server, worldPosition);
        super.onChunkUnloaded();
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) SveFruitTreeLightning.forget(server, worldPosition);
        super.setRemoved();
    }

    void setNewlyMature(SveFruitTreeType type, int maturityDay, int today) {
        this.type = type;
        fruitCount = 0;
        lightningDays = 0;
        daysSinceMature = Math.max(0, today - maturityDay);
        lastProcessedDay = today;
        if (level instanceof ServerLevel server) {
            produce(server, maturityDay, daysSinceMature + 1);
            SveFruitTreeLightning.track(server, worldPosition);
        }
        syncChanged();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SveFruitTreeBlockEntity tree) {
        if (level instanceof ServerLevel server && level.getGameTime() % 20L == 0L) {
            tree.catchUp(server);
        }
    }

    // Also settle before interaction: the first click or bolt after a chunk loads can precede its tick.
    private void catchUp(ServerLevel server) {
        int today = absoluteDay();
        if (lastProcessedDay == today) return;
        if (lastProcessedDay >= 0 && today > lastProcessedDay) {
            int days = today - lastProcessedDay;
            daysSinceMature = Math.clamp((long) daysSinceMature + days, 0, Integer.MAX_VALUE);
            produce(server, lastProcessedDay + 1, days);
            SveFruitTreeBlock.ensureExtensions(server, worldPosition, getFruitTreeType());
        }
        lastProcessedDay = today;
        syncChanged();
    }

    private void produce(ServerLevel server, int firstDay, int days) {
        StardewTreeData data = resolvePublicData();
        int daily = data == null ? 1 : data.productCount();
        int limit = data == null ? SveFruitTreeType.MAX_FRUIT : data.maxStoredProduct();
        var stock = new SveFruitTreeRules.Stock(fruitCount, lightningDays).advance(firstDay, days,
                SeasonLocationRules.seedsIgnoreSeasonsHere(server, worldPosition),
                season -> SveFruitTreeRules.bearsIn(getFruitTreeType(), data, season), daily, limit);
        fruitCount = stock.count();
        lightningDays = stock.lightningDays();
    }

    public void advanceOneDayForDebug(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return;
        catchUp(server);
        if (daysSinceMature < Integer.MAX_VALUE) daysSinceMature++;
        produce(server, absoluteDay(), 1);
        SveFruitTreeBlock.ensureExtensions(server, pos, getFruitTreeType());
        syncChanged();
    }

    void strikeByLightning(ServerLevel server) {
        catchUp(server);
        if (fruitCount > 0) {
            Block.popResource(server, worldPosition, new ItemStack(ModItems.COAL.get(), fruitCount));
            fruitCount = 0;
        }
        lightningDays = SveFruitTreeRules.Stock.RECOVERY_DAYS;
        syncChanged();
    }

    public boolean harvestFruit(Player player) {
        if (!(level instanceof ServerLevel server)) return false;
        catchUp(server);
        if (fruitCount <= 0) return false;
        int before = fruitCount;
        ItemStack product = createHarvestStack(1);
        Vec3 crown = Vec3.atBottomCenterOf(worldPosition.above(getFruitTreeType().trunkTopY()));
        for (int index = 0; index < before; index++) {
            Vec3 start = crown.add(FRUIT_OFFSETS[index % FRUIT_OFFSETS.length]);
            ItemEntity drop = new ItemEntity(server, start.x, start.y, start.z, product.copy());
            if (!server.noCollision(drop, drop.getBoundingBox())) {
                drop.setPos(player.position().add(0, .5, 0));
            }
            Vec3 toward = player.position().subtract(drop.position()).multiply(1, 0, 1).normalize();
            drop.setDeltaMovement(toward.scale(.12).add(0, .06, 0));
            drop.setDefaultPickUpDelay();
            if (!server.addFreshEntity(drop)) break;
            fruitCount--;
        }
        if (fruitCount == before) return false;
        server.playSound(null, worldPosition, ModSounds.LEAFRUSTLE.get(), SoundSource.BLOCKS, .8F, 1F);
        syncChanged();
        return true;
    }

    public void dropStoredFruit(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) catchUp(server);
        if (fruitCount <= 0) {
            return;
        }
        Block.popResource(level, pos, createHarvestStack(fruitCount));
        fruitCount = 0;
        setChanged();
    }

    private ItemStack createHarvestStack(int count) {
        if (lightningDays > 0) return new ItemStack(ModItems.COAL.get(), count);
        StardewTreeData data = resolvePublicData();
        net.minecraft.world.item.Item fruit = data == null
                ? getFruitTreeType().fruitItem()
                : BuiltInRegistries.ITEM.get(data.product());
        if (fruit == Items.AIR) {
            fruit = getFruitTreeType().fruitItem();
        }
        ItemStack stack = new ItemStack(fruit, count);
        QualityHelper.setQuality(stack, getFruitQuality());
        return stack;
    }

    @Nullable
    private StardewTreeData resolvePublicData() {
        return level == null
                ? null
                : StardewAgricultureDataApi.tree(level, worldPosition, getBlockState());
    }

    private int getFruitQuality() {
        if (lightningDays > 0 || daysSinceMature < SveFruitTreeType.QUALITY_STEP_DAYS) {
            return QualityHelper.NORMAL;
        }
        if (daysSinceMature >= SveFruitTreeType.QUALITY_STEP_DAYS * 3) {
            return QualityHelper.IRIDIUM;
        }
        if (daysSinceMature >= SveFruitTreeType.QUALITY_STEP_DAYS * 2) {
            return QualityHelper.GOLD;
        }
        return QualityHelper.SILVER;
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

    public AABB getRenderBoundingBox() {
        return new AABB(worldPosition).inflate(2.65, 0, 2.65).expandTowards(0, 5.25, 0);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString(TAG_TYPE, getFruitTreeType().id());
        tag.putInt(TAG_FRUIT_COUNT, fruitCount);
        tag.putInt(TAG_DAYS_SINCE_MATURE, daysSinceMature);
        tag.putInt(TAG_LAST_PROCESSED_DAY, lastProcessedDay);
        tag.putInt(TAG_LIGHTNING_DAYS, lightningDays);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        type = SveFruitTreeType.byId(tag.getString(TAG_TYPE));
        fruitCount = Math.max(0, tag.getInt(TAG_FRUIT_COUNT));
        daysSinceMature = Math.max(0, tag.getInt(TAG_DAYS_SINCE_MATURE));
        lastProcessedDay = tag.contains(TAG_LAST_PROCESSED_DAY) ? tag.getInt(TAG_LAST_PROCESSED_DAY) : -1;
        lightningDays = Math.clamp(tag.getInt(TAG_LIGHTNING_DAYS), 0, SveFruitTreeRules.Stock.RECOVERY_DAYS);
    }

    @Override
    public CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
