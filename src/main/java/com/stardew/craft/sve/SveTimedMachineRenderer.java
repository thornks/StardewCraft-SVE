package com.stardew.craft.sve;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.stardew.craft.client.model.nativebb.BlockbenchFrame;
import com.stardew.craft.client.render.StardewGeoBlockRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** The body rotates with the block, while a finished item's bubble always faces the camera. */
final class SveTimedMachineRenderer<T extends SveTimedMachineBlockEntity> extends StardewGeoBlockRenderer<T> {
    private static final ResourceLocation BUBBLE_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            "stardewcraft", "textures/gui/bubble.png");

    SveTimedMachineRenderer(String id) {
        super(new SveTimedMachineGeoModel<>(id));
    }

    @Override
    public AABB getRenderBoundingBox(T machine) {
        // Includes the full billboard even at the top of a chunk section.
        return new AABB(machine.getBlockPos()).inflate(0.30, 0, 0.30).expandTowards(0, 1.30, 0);
    }

    @Override
    protected void renderExtras(T machine, BlockbenchFrame frame, PoseStack poseStack,
                                MultiBufferSource bufferSource, float partialTick, int packedLight, int packedOverlay) {
        if (!machine.isReady() || machine.getLevel() == null) return;
        ItemStack product = machine.getDisplayProduct();
        if (product.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        // StardewGeoBlockRenderer has already translated to the block centre
        // and scaled Blockbench units by 1/16. Express the bubble in those
        // model units so its world-space size remains stable.
        poseStack.translate(0.0, 1.425 * 16.0, 0.0);
        Direction facing = machine.getBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                ? machine.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING)
                : Direction.NORTH;
        switch (facing) {
            case SOUTH -> poseStack.mulPose(Axis.YP.rotationDegrees(-180.0F));
            case WEST -> poseStack.mulPose(Axis.YP.rotationDegrees(-90.0F));
            case EAST -> poseStack.mulPose(Axis.YP.rotationDegrees(-270.0F));
            default -> { }
        }
        poseStack.mulPose(Minecraft.getInstance().getEntityRenderDispatcher().cameraOrientation());

        float width = 0.625F * 16.0F;
        float height = 0.75F * 16.0F;
        float left = -width / 2.0F;
        float right = width / 2.0F;
        VertexConsumer bubble = bufferSource.getBuffer(RenderType.entityTranslucent(BUBBLE_TEXTURE));
        var pose = poseStack.last().pose();

        bubble.addVertex(pose, left, height, 0).setColor(255, 255, 255, 255).setUv(0, 0)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        bubble.addVertex(pose, right, height, 0).setColor(255, 255, 255, 255).setUv(1, 0)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        bubble.addVertex(pose, right, 0, 0).setColor(255, 255, 255, 255).setUv(1, 1)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);
        bubble.addVertex(pose, left, 0, 0).setColor(255, 255, 255, 255).setUv(0, 1)
                .setOverlay(packedOverlay).setLight(packedLight).setNormal(0, 0, 1);

        float itemScale = 0.4375F * 16.0F;
        poseStack.pushPose();
        poseStack.translate(0, height - 0.09375F * 16.0F - itemScale / 2.0F, 0.001F * 16.0F);
        poseStack.scale(itemScale, itemScale, 0.001F);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                product, ItemDisplayContext.GUI, packedLight, OverlayTexture.NO_OVERLAY,
                poseStack, bufferSource, machine.getLevel(), 0);
        poseStack.popPose();
        poseStack.popPose();
    }
}
