package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Server helpers every executor shares (Build spec section 7): aiming, areas, ground paths, crowd control.
 * Area queries return living entities only, never the {@code exclude} entity, nearest first.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Fx {
    private Fx() {}

    // ---------------------------------------------------------------- aim

    /**
     * Shape rotation for a direction. yaw = atan2(dx, dz) in degrees (a model built facing +Z renders with
     * Axis.YP.rotationDegrees(+yaw); one built facing +X uses yaw - 90). pitch follows vanilla xRot: negative looks up,
     * so a +Z model is tilted with Axis.XP.rotationDegrees(pitch) after the yaw.
     */
    public record Aim(float yaw, float pitch) {}

    public static Aim aim(Vec3 dir) {
        double h = Math.sqrt(dir.x * dir.x + dir.z * dir.z);
        float yaw = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(dir.y, h));
        return new Aim(yaw, pitch);
    }

    /** The unit vector back from an aim (inverse of {@link #aim}). */
    public static Vec3 dir(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(-pitch);
        return new Vec3(Math.sin(y) * Math.cos(p), Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    /** The look direction flattened onto the ground plane (unit length); ground moves travel this way. */
    public static Vec3 flat(Vec3 look) {
        Vec3 f = new Vec3(look.x, 0, look.z);
        return f.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : f.normalize();
    }

    /** Where the look ray of {@code e} first meets a block or a living entity, or the point {@code max} blocks out. */
    public static Vec3 lookPoint(LivingEntity e, double max) {
        return lookPoint(e, e.getLookAngle(), max);
    }

    public static Vec3 lookPoint(LivingEntity e, Vec3 look, double max) {
        Vec3 from = e.getEyePosition();
        Vec3 end = rayEnd(e, look, max);
        AABB box = e.getBoundingBox().expandTowards(look.scale(max)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(e.level(), e, from, end, box,
                x -> x instanceof LivingEntity && x.isAlive() && !x.isSpectator() && x.isPickable(), 0.3f);
        return hit != null ? hit.getLocation() : end;
    }

    /** The first living entity on the look ray within {@code max}, or null. */
    @Nullable
    public static LivingEntity lookTarget(LivingEntity e, Vec3 look, double max) {
        Vec3 from = e.getEyePosition();
        Vec3 end = rayEnd(e, look, max);
        AABB box = e.getBoundingBox().expandTowards(look.scale(max)).inflate(1);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(e.level(), e, from, end, box,
                x -> x instanceof LivingEntity && x.isAlive() && !x.isSpectator() && x.isPickable(), 0.5f);
        return hit != null ? (LivingEntity) hit.getEntity() : null;
    }

    /** Where the look ray meets a block (collider shape, fluids ignored), or the point {@code max} blocks out. */
    public static Vec3 rayEnd(LivingEntity e, double max) {
        return rayEnd(e, e.getLookAngle(), max);
    }

    public static Vec3 rayEnd(LivingEntity e, Vec3 look, double max) {
        Vec3 from = e.getEyePosition();
        Vec3 to = from.add(look.normalize().scale(max));
        BlockHitResult r = e.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return r.getType() == HitResult.Type.MISS ? to : r.getLocation();
    }

    // ---------------------------------------------------------------- areas

    public static List<LivingEntity> around(Level level, Vec3 pos, double r, @Nullable Entity exclude) {
        AABB box = new AABB(pos, pos).inflate(r);
        List<LivingEntity> out = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != exclude && e.isAlive() && !e.isSpectator() && e.getBoundingBox().distanceToSqr(pos) <= r * r);
        out.sort(Comparator.comparingDouble(e -> e.distanceToSqr(pos)));
        return out;
    }

    /** Living entities whose centre lies in a cone: apex {@code origin}, axis {@code dir}, half-angle {@code angleDeg}. */
    public static List<LivingEntity> cone(Level level, Vec3 origin, Vec3 dir, double angleDeg, double len, @Nullable Entity exclude) {
        Vec3 d = dir.normalize();
        double cos = Math.cos(Math.toRadians(angleDeg));
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : around(level, origin, len, exclude)) {
            Vec3 c = e.getBoundingBox().getCenter().subtract(origin);
            double l = c.length();
            if (l < 1e-4 || (l <= len && c.dot(d) / l >= cos)) out.add(e);
        }
        return out;
    }

    /** Living entities within {@code radius} of the segment from..to (bounding boxes), nearest to {@code from} first. */
    public static List<LivingEntity> line(Level level, Vec3 from, Vec3 to, double radius, @Nullable Entity exclude) {
        AABB box = new AABB(from, to).inflate(radius + 2);
        List<LivingEntity> out = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != exclude && e.isAlive() && !e.isSpectator() && segmentDistance(e.getBoundingBox(), from, to) <= radius);
        out.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
        return out;
    }

    static double segmentDistance(AABB box, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        Vec3 c = box.getCenter();
        double t = len2 < 1e-9 ? 0 : Mth.clamp(c.subtract(a).dot(ab) / len2, 0, 1);
        Vec3 p = a.add(ab.scale(t));
        return Math.sqrt(box.distanceToSqr(p));
    }

    // ---------------------------------------------------------------- ground

    /**
     * The walkable surface at the column of {@code pos}: searches down up to 16 blocks from pos (and up to 8 if pos is
     * inside a block) for the top of a block with a collision shape. Returns pos's own point if nothing is found.
     */
    public static Vec3 surface(Level level, Vec3 pos) {
        BlockPos.MutableBlockPos m = BlockPos.containing(pos).mutable();
        int startY = m.getY();
        if (!level.getBlockState(m).getCollisionShape(level, m).isEmpty()) {
            for (int i = 0; i < 8; i++) {
                m.move(0, 1, 0);
                if (level.getBlockState(m).getCollisionShape(level, m).isEmpty()) {
                    BlockPos below = m.below();
                    double top = level.getBlockState(below).getCollisionShape(level, below).max(net.minecraft.core.Direction.Axis.Y);
                    return new Vec3(pos.x, below.getY() + top, pos.z);
                }
            }
            return pos;
        }
        for (int i = 0; i < 16; i++) {
            BlockPos below = m.below();
            var shape = level.getBlockState(below).getCollisionShape(level, below);
            if (!shape.isEmpty()) return new Vec3(pos.x, below.getY() + shape.max(net.minecraft.core.Direction.Axis.Y), pos.z);
            m.move(0, -1, 0);
            if (m.getY() < level.getMinBuildHeight()) break;
        }
        int h = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.getX(), m.getZ());
        return Math.abs(h - startY) <= 24 ? new Vec3(pos.x, h, pos.z) : pos;
    }

    /**
     * Points every {@code step} blocks along the flat {@code dir} from {@code from}, each snapped to the surface found
     * from 1.5 blocks above the previous point, so the path climbs steps and follows slopes (never a flat line).
     */
    public static List<Vec3> groundPath(Level level, Vec3 from, Vec3 dir, double len, double step) {
        Vec3 d = flat(dir);
        List<Vec3> out = new ArrayList<>();
        Vec3 prev = surface(level, from.add(0, 0.5, 0));
        out.add(prev);
        int n = (int) Math.ceil(len / step);
        for (int i = 1; i <= n; i++) {
            Vec3 q = new Vec3(from.x + d.x * step * i, prev.y + 1.5, from.z + d.z * step * i);
            Vec3 s = surface(level, q);
            if (s.y > prev.y + 1.6) break; // a wall: the path stops here
            out.add(s);
            prev = s;
        }
        return out;
    }

    public static List<Vec3> groundPath(Level level, Vec3 from, Vec3 dir, double len) {
        return groundPath(level, from, dir, len, 1.0);
    }

    /** Living entities within {@code width}/2 of a ground path (and up to {@code height} above it), in path order. */
    public static List<LivingEntity> alongGround(Level level, List<Vec3> path, double width, double height, @Nullable Entity exclude) {
        List<LivingEntity> out = new ArrayList<>();
        for (Vec3 p : path) {
            AABB box = new AABB(p.x - width / 2, p.y - 0.5, p.z - width / 2, p.x + width / 2, p.y + height, p.z + width / 2);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, x -> x != exclude && x.isAlive() && !x.isSpectator())) {
                if (!out.contains(e)) out.add(e);
            }
        }
        return out;
    }

    public static List<LivingEntity> alongGround(Level level, Vec3 from, Vec3 dir, double len, double width, @Nullable Entity exclude) {
        return alongGround(level, groundPath(level, from, dir, len), width, 2.5, exclude);
    }

    // ---------------------------------------------------------------- control

    private static final ResourceLocation ROOT_SPEED = JjkCraft.id("root_speed");
    private static final ResourceLocation ROOT_JUMP = JjkCraft.id("root_jump");
    private static final Map<LivingEntity, Long> ROOTED = new HashMap<>();

    /** Holds {@code e} in place for {@code t} ticks (no walking, no jumping; it can still turn and attack). */
    public static void root(LivingEntity e, int t) {
        if (com.tylermessick.jjkcraft.domain.Counters.nullifies(e)) return; // Domain Amplification
        long until = e.level().getGameTime() + t;
        ROOTED.merge(e, until, Math::max);
        rootMod(e, true);
        e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
        e.hurtMarked = true;
    }

    public static boolean rooted(LivingEntity e) {
        Long u = ROOTED.get(e);
        return u != null && u > e.level().getGameTime();
    }

    private static void rootMod(LivingEntity e, boolean on) {
        AttributeInstance s = e.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeInstance j = e.getAttribute(Attributes.JUMP_STRENGTH);
        if (s != null) {
            s.removeModifier(ROOT_SPEED);
            if (on) s.addTransientModifier(new AttributeModifier(ROOT_SPEED, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        if (j != null) {
            j.removeModifier(ROOT_JUMP);
            if (on) j.addTransientModifier(new AttributeModifier(ROOT_JUMP, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post e) {
        if (e.getLevel().isClientSide || ROOTED.isEmpty()) return;
        long now = e.getLevel().getGameTime();
        Iterator<Map.Entry<LivingEntity, Long>> it = ROOTED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<LivingEntity, Long> en = it.next();
            LivingEntity le = en.getKey();
            if (le.level() != e.getLevel()) continue;
            if (le.isRemoved() || en.getValue() <= now) {
                rootMod(le, false);
                it.remove();
            }
        }
    }

    /** Adds velocity pulling {@code e} toward {@code to}; strength is blocks per tick added. */
    public static void pull(Entity e, Vec3 to, double strength) {
        if (com.tylermessick.jjkcraft.domain.Counters.nullifies(e)) return; // Domain Amplification
        Vec3 d = to.subtract(e.position().add(0, e.getBbHeight() / 2, 0));
        if (d.lengthSqr() < 1e-4) return;
        e.setDeltaMovement(e.getDeltaMovement().add(d.normalize().scale(strength)));
        e.hurtMarked = true;
    }

    /** Adds velocity along {@code dir} (normalized) times {@code strength}, with a small lift so it carries. */
    public static void knock(Entity e, Vec3 dir, double strength) {
        if (com.tylermessick.jjkcraft.domain.Counters.nullifies(e)) return; // Domain Amplification
        if (e instanceof LivingEntity le) {
            double res = le.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
            strength *= Math.max(0, 1 - res);
        }
        Vec3 d = dir.lengthSqr() < 1e-6 ? Vec3.ZERO : dir.normalize();
        e.setDeltaMovement(e.getDeltaMovement().add(d.x * strength, Math.max(d.y * strength, 0.25 * Math.min(1, strength)), d.z * strength));
        e.hurtMarked = true;
    }

    /** Moves {@code e} to {@code pos} (keeps rotation), clearing fall distance. */
    public static void teleport(Entity e, Vec3 pos) {
        if (e instanceof ServerPlayer sp) {
            sp.connection.teleport(pos.x, pos.y, pos.z, sp.getYRot(), sp.getXRot());
        } else {
            e.teleportTo(pos.x, pos.y, pos.z);
        }
        e.resetFallDistance();
    }

    /** Applies a mob effect for {@code t} ticks at amplifier {@code amp} (0 = level I). */
    public static void effect(LivingEntity e, Holder<MobEffect> effect, int t, int amp) {
        if (com.tylermessick.jjkcraft.domain.Counters.nullifies(e)) return; // Domain Amplification
        e.addEffect(new MobEffectInstance(effect, t, amp));
    }

    /** As {@link #effect(LivingEntity, Holder, int, int)} with the effect named by id (e.g. from params: "minecraft:slowness"). */
    public static boolean effect(LivingEntity e, String effectId, int t, int amp) {
        ResourceLocation id = ResourceLocation.tryParse(effectId);
        if (id == null) return false;
        var holder = BuiltInRegistries.MOB_EFFECT.getHolder(id);
        if (holder.isEmpty()) return false;
        effect(e, holder.get(), t, amp);
        return true;
    }

    /** Filters a list down to entities matching {@code keep}. */
    public static <E extends Entity> List<E> only(List<E> list, Predicate<? super E> keep) {
        List<E> out = new ArrayList<>();
        for (E e : list) if (keep.test(e)) out.add(e);
        return out;
    }

    static void clearRoots() {
        for (LivingEntity e : ROOTED.keySet()) rootMod(e, false);
        ROOTED.clear();
    }

    /** A level-safe server view (executors run on the server only). */
    public static ServerLevel server(Entity e) {
        return (ServerLevel) e.level();
    }
}
