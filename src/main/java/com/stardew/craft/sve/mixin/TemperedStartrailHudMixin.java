package com.stardew.craft.sve.mixin;

import com.stardew.craft.client.ModClientEvents;
import com.stardew.craft.item.weapon.WeaponSkillData;
import net.minecraft.client.KeyMapping;
import com.stardew.craft.sve.SveWeaponData;
import com.stardew.craft.sve.combat.SveWeaponSkills;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Show the host's twelve-segment startrail gauge, keeping cooldown keys separate per weapon. */
@Mixin(value = ModClientEvents.class, remap = false)
public abstract class TemperedStartrailHudMixin {
    @Inject(method = "getSkillIconTexture", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private static void stardewcraftsve$skillTexture(String id, CallbackInfoReturnable<ResourceLocation> cir) {
        var spec = SveWeaponSkills.find(id);
        if (spec != null) cir.setReturnValue(spec.id().withPath("textures/gui/weapon_skill/" + spec.path() + ".png"));
    }

    @ModifyConstant(method = "drawSkillHud", constant = @Constant(stringValue = "galaxy_sword"),
            require = 1, allow = 1)
    private static String stardewcraftsve$startrailGauge(String source, GuiGraphics graphics, Font font, Player player,
                                                        String weaponId, WeaponSkillData skill, int x, int y, KeyMapping key) {
        return source.equals(SveWeaponData.skillFamily("tempered_galaxy_sword", player.getMainHandItem()))
                ? "tempered_galaxy_sword" : source;
    }
}
