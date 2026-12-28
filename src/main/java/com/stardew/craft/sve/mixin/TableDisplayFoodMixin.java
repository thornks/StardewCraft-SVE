package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.stardew.craft.blockentity.TableDisplayBlockEntity;
import com.stardew.craft.client.render.TableDisplayBlockEntityRenderer;
import com.stardew.craft.sve.SvePlacedFoodBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SC has resolved the display item, table centre and cloth height and handled special stands by this point. */
@Mixin(value = TableDisplayBlockEntityRenderer.class, remap = false)
public abstract class TableDisplayFoodMixin {
    @Inject(method = "render(Lcom/stardew/craft/blockentity/TableDisplayBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
            at = @At(value = "INVOKE", target = "Lcom/stardew/craft/client/render/TableDisplayBlockEntityRenderer;uprightTallDecor(Lnet/minecraft/world/item/ItemStack;)Lcom/stardew/craft/block/decor/MapDecorStaticBlock;"),
            cancellable = true, require = 1, allow = 1)
    private void stardewcraftsve$displayServing(TableDisplayBlockEntity table, float tick, PoseStack pose,
                                              MultiBufferSource buffer, int light, int overlay, CallbackInfo ci,
                                              @Local ItemStack display, @Local(name = "yawDegrees") float yaw,
                                              @Local(name = "y") float height, @Local(name = "centerX") double x,
                                              @Local(name = "centerZ") double z) {
        var block = SvePlacedFoodBlock.forStack(display);
        if (block == null) return;

        // Render as a block: bottles use block colors, while item colors would also tint quality stars.
        pose.pushPose();
        pose.translate(x, height, z);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.translate(-0.5, 0, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(), pose, buffer, light, overlay);
        pose.popPose();
        ci.cancel();
    }

    @ModifyReturnValue(method = "getRenderBoundingBox(Lcom/stardew/craft/blockentity/TableDisplayBlockEntity;)Lnet/minecraft/world/phys/AABB;",
            at = @At("RETURN"))
    private AABB stardewcraftsve$includeServing(AABB original, TableDisplayBlockEntity table) {
        return SvePlacedFoodBlock.forStack(table.getDisplayItem()) == null ? original : original.expandTowards(0, 1, 0);
    }
}
