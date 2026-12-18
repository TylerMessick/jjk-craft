package com.tylermessick.jjkcraft.anim;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/**
 * World positions of a biped's animated bones from its Epic Fight pose, so effects can wrap the body as it moves
 * (stances, walking, casts) instead of guessing a standing silhouette. Uses the same space conversion as Epic Fight's
 * own hit colliders: the bound joint transform, times a translation to (-x, y, -z) and the model matrix, then x and z
 * flipped back. Returns null (callers fall back to a standing silhouette) without a biped patch or if anything throws.
 */
public final class EfRig {
    private EfRig() {}

    /** One limb segment: from a to b, half its width across and half its depth (blocks). */
    public record Bone(Vec3 a, Vec3 b, float half, float depth, String part) {}

    private static final String[][] JOINTS = {
            // joint, bone length along its local +Y
            {"Thigh_R", "0.375"}, {"Leg_R", "0.39"}, {"Thigh_L", "0.375"}, {"Leg_L", "0.39"},
            {"Torso", "0.30"}, {"Chest", "0.40"}, {"Head", "0.50"},
            {"Arm_R", "0.30"}, {"Hand_R", "0.32"}, {"Arm_L", "0.30"}, {"Hand_L", "0.32"}};

    /** The body's bones this frame, or null. Order: legs (thigh, shin) R then L, torso, chest, head, arms R then L. */
    @Nullable
    public static Bone[] bones(LivingEntity e, float partial) {
        try {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(e, LivingEntityPatch.class);
            if (patch == null) return null;
            Armature arm = patch.getArmature();
            if (arm == null || !arm.hasJoint("Thigh_R") || !arm.hasJoint("Hand_L")) return null;
            Pose pose = patch.getAnimator().getPose(partial);
            if (pose == null) return null;
            Vec3 p = e.getPosition(partial);
            OpenMatrix4f world = OpenMatrix4f.createTranslation((float) -p.x, (float) p.y, (float) -p.z).mulBack(patch.getModelMatrix(partial));
            Vec3[][] ends = new Vec3[JOINTS.length][];
            for (int i = 0; i < JOINTS.length; i++) {
                Joint j = arm.searchJointByName(JOINTS[i][0]);
                if (j == null) return null;
                OpenMatrix4f tf = arm.getBoundTransformFor(pose, j);
                tf.mulFront(world);
                float len = Float.parseFloat(JOINTS[i][1]);
                ends[i] = new Vec3[]{flip(OpenMatrix4f.transform(tf, Vec3.ZERO)), flip(OpenMatrix4f.transform(tf, new Vec3(0, len, 0)))};
            }
            // sanity: the head must sit above the feet within the entity's height, else the space guess is off
            double top = ends[6][1].y - p.y;
            if (!(top > e.getBbHeight() * 0.6 && top < e.getBbHeight() * 1.5)) return null;
            return new Bone[]{
                    new Bone(ends[0][0], ends[0][1], 0.135f, 0.135f, "leg"), new Bone(ends[1][0], ends[1][1], 0.13f, 0.13f, "leg"),
                    new Bone(ends[2][0], ends[2][1], 0.135f, 0.135f, "leg"), new Bone(ends[3][0], ends[3][1], 0.13f, 0.13f, "leg"),
                    new Bone(ends[4][0], ends[4][1], 0.25f, 0.13f, "torso"), new Bone(ends[5][0], ends[5][1], 0.26f, 0.14f, "torso"),
                    new Bone(ends[6][0], ends[6][1], 0.26f, 0.26f, "head"),
                    new Bone(ends[7][0], ends[7][1], 0.13f, 0.13f, "arm"), new Bone(ends[8][0], ends[8][1], 0.125f, 0.125f, "arm"),
                    new Bone(ends[9][0], ends[9][1], 0.13f, 0.13f, "arm"), new Bone(ends[10][0], ends[10][1], 0.125f, 0.125f, "arm")};
        } catch (Throwable t) {
            return null;
        }
    }

    private static Vec3 flip(Vec3 v) {
        return new Vec3(-v.x, v.y, -v.z);
    }
}
