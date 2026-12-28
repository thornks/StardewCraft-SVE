package com.stardew.craft.sve.client.weapon;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.stardew.craft.client.weapon.WeaponContactGeometry;
import com.stardew.craft.sve.network.SveWeaponSkillFxPayload;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Paired ink and glow passes, using the same depth-tested contact geometry as StardewCraft. */
final class SveSkillGeometry {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private final VertexConsumer out;
    private final Matrix4f matrix;
    private final Vec3 eye;
    private final boolean edge;
    private Vec3 forward, right;
    private float fade;
    private int red, green, blue;

    SveSkillGeometry(VertexConsumer out, Matrix4f matrix, Vec3 eye, boolean edge) {
        this.out = out; this.matrix = matrix; this.eye = eye; this.edge = edge;
    }

    void draw(SveWeaponSkillEffects.Event event, float t) {
        forward = Vec3.directionFromRotation(0, event.yaw());
        right = forward.cross(UP).normalize();
        fade = (1 - t) * (1 - t);
        Vec3 point = event.point();
        color(switch (event.spec().weapon()) {
            case "diamond_wand" -> 0x55D8FF;
            case "heavy_shield" -> 0xB2CDFF;
            default -> 0xFFA053;
        });
        switch (event.phase()) {
            case SveWeaponSkillEffects.CHARGE -> charge(event, t);
            case SveWeaponSkillFxPayload.BLOCK -> shield(point, .6 + t * .45, .55 + t * .3);
            case SveWeaponSkillFxPayload.HIT -> contact(point, .65f + t * .25f);
            case SveWeaponSkillFxPayload.DISPLACE -> {
                contact(point, .7f);
                contact(event.end(), .65f);
                for (int i = -1; i <= 1; i++) {
                    Vec3 offset = right.scale(i * .14).add(0, i * .16, 0);
                    blade(point.add(offset), event.end().add(offset), UP, .065);
                }
            }
            case SveWeaponSkillFxPayload.PULSE -> {
                switch (event.spec().path()) {
                    case "crystal_banishment" -> banish(point, t);
                    case "prismatic_pulse" -> prism(point, t);
                    case "bulwark_bash" -> {
                        shield(point.add(0, 1.05, 0), .85 + t * 2.1, .9 + t * .45);
                        arc(point.add(0, .42, 0), 1.15 + 1.85 * ease(t), 110, .11, .025);
                    }
                    case "sundering_cleave" -> cleave(point, t);
                    case "earthsplitter" -> fissure(point, event.seed() + event.target() * 17L, t);
                    default -> { }
                }
            }
            default -> { }
        }
    }

    private void color(int color) {
        red = edge ? 35 : color >> 16 & 255;
        green = edge ? 18 : color >> 8 & 255;
        blue = edge ? 43 : color & 255;
    }

    private static double ease(double t) { return 1 - Math.pow(1 - t, 3); }

