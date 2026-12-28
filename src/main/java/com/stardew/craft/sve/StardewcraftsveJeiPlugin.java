package com.stardew.craft.sve;

import com.stardew.craft.integration.jei.ArtisanJeiRecipe;
import com.stardew.craft.integration.jei.ArtisanRecipeCategory;
import com.stardew.craft.integration.jei.MachineJeiRegistry;
import com.stardew.craft.item.IStardewItem;
import com.stardew.craft.item.StardewQualityItem;
import com.stardew.craft.item.artisan.ArtisanDrinkItem;
import com.stardew.craft.item.artisan.ArtisanRecipeDataManager;
import com.stardew.craft.item.artisan.PreserveType;
import com.stardew.craft.item.artisan.PreservesItem;
import com.stardew.craft.item.artisan.SmokedFishItem;
import com.stardew.craft.item.quality.QualityHelper;
import com.stardew.craft.production.MachineProductionData;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

@JeiPlugin
public final class StardewcraftsveJeiPlugin implements IModPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("stardewcraftsve/jei");
    private static final int[] QUALITY_LEVELS = {
            QualityHelper.NORMAL,
            QualityHelper.SILVER,
            QualityHelper.GOLD,
            QualityHelper.IRIDIUM
    };

    public static final ResourceLocation PLUGIN_ID =
            ResourceLocation.fromNamespaceAndPath(StardewcraftsveMod.MODID, "jei_plugin");

    // The archive groups rows by base item, so source-specific roe still needs real JEI slots.
    // Own this one category; 0.7.1 no longer registers the old per-machine recipe types.
    private static final ResourceLocation JAR_ID = ResourceLocation.fromNamespaceAndPath("stardewcraft", "preserves_jar");
    private static final MachineJeiRegistry.Machine PRESERVES_JAR = new MachineJeiRegistry.Machine(
            JAR_ID, JAR_ID, RecipeType.create(StardewcraftsveMod.MODID, "machine/aged_roe", ArtisanJeiRecipe.class),
            MachineJeiRegistry.Layout.STANDARD, true);

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_ID;
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        registration.addRecipeCategories(new ArtisanRecipeCategory(
                registration.getJeiHelpers().getGuiHelper(), PRESERVES_JAR,
                ArtisanRecipeCategory.itemStack(JAR_ID.toString())));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(PRESERVES_JAR.recipeType(), buildSveRoeRecipes());

        registration.addItemStackInfo(
                List.of(new ItemStack(ModItems.JOJA_BERRY_STARTER.get()),
                        new ItemStack(ModItems.JOJA_VEGGIE_SEEDS.get())),
                Component.translatable("jei.stardewcraftsve.joja_seeds.purchase")
        );
        registration.addItemStackInfo(
                List.of(new ItemStack(ModItems.FIR_CONE.get())),
                Component.translatable("jei.stardewcraftsve.fir_cone.growth")
        );
        registration.addItemStackInfo(
                List.of(new ItemStack(ModItems.BIRCH_SEED.get())),
                Component.translatable("jei.stardewcraftsve.birch_seed.growth")
        );
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalyst(
                ArtisanRecipeCategory.itemStack(JAR_ID.toString()), PRESERVES_JAR.recipeType());
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registerQualitySubtypes(registration, ModItems.ITEMS.getEntries());
        registerQualitySubtypes(registration, ModItems.SMOKED_FISH_ITEMS.getEntries());
        registerQualitySubtypes(registration, ModItems.STARDEWCRAFT_ITEMS.getEntries());
        registerQualitySubtypes(registration, ModItems.ARTISAN_ITEMS.getEntries());
    }

    @Override
    public void registerExtraIngredients(IExtraIngredientRegistration registration) {
        List<ItemStack> extras = new ArrayList<>();
        addQualityVariants(extras, ModItems.ITEMS.getEntries());
        addQualityVariants(extras, ModItems.SMOKED_FISH_ITEMS.getEntries());
        addQualityVariants(extras, ModItems.STARDEWCRAFT_ITEMS.getEntries());
        addQualityVariants(extras, ModItems.ARTISAN_ITEMS.getEntries());
        for (SveRoePair pair : buildSveRoePairs()) {
            extras.add(pair.roe());
            extras.add(pair.agedRoe());
        }
        if (!extras.isEmpty()) {
            registration.addExtraItemStacks(extras);
        }
    }

    private static List<ArtisanJeiRecipe> buildSveRoeRecipes() {
        ArtisanRecipeDataManager.Recipe definition = ArtisanRecipeDataManager
                .getRecipes(PRESERVES_JAR.id().toString())
                .stream()
                .filter(recipe -> recipe.preserveType() == PreserveType.AGED_ROE)
                .findFirst()
                .orElse(null);
        if (definition == null) {
            LOGGER.warn("Cannot register SVE roe recipes: aged roe definition is missing");
            return List.of();
        }

        List<ArtisanJeiRecipe> recipes = new ArrayList<>();
        for (SveRoePair pair : buildSveRoePairs()) {
            ItemStack input = pair.roe();
            input.setCount(Math.max(1, definition.consumeCount()));
            ItemStack output = pair.agedRoe();
            output.setCount(Math.max(1, definition.outputCount()));
            recipes.add(new ArtisanJeiRecipe(
                    ResourceLocation.fromNamespaceAndPath(
                            StardewcraftsveMod.MODID, "jei/preserves_jar/roe/" + pair.fishId()),
                    PRESERVES_JAR,
                    List.of(new ArtisanJeiRecipe.Input(
                            List.of(input), Math.max(1, definition.consumeCount()), false)),
                    List.of(new ArtisanJeiRecipe.Output(
                            List.of(output), output.getCount(), output.getCount(), 1.0D)),
                    MachineProductionData.minutes(JAR_ID.toString(), definition.minutes()),
                    definition.keepInputQuality(),
                    definition.outputQuality()
            ));
        }
        return List.copyOf(recipes);
    }

    private static List<SveRoePair> buildSveRoePairs() {
        List<SveRoePair> pairs = new ArrayList<>();
        for (String fishId : SveFishData.SVE_FISH) {
            Item fishItem = item(StardewcraftsveMod.MODID, fishId);
            if (fishItem == Items.AIR) {
                continue;
            }
            ItemStack fish = new ItemStack(fishItem);
            ItemStack roe = new ItemStack(com.stardew.craft.item.ModItems.ROE.get());
            ItemStack agedRoe = new ItemStack(com.stardew.craft.item.ModItems.AGED_ROE.get());
            PreservesItem.createFlavored(PreserveType.ROE, fish, roe);
            PreservesItem.createFlavored(PreserveType.AGED_ROE, fish, agedRoe);
            pairs.add(new SveRoePair(fishId, roe, agedRoe));
        }
        return List.copyOf(pairs);
    }

    private static List<ItemStack> qualityStacks(Item item) {
        List<ItemStack> stacks = new ArrayList<>(QUALITY_LEVELS.length);
        for (int quality : QUALITY_LEVELS) {
            stacks.add(QualityHelper.createWithQuality(new ItemStack(item), quality));
        }
        return List.copyOf(stacks);
    }

    private static void addQualityVariants(
            List<ItemStack> extras,
            Iterable<? extends DeferredHolder<Item, ? extends Item>> holders
    ) {
        for (DeferredHolder<Item, ? extends Item> holder : holders) {
            Item item = holder.get();
            if (isQualityItem(item)) {
                extras.addAll(qualityStacks(item));
            }
        }
    }

    private static void registerQualitySubtypes(
            ISubtypeRegistration registration,
            Iterable<? extends DeferredHolder<Item, ? extends Item>> holders
    ) {
        for (DeferredHolder<Item, ? extends Item> holder : holders) {
            Item item = holder.get();
            if (isQualityItem(item)) {
                registration.registerSubtypeInterpreter(
                        item, QualityDisplaySubtypeInterpreter.INSTANCE);
            }
        }
    }

    private static Item item(String namespace, String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, path);
        return BuiltInRegistries.ITEM.containsKey(id) ? BuiltInRegistries.ITEM.get(id) : Items.AIR;
    }

    private static boolean isQualityItem(Item item) {
        if (item instanceof ArtisanDrinkItem drink) return drink.supportsQuality();
        if (item instanceof SmokedFishItem) {
            return true;
        }
        if (!(item instanceof IStardewItem stardew)) {
            return false;
        }
        if (item instanceof StardewQualityItem qualityItem && qualityItem.supportsQuality()) {
            return true;
        }
        return "stardewcraft.type.fish".equals(stardew.getItemTypeKey());
    }

    private static final class QualityDisplaySubtypeInterpreter
            implements ISubtypeInterpreter<ItemStack> {
        private static final QualityDisplaySubtypeInterpreter INSTANCE =
                new QualityDisplaySubtypeInterpreter();

        @Override
        public Object getSubtypeData(ItemStack stack, UidContext context) {
            return context == UidContext.Ingredient
                    ? Integer.valueOf(QualityHelper.getQuality(stack))
                    : null;
        }

        @Override
        public String getLegacyStringSubtypeInfo(ItemStack stack, UidContext context) {
            return context == UidContext.Ingredient
                    ? String.valueOf(QualityHelper.getQuality(stack))
                    : "";
        }
    }

    private record SveRoePair(String fishId, ItemStack roe, ItemStack agedRoe) {
        private SveRoePair {
            roe = roe.copy();
            agedRoe = agedRoe.copy();
        }

        @Override
        public ItemStack roe() {
            return roe.copy();
        }

        @Override
        public ItemStack agedRoe() {
            return agedRoe.copy();
        }
    }
}
