package com.stardew.craft.sve;

import com.stardew.craft.block.cooking.CookingPlacedFoodBlock;
import com.stardew.craft.block.shape.ModelVoxelShapeCache;
import com.stardew.craft.block.shape.StateShapeCache;
import com.stardew.craft.blockentity.CookingPlacedFoodBlockEntity;
import com.stardew.craft.blockentity.ModBlockEntities;
import com.stardew.craft.item.artisan.PlaceableArtisanDrinkItem;
import com.stardew.craft.item.cooking.CookingDishItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Use the host's serving, consumption and retrieval logic, but register SVE models under SVE IDs. */
public final class SvePlacedFoodBlock extends CookingPlacedFoodBlock {
    private static final Map<String, DeferredBlock<SvePlacedFoodBlock>> SERVINGS = new LinkedHashMap<>();
    private final ResourceLocation item;
    private final StateShapeCache<Direction, VoxelShape> shapes = new StateShapeCache<>();

    private SvePlacedFoodBlock(String path) {
        super(path, Properties.of().mapColor(MapColor.COLOR_BROWN).pushReaction(PushReaction.DESTROY)
                .sound((path.endsWith("_wine") || path.endsWith("_juice") || path.equals("birch_syrup")) ? SoundType.GLASS : SoundType.WOOD)
                .noCollission().noOcclusion().instabreak());
        item = ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, path);
    }

    static void register(DeferredRegister.Blocks blocks, IEventBus bus) {
        for (String path : SveItemCatalog.PLACED_FOOD) {
            SERVINGS.put(path, blocks.register("placed_food_" + path, () -> new SvePlacedFoodBlock(path)));
        }
        bus.addListener(SvePlacedFoodBlock::addServingBlocks);
    }

    private static void addServingBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(ModBlockEntities.PLACED_COOKING_FOOD.get(),
                SERVINGS.values().stream().map(DeferredBlock::get).toArray(Block[]::new));
    }

    static SvePlacedFoodBlock forPath(String path) {
        return SERVINGS.get(path).get();
    }

    @Nullable
    public static SvePlacedFoodBlock forStack(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof CookingDishItem
                || stack.getItem() instanceof PlaceableArtisanDrinkItem)) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!StardewcraftsveMod.MODID.equals(id.getNamespace())) return null;
        var block = SERVINGS.get(id.getPath());
        return block == null ? null : block.get();
    }

    @Override
    public String getDescriptionId() {
        return item.toLanguageKey("item");
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        var shape = shapes.get(state.getValue(FACING), direction -> ModelVoxelShapeCache.variantShape(
                BuiltInRegistries.BLOCK.getKey(this).toString(), "facing=" + direction.getSerializedName()));
        return shape.isEmpty() ? super.getShape(state, level, pos, context) : shape;
    }

    @Override
    public CookingPlacedFoodBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        var food = new CookingPlacedFoodBlockEntity(pos, state);
        // /setblock and structure placement skip setPlacedBy; the host fallback assumes its own namespace.
        food.setStoredFood(new ItemStack(BuiltInRegistries.ITEM.get(item)));
        return food;
    }

    private ItemStack serving(@Nullable BlockEntity entity) {
        if (entity instanceof CookingPlacedFoodBlockEntity food) {
            var stack = food.getStoredFood();
            if (!stack.isEmpty()) return stack;
        }
        return new ItemStack(BuiltInRegistries.ITEM.get(item));
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(serving(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY)));
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult hit, LevelReader level, BlockPos pos, Player player) {
        return serving(level.getBlockEntity(pos));
    }
}
