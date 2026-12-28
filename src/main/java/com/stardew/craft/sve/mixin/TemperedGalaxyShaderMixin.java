package com.stardew.craft.sve.mixin;

import com.stardew.craft.client.weapon.glow.GalaxyDaggerSkillFx;
import com.stardew.craft.client.weapon.glow.GalaxyShockPost;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The 0.7.1 manifests already include the core directory and suffix. Only retry those invalid requests. */
@Mixin(value = {GalaxyDaggerSkillFx.class, GalaxyShockPost.class}, remap = false)
public abstract class TemperedGalaxyShaderMixin {
    @ModifyArg(method = {"shaders", "shader"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ShaderInstance;<init>(Lnet/minecraft/server/packs/resources/ResourceProvider;Lnet/minecraft/resources/ResourceLocation;Lcom/mojang/blaze3d/vertex/VertexFormat;)V"),
            index = 0, require = 1, allow = 2)
    private static ResourceProvider stardewcraftsve$galaxyPrograms(ResourceProvider provider) {
        return id -> {
            var original = provider.getResource(id);
            if (original.isPresent() || !"stardewcraft".equals(id.getNamespace())) return original;
            String path = id.getPath();
            if (!path.matches("shaders/core/shaders/core/galaxy_(ghost(_mask)?|shock)\\.(vsh\\.vsh|fsh\\.fsh)")) {
                return original;
            }
            return provider.getResource(id.withPath(path.substring("shaders/core/".length(), path.length() - 4)));
        };
    }
}
