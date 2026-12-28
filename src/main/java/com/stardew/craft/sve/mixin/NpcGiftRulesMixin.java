package com.stardew.craft.sve.mixin;

import com.google.gson.JsonObject;
import com.stardew.craft.sve.SveArchiveTasteIndex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional fast path for the server's bulk archive query, not NPC interactions. */
@Mixin(targets = "com.stardew.craft.npc.runtime.NpcGiftRules", remap = false)
public abstract class NpcGiftRulesMixin {
    @Inject(method = "containsTaste(Lcom/google/gson/JsonObject;Ljava/lang/String;Ljava/lang/String;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private static void stardewcraftsve$lookupArchiveTaste(
            JsonObject tastes, String category, String itemId, CallbackInfoReturnable<Boolean> cir) {
        Boolean indexed = SveArchiveTasteIndex.contains(tastes, category, itemId);
        if (indexed != null) cir.setReturnValue(indexed);
    }
}
