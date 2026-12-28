package com.stardew.craft.sve.mixin;

import com.stardew.craft.combat.DamageCalculator;
import com.stardew.craft.combat.equipment.EquipmentStats;
import com.stardew.craft.combat.skill.SkillContext;
import com.stardew.craft.sve.SveWeaponData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Only the startrail predicate is extended. Never replace the damage request's weapon identity. */
@Mixin(value = DamageCalculator.class, remap = false)
public abstract class TemperedStartrailDamageMixin {
    @ModifyConstant(method = "createPlayerDamageRequest", constant = @Constant(stringValue = "galaxy_sword"),
            require = 1, allow = 1)
    private static String stardewcraftsve$startrailBonus(String source, Player player, LivingEntity target,
                                                        ItemStack weapon, SkillContext skill, EquipmentStats equipment) {
        return source.equals(SveWeaponData.skillFamily("tempered_galaxy_sword", weapon))
                ? "tempered_galaxy_sword" : source;
    }
}
