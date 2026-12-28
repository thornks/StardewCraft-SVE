package com.stardew.craft.sve.client.weapon;

import com.stardew.craft.client.weapon.firstperson.BladeMotion;
import com.stardew.craft.client.weapon.firstperson.BladeRig;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Shared grip geometry for hands, third-person holders and blade trails. All lengths are blocks. */
public final class SveWeaponRig {
    public static final float SCALE = .9375f, PIXEL = SCALE / 16, MODEL_DROP = 1.501f;
    private static final Matrix3f FLIP = new Matrix3f().scaling(-1, -1, 1);
    private static final Matrix3f MIRROR = new Matrix3f().scaling(-1, 1, 1);

    private SveWeaponRig() {}

    /** Mirror the world, then flip the sprite's face, not its diagonal grip-to-tip axis. */
    public static Matrix4f leftItem(Matrix4f right) {
        return new Matrix4f().scaling(-1, 1, 1).mul(right).scale(1, 1, -1);
    }

    public record Body(Matrix4f item, Matrix3f arm, Matrix3f supportArm,
                       Vector3f shoulder, Vector3f supportShoulder, Vector3f palm, Vector3f supportPalm) {}

    public static Body body(SveWeaponAssets.Asset asset, BladeMotion.Pose pose, float weight,
                            boolean twoHands, boolean slim, boolean left, boolean crouching) {
        float drop = crouching ? .15f : 0;
        Vector3f shoulder = new Vector3f(5 * PIXEL, 22 * PIXEL - drop, 0);
        Vector3f offShoulder = new Vector3f(-5 * PIXEL, shoulder.y, 0);
        Vector3f rest = asset.shield() ? new Vector3f(.32f, 1.04f, -.18f)
                : twoHands ? new Vector3f(.1f, 1.02f, -.33f) : new Vector3f(.29f, .84f, -.14f);
        rest.y -= drop;
        Vector3f desired = new Vector3f(pose.palm()).add(0, 1.62f - drop, 0);
        if (twoHands) desired.x *= .45f;
        desired = rest.lerp(desired, weight);
        Vector3f direction = new Vector3f(0, .8f, -.6f).lerp(BladeRig.aim(pose), weight).normalize();
        if (asset.shield()) direction.set(0, 1, 0).lerp(BladeRig.aim(pose), weight).normalize();
        Vector3f edge = new Vector3f(asset.motion().rest.edge()).lerp(pose.edge(), weight);
        float center = slim ? .5f : 1;
        float reach = (float) Math.sqrt(64 + center * center) * PIXEL;
        float spacing = .16f;
        Vector3f palm;
        if (twoHands) {
            // Both fists lie on the same shaft. Intersect their equal-reach spheres so neither
            // arm stretches and the support hand cannot float away during an overhead stroke.
            Vector3f otherCenter = new Vector3f(offShoulder).sub(new Vector3f(direction).mul(spacing));
            Vector3f axis = new Vector3f(otherCenter).sub(shoulder);
            float distance = axis.length();
            axis.normalize();
            Vector3f middle = new Vector3f(shoulder).add(otherCenter).mul(.5f);
            Vector3f radial = new Vector3f(desired).sub(middle);
            radial.sub(new Vector3f(axis).mul(radial.dot(axis)));
            if (radial.lengthSquared() < 1e-6f) radial.set(0, -.3f, -.7f);
            float radius = (float) Math.sqrt(Math.max(.0001f, reach * reach - distance * distance * .25f));
            palm = radial.normalize().mul(radius).add(middle);
        } else {
            Vector3f reachDirection = new Vector3f(desired).sub(shoulder);
            if (reachDirection.lengthSquared() < 1e-6f) reachDirection.set(0, -1, 0);
            palm = reachDirection.normalize().mul(reach).add(shoulder);
        }
        Vector3f support = new Vector3f(direction).mul(spacing).add(palm);
        Matrix3f arm = armBasis(new Vector3f(palm).sub(shoulder), direction, -center);
        Matrix3f offArm = armBasis(new Vector3f(support).sub(offShoulder), direction, center);
        BladeMotion.Pose bodyPose = new BladeMotion.Pose(palm, new Vector3f(palm).add(direction), edge);
        Matrix4f item = BladeRig.item(asset.motion(), bodyPose, asset.anchors());
        if (left) {
            item = leftItem(item);
            arm = mirror(arm);offArm = mirror(offArm);
            shoulder.x *= -1;offShoulder.x *= -1;palm.x *= -1;support.x *= -1;
        }
        return new Body(item, toModel(arm), toModel(offArm), shoulder, offShoulder, palm, support);
    }

    private static Matrix3f armBasis(Vector3f reach, Vector3f aim, float gripCenterX) {
        // Player arm meshes have their fist at (±1,8,0), or (±0.5,8,0) for slim skins.
        return keepY(reach, new Vector3f(aim).negate()).rotateZ((float) Math.atan2(gripCenterX, 8));
    }

    private static Matrix3f mirror(Matrix3f value) { return new Matrix3f(MIRROR).mul(value).mul(MIRROR); }
    private static Matrix3f toModel(Matrix3f value) { return new Matrix3f(FLIP).mul(value); }

    public static Matrix3f keepY(Vector3f direction, Vector3f thumb) {
        Vector3f y = new Vector3f(direction).normalize();
        Vector3f z = new Vector3f(thumb).sub(new Vector3f(y).mul(thumb.dot(y)));
        if (z.lengthSquared() < 1e-6f) z.set(0, 0, 1).cross(y);
        if (z.lengthSquared() < 1e-6f) z.set(1, 0, 0).cross(y);
        z.normalize();
        return new Matrix3f(new Vector3f(y).cross(z), y, z);
    }

    public static Matrix4f supportArm(BladeMotion.Pose pose, boolean left) {
        Vector3f palm = new Vector3f(BladeRig.aim(pose)).mul(.16f).add(pose.palm());
        Vector3f shoulder = new Vector3f(-.62f, -.78f, -.22f);
        Matrix4f result = new Matrix4f().translation(palm).mul(new Matrix4f(
                keepY(new Vector3f(palm).sub(shoulder), BladeRig.aim(pose).negate())));
        return left ? BladeRig.mirrored(result) : result;
    }

    public static float smooth(float value) {
        value = Math.clamp(value, 0, 1);
        return value * value * (3 - 2 * value);
    }
}
