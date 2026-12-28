package com.stardew.craft.sve.tree;

import com.mojang.blaze3d.vertex.PoseStack;
import com.stardew.craft.client.model.nativebb.BlockbenchFrame;
import com.stardew.craft.client.render.StardewGeoBlockRenderer;
import com.stardew.craft.item.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;

public class SveFruitTreeBlockEntityRenderer extends StardewGeoBlockRenderer<SveFruitTreeBlockEntity> {
    private final ItemRenderer items;

    public SveFruitTreeBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        super(new SveFruitTreeGeoModel());
        items = context.getItemRenderer();
    }

    @Override
    protected void renderExtras(SveFruitTreeBlockEntity tree, BlockbenchFrame frame, PoseStack pose,
                                MultiBufferSource buffers, float partialTick, int light, int overlay) {
        if (tree.getLightningDays() == 0 || tree.getFruitCount() == 0) return;
        ItemStack coal = ModItems.COAL.get().getDefaultInstance();
        int visible = SveFruitTreeGeoModel.visibleFruitCount(tree);
        var facing = Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation();
        var bones = frame.model().bones();
        for (int i = 0; i < visible; i++) {
            String name = SveFruitTreeGeoModel.fruitBone(i);
            float[] origin = null;
            for (var bone : bones) {
                if (bone.name().equals(name)) {
                    origin = bone.origin();
                    break;
                }
            }
            if (origin == null) continue;
            pose.pushPose();
            // Use the actual hanging-fruit anchors. Generic trunk offsets hide coal inside the canopy.
            // The fruit parent is hidden while scorched, so use the bind pose rather than its zero matrix.
            pose.translate(origin[0], origin[1] - 5, origin[2]);
            pose.mulPose(facing);
            pose.scale(10, 10, 10);
            items.renderStatic(coal, ItemDisplayContext.NONE, light, overlay, pose, buffers, tree.getLevel(), i);
            pose.popPose();
        }
    }

    @Override
    public AABB getRenderBoundingBox(SveFruitTreeBlockEntity tree) {
        return tree.getRenderBoundingBox();
    }
}
