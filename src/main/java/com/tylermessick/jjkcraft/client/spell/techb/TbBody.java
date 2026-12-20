package com.tylermessick.jjkcraft.client.spell.techb;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Frames for shapes that ride a body: forward from the body's (or head's) interpolated yaw, so a shape drawn at
 * "the right hand" or "the mouth" stays there as the body turns; yaw = atan2(dx, dz) convention as everywhere.
 */
public final class TbBody {
    private TbBody() {}

    public static float bodyYaw(Entity e, float partial) {
        return e instanceof LivingEntity le ? Mth.rotLerp(partial, le.yBodyRotO, le.yBodyRot) : e.getViewYRot(partial);
    }

    public static float headYaw(Entity e, float partial) {
        return e instanceof LivingEntity le ? Mth.rotLerp(partial, le.yHeadRotO, le.yHeadRot) : e.getViewYRot(partial);
    }

    /** Unit forward on the ground plane for a Minecraft yaw. */
    public static Vec3 fwd(float yaw) {
        double r = Math.toRadians(yaw);
        return new Vec3(-Math.sin(r), 0, Math.cos(r));
    }

    /** The body's right on the ground plane. */
    public static Vec3 right(Vec3 fwd) {
        return new Vec3(-fwd.z, 0, fwd.x);
    }

    /** A point in a body frame: {@code r} to its right, {@code up} above the feet, {@code f} forward (offset from the feet). */
    public static Vec3 at(Vec3 fwd, double r, double up, double f) {
        return right(fwd).scale(r).add(0, up, 0).add(fwd.scale(f));
    }

    /** The followed entity, else null. */
    public static Entity host(FxCanvas c) {
        return c.fx.follow();
    }

    /** True when the camera is this entity's own first-person view (shapes at the face would fill the screen). */
    public static boolean ownFirstPerson(Entity e) {
        Minecraft mc = Minecraft.getInstance();
        return e != null && mc.getCameraEntity() == e && mc.options.getCameraType() == CameraType.FIRST_PERSON;
    }

    /** The look direction of a living host (head yaw and pitch), interpolated. */
    public static Vec3 look(Entity e, float partial) {
        float pitch = e.getViewXRot(partial);
        float yaw = headYaw(e, partial);
        double p = Math.toRadians(pitch), y = Math.toRadians(yaw);
        return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }
}
