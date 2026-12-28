package com.stardew.craft.sve.combat;

import net.minecraft.world.phys.Vec3;

/** Small deterministic targeting primitives, independent of the server query and rendering. */
public final class SveWeaponSkillGeometry {
    private SveWeaponSkillGeometry() {}

    public static boolean contains(SveWeaponSkills.Spec spec, Vec3 offset, Vec3 forward, double travel) {
        if (!Double.isFinite(travel) || Math.abs(offset.y) > 2.5) return false;
        double along = offset.x * forward.x + offset.z * forward.z;
        double lateral = -offset.x * forward.z + offset.z * forward.x;
        double radiusSquared = offset.x * offset.x + offset.z * offset.z;
        return switch (spec.shape()) {
            case GUARD -> false;
            case PULSE -> radiusSquared <= spec.range() * spec.range();
            case CONE -> radiusSquared <= spec.range() * spec.range()
                    && (radiusSquared < .04 || along >= Math.sqrt(radiusSquared)
                    * Math.cos(Math.toRadians(spec.angle() * .5)));
            case LINE -> along >= 0 && along <= Math.min(spec.range(), travel)
                    && Math.abs(lateral) <= spec.halfWidth();
        };
    }

    public static Vec3 forward(Vec3 look, float yaw) {
        Vec3 flat = look.multiply(1, 0, 1);
        return flat.lengthSqr() > 1.0E-8 ? flat.normalize() : Vec3.directionFromRotation(0, yaw);
    }
}
