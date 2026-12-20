package com.tylermessick.jjkcraft.move;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/**
 * Small helpers the M5 techniques share (Blood Manipulation, Disaster Flames, Idle Transfiguration): picking the target
 * a strike lands on, the caster's hands in the body frame, homing steering, block clips, launch speeds and attribute
 * modifiers that are added and removed by id.
 */
public final class SpellKit {
    private SpellKit() {}

    /** The live look of the caster (a player turns while a move runs). */
    public static Vec3 look(Ctx ctx) {
        Vec3 l = ctx.caster().getLookAngle();
        return l.lengthSqr() < 1e-6 ? ctx.look() : l;
    }

    /** The entity under the crosshair within {@code reach}, else the nearest one in a {@code coneDeg} cone. */
    @Nullable
    public static LivingEntity pick(Ctx ctx, Vec3 look, double reach, double coneDeg) {
        LivingEntity c = ctx.caster();
        LivingEntity t = Fx.lookTarget(c, look, reach);
        if (t != null) return t;
        List<LivingEntity> cone = Fx.cone(ctx.level(), c.getEyePosition(), look, coneDeg, reach + 0.5, c);
        return cone.isEmpty() ? null : cone.get(0);
    }

    /** Body yaw frame of a living entity: forward (flat) and right, in world space. */
    public static Vec3 bodyFwd(LivingEntity e) {
        double y = Math.toRadians(e.yBodyRot);
        return new Vec3(-Math.sin(y), 0, Math.cos(y));
    }

    public static Vec3 bodyRight(LivingEntity e) {
        double y = Math.toRadians(e.yBodyRot);
        return new Vec3(-Math.cos(y), 0, -Math.sin(y));
    }

    /**
     * A point in front of the chest: {@code side} -1 left hand, +1 right hand, 0 between the palms; {@code fwd} blocks
     * ahead of the chest, {@code up} blocks above the feet (scaled with the body).
     */
    public static Vec3 hand(LivingEntity e, float side, float fwd, float up) {
        float s = e.getScale();
        return e.position().add(0, up * s, 0).add(bodyFwd(e).scale(fwd * s)).add(bodyRight(e).scale(side * 0.36 * s));
    }

    /** Turns {@code vel} toward {@code want} by at most {@code turn} (0..1 blend of directions), keeping {@code speed}. */
    public static Vec3 steer(Vec3 vel, Vec3 want, double turn, double speed) {
        Vec3 a = vel.lengthSqr() < 1e-8 ? want.normalize() : vel.normalize();
        Vec3 b = want.lengthSqr() < 1e-8 ? a : want.normalize();
        Vec3 d = a.scale(1 - turn).add(b.scale(turn));
        if (d.lengthSqr() < 1e-8) d = b;
        return d.normalize().scale(speed);
    }

    /** The first block a segment hits, or null. */
    @Nullable
    public static BlockHitResult clip(Level level, Vec3 from, Vec3 to, @Nullable Entity by) {
        BlockHitResult r = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                by == null ? net.minecraft.world.phys.shapes.CollisionContext.empty() : net.minecraft.world.phys.shapes.CollisionContext.of(by)));
        return r.getType() == HitResult.Type.MISS ? null : r;
    }

    /** Living entities a moving sphere of {@code radius} touches from {@code a} to {@code b}, nearest first. */
    public static List<LivingEntity> swept(Level level, Vec3 a, Vec3 b, double radius, @Nullable Entity exclude) {
        List<LivingEntity> l = Fx.line(level, a, b, radius, exclude);
        l.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(a)));
        return l;
    }

    /** Upward speed that carries a living entity about {@code height} blocks up under vanilla gravity and drag. */
    public static double launchSpeed(double height) {
        for (double v = 0.2; v < 4; v += 0.01) {
            double y = 0, vy = v;
            while (vy > 0) {
                y += vy;
                vy = (vy - 0.08) * 0.98;
            }
            if (y >= height) return v;
        }
        return 4;
    }

    /** Pushes {@code e} with a velocity, scaled by its knockback resistance. */
    public static void shove(LivingEntity e, Vec3 v) {
        double res = 1 - Math.max(0, Math.min(1, e.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)));
        if (res <= 0) return;
        e.setDeltaMovement(v.scale(res));
        e.hurtMarked = true;
        e.hasImpulse = true;
    }

    /** Adds (or replaces) a modifier by id; a missing attribute is skipped. */
    public static void modify(LivingEntity e, Holder<Attribute> attr, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        AttributeInstance in = e.getAttribute(attr);
        if (in == null) return;
        in.removeModifier(id);
        in.addTransientModifier(new AttributeModifier(id, amount, op));
    }

    public static void unmodify(LivingEntity e, Holder<Attribute> attr, ResourceLocation id) {
        AttributeInstance in = e.getAttribute(attr);
        if (in != null) in.removeModifier(id);
    }

    /** The ground under a point (the first solid surface within 24 blocks below, searching up to 4 above). */
    public static Vec3 ground(Level level, Vec3 p) {
        BlockPos.MutableBlockPos m = BlockPos.containing(p.x, p.y + 4, p.z).mutable();
        for (int i = 0; i < 28; i++) {
            if (!level.getBlockState(m).getCollisionShape(level, m).isEmpty()
                    && level.getBlockState(m.above()).getCollisionShape(level, m.above()).isEmpty()) {
                return new Vec3(p.x, m.getY() + level.getBlockState(m).getCollisionShape(level, m).max(net.minecraft.core.Direction.Axis.Y), p.z);
            }
            m.move(0, -1, 0);
        }
        return p;
    }
}