    private void charge(SveWeaponSkillEffects.Event event, float t) {
        fade = (float) Math.sin(Math.PI * t) * .78f;
        Vec3 center = event.point().add(forward.scale(.95)).add(0, 1.15, 0);
        if (event.spec().weapon().equals("diamond_wand")) {
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2 + t * 1.6;
                Vec3 axis = right.scale(Math.sin(angle)).add(UP.scale(Math.cos(angle)));
                blade(center.add(axis.scale(.2 + .55 * (1 - t))), center.add(axis.scale(.05)), forward, .052);
            }
            diamond(center, right, UP, .14 + t * .07);
        } else if (event.spec().weapon().equals("heavy_shield")) {
            shield(event.point().add(0, 1.05, 0), .7, .52 + .21 * t);
        } else {
            Vec3 feet = event.point().add(0, .08, 0);
            arc(feet, 1.5 - .65 * t, 172, .045, .02);
            for (int i : new int[]{-1, 1}) {
                Vec3 side = right.scale(i * .65);
                blade(feet.add(side).add(forward.scale(.35)), feet.add(side.scale(.35)).add(forward.scale(1.5)), UP, .06);
            }
        }
    }

    private void contact(Vec3 point, float size) {
        Vec3 normal = eye.subtract(point).normalize();
        Vec3 horizontal = normal.cross(UP).normalize();
        if (horizontal.lengthSqr() < .001) horizontal = right;
        Vec3 vertical = horizontal.cross(normal).normalize();
        WeaponContactGeometry.slenderCross(out, matrix, point.add(normal.scale(.12)), horizontal, vertical,
                normal, size, fade, edge, red, green, blue);
    }

    private void shield(Vec3 point, double distance, double radius) {
        Vec3 center = point.add(forward.scale(distance));
        Vec3[] outline = new Vec3[7];
        for (int i = 0; i < outline.length; i++) {
            double angle = i * Math.PI / 3;
            outline[i] = center.add(right.scale(Math.sin(angle) * radius)).add(UP.scale(Math.cos(angle) * radius));
        }
        ribbon(outline, forward, .075);
        diamond(center, right, UP, radius * .5);
        for (int i = 0; i < 6; i++) blade(center.lerp(outline[i], .57), outline[i], forward, .035);
    }

    private void banish(Vec3 origin, float t) {
        Vec3 center = origin.add(0, 1.05, 0);
        for (int i = -2; i <= 2; i++) {
            Vec3 axis = rotated(i * 14);
            Vec3 point = center.add(axis.scale(.8 + 4 * ease(t)));
            blade(center.add(axis.scale(.45 + t * 2.5)), point, UP, .075);
            diamond(point, right, UP, .18 * (1 - t) + .03);
        }
        arc(center, .7 + 4 * ease(t), 72, .1, .15);
    }

    private void prism(Vec3 origin, float t) {
        double radius = .65 + 3.35 * ease(t);
        arc(origin.add(0, .16, 0), radius, 360, .09, .01);
        color(0xB694FF);
        arc(origin.add(0, .32, 0), radius * .85, 360, .05, .04);
        for (int i = 0; i < 8; i++) {
            Vec3 axis = rotated(i * 45);
            Vec3 center = origin.add(axis.scale(radius)).add(0, .5 + .45 * Math.sin(t * Math.PI), 0);
            color((i & 1) == 0 ? 0x6EEAFF : 0xCCABFF);
            diamond(center, axis.cross(UP).normalize(), UP, .26);
            blade(center.subtract(UP.scale(.46)), center.add(UP.scale(.46)), axis, .043);
        }
    }

    private void cleave(Vec3 origin, float t) {
        double radius = 1 + 3.5 * ease(t);
        Vec3 center = origin.add(0, 1.05, 0);
        arc(center, radius, 126, .18, .43);
        color(0xFFE49D);
        arc(center.add(0, -.14, 0), radius * .89, 112, .07, .39);
        for (int i = -3; i <= 3; i++) {
            Vec3 p = center.add(rotated(i * 18).scale(radius));
            blade(p.add(0, -.32, 0), p.add(right.scale(.16)).add(0, .38, 0), forward, .046);
        }
    }

    private void fissure(Vec3 point, long seed, float t) {
        Vec3 ground = point.add(0, .06, 0);
        Vec3[] crack = new Vec3[9];
        for (int i = 0; i <= 8; i++) {
            double side = Math.sin((seed & 255) + i * 4.2) * .24;
            crack[i] = ground.add(forward.scale(i * .25 - 2)).add(right.scale(side));
        }
        ribbon(crack, UP, .115);
        for (int i = 1; i < 8; i += 2) {
            double side = (i % 4 == 1 ? 1 : -1) * .56;
            Vec3 tip = crack[i].add(right.scale(side)).add(forward.scale(.27));
            blade(crack[i], tip, UP, .073);
            blade(tip, tip.add(right.scale(side * .33)).add(0, (.45 + i * .09) * (1 - t), 0),
                    forward, .105);
        }
        color(0xFFDA89);
        arc(ground, .12 + t * .95, 315, .065, .04);
    }

    private Vec3 rotated(double degrees) {
        double radians = Math.toRadians(degrees);
        return forward.scale(Math.cos(radians)).add(right.scale(Math.sin(radians)));
    }

    private void arc(Vec3 point, double radius, double degrees, double width, double tilt) {
        int segments = degrees >= 270 ? 32 : 18;
        Vec3[] path = new Vec3[segments + 1];
        for (int i = 0; i <= segments; i++) {
            double angle = degrees * ((double) i / segments - .5);
            path[i] = point.add(rotated(angle).scale(radius)).add(0, Math.sin(Math.toRadians(angle)) * tilt, 0);
        }
        ribbon(path, UP, width);
    }

    private void diamond(Vec3 center, Vec3 horizontal, Vec3 vertical, double size) {
        Vec3 x = horizontal.scale(size * .68), y = vertical.scale(size);
        ribbon(new Vec3[]{center.add(y), center.add(x), center.subtract(y), center.subtract(x), center.add(y)},
                horizontal.cross(vertical).normalize(), .045);
    }

    private void blade(Vec3 from, Vec3 to, Vec3 normal, double width) {
        WeaponContactGeometry.blade(out, matrix, from, to, normal, width, fade, edge, red, green, blue);
    }

    private void ribbon(Vec3[] path, Vec3 normal, double width) {
        WeaponContactGeometry.ribbon(out, matrix, path, normal, width, fade, edge, red, green, blue);
    }
}
