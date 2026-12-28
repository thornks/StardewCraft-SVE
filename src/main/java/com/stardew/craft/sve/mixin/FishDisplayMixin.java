package com.stardew.craft.sve.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.stardew.craft.client.fishpond.ClientFishPondFishRenderer;
import com.stardew.craft.fishing.FishMarketCrateLayout;
import com.stardew.craft.fishing.PlacedFishLayout;
import com.stardew.craft.sve.client.SveFishGrip;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** SVE-only attachment corrections. Model loading, locomotion, fit math and drawing remain native. */
@Mixin(value = ClientFishPondFishRenderer.class, remap = false)
public abstract class FishDisplayMixin {
    @ModifyReturnValue(method = "placedPose", at = @At("RETURN"))
    private static PlacedFishLayout.Pose stardewcraftsve$placedPose(
            PlacedFishLayout.Pose original, ItemStack stack, boolean wall) {
        if (original == null) return null;
        var grip = SveFishGrip.of(stack);
        if (grip == null || (!wall && !grip.upright())) return original;
        var size = ClientFishPondFishRenderer.modelSize(stack);
        return wall ? grip.hanging(size) : PlacedFishLayout.floor(size.x, size.y, size.z, true);
    }

    @WrapOperation(method = "renderMarketFish", at = @At(value = "INVOKE",
            target = "Lcom/stardew/craft/fishing/FishMarketCrateLayout;fit(DDDZI)Lcom/stardew/craft/fishing/FishMarketCrateLayout$Pose;"))
    private static FishMarketCrateLayout.Pose stardewcraftsve$marketPose(
            double w, double h, double d, boolean upright, int slot,
            Operation<FishMarketCrateLayout.Pose> fit, ItemStack stack) {
        var grip = SveFishGrip.of(stack);
        return fit.call(w, h, d, upright || grip != null && grip.upright(), slot);
    }

    @Inject(method = "renderCaughtFish", at = @At("HEAD"), cancellable = true)
    private static void stardewcraftsve$catchPoint(ItemStack fish, PoseStack pose,
            MultiBufferSource buffers, int light, float maxSpan, CallbackInfo callback) {
        var grip = SveFishGrip.of(fish);
        if (grip == null) return;
        var size = ClientFishPondFishRenderer.modelSize(fish);
        float diameter = size.length();
        if (diameter == 0) return;
        float scale = Math.min(.65F / 16, maxSpan / diameter);
        pose.pushPose();
        if (grip.upright()) pose.mulPose(Axis.ZP.rotationDegrees(-90));
        if (grip.faceOut()) pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.translate(-grip.x() * size.x * scale, -grip.y() * size.y * scale, -grip.z() * size.z * scale);
        ClientFishPondFishRenderer.renderFish(fish, pose, buffers, null, light, 0, 0, 0, diameter * scale);
        pose.popPose();
        callback.cancel();
    }
}
