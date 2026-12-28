package com.stardew.craft.sve.mixin;

import com.stardew.craft.sve.SveCommunityBundles;
import com.stardew.craft.communitycenter.state.CommunityCenterSavedData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Map;
import java.util.UUID;

/** Only migrate already-created, short slot arrays; the host owns progress and completion. */
@Mixin(value = CommunityCenterSavedData.class, remap = false)
public abstract class CommunityCenterSavedDataMixin {
    @Shadow @Final private Map<UUID, ?> playerData;
    @Invoker("progressKey")
    protected abstract UUID stardewcraftsve$progressKey(UUID player);

    @Inject(method = "getSlots(Ljava/util/UUID;I)[Z", at = @At("RETURN"), cancellable = true)
    private void stardewcraftsve$expandBeforeDeposit(
            UUID player, int bundleId, CallbackInfoReturnable<boolean[]> cir) {
        if (!SveCommunityBundles.mayExpand(bundleId, cir.getReturnValue().length)) return;
        boolean[] expanded = stardewcraftsve$expandExisting(player, bundleId);
        if (expanded != null) cir.setReturnValue(expanded);
    }

    @Inject(method = "getBundleSlotsView", at = @At("HEAD"))
    private void stardewcraftsve$expandBeforeSync(
            UUID player, CallbackInfoReturnable<Map<Integer, boolean[]>> cir) {
        stardewcraftsve$expandExisting(player, -1);
    }

    private boolean[] stardewcraftsve$expandExisting(UUID player, int requested) {
        if (!(playerData.get(stardewcraftsve$progressKey(player)) instanceof CommunityCenterPlayerProgressAccessor progress)) {
            return null;
        }
        var slots = progress.stardewcraftsve$getBundleSlots();
        if (!SveCommunityBundles.expandShortSlots(ServerLifecycleHooks.getCurrentServer(), player, slots, requested)) {
            return null;
        }
        ((CommunityCenterSavedData) (Object) this).setDirty();
        return requested == -1 ? null : slots.get(requested);
    }
}
