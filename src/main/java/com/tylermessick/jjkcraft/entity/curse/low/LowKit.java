package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.world.CurseVisibility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/** Shared pieces for the Grade 4 and Grade 3 curse behaviours: data lookups, hits, sounds, steering and particles. */
public final class LowKit {
    private LowKit() {}

    public static Optional<CurseDef.Attack> attack(CurseEntity e, String id) {
        return e.def().flatMap(d -> d.attacks().stream().filter(a -> a.id().equals(id)).findFirst());
    }

    /** Plays jjkcraft:curse.<id>.<layer> at the curse for everyone near. */
    public static void sound(CurseEntity e, String layer, float volume, float pitch) {
        SoundEvent s = BuiltInRegistries.SOUND_EVENT.get(JjkCraft.id("curse." + e.curseId() + "." + layer));
        if (s != null) e.level().playSound(null, e.getX(), e.getY(), e.getZ(), s, SoundSource.HOSTILE, volume, pitch);
    }

    /**
     * Hurts {@code t} the way {@link com.tylermessick.jjkcraft.entity.curse.CurseMelee#hit} does (fear damage and dread on
     * someone who cannot see curses, a mob attack otherwise), with knockback pushing straight away from the curse.
     */
    public static boolean hurt(CurseEntity e, LivingEntity t, float damage, double knock) {
        boolean sees = CurseVisibility.seesCurses(t);
        DamageSource src = sees ? e.damageSources().mobAttack(e) : CurseVisibility.fear(e);
        if (!t.hurt(src, damage)) return false;
        if (knock > 0) {
            double dx = e.getX() - t.getX(), dz = e.getZ() - t.getZ();
            if (dx * dx + dz * dz < 1e-4) dx = 0.01;
            t.knockback(knock + 0.1 * CurseGrades.tier(e.grade()), dx, dz);
        }
        if (!sees) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, false, true));
        e.setLastHurtMob(t);
        return true;
    }

    /** Pins {@code t} in place for {@code ticks} (slowness strong enough to stop walking). */
    public static void root(LivingEntity t, int ticks) {
        t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9, false, true, true));
    }

    /** True when {@code p} is looking at {@code e} (within {@code deg} of its eye line) and can see it. */
    public static boolean looking(Player p, Entity e, double deg) {
        Vec3 to = e.getBoundingBox().getCenter().subtract(p.getEyePosition());
        double d = to.length();
        if (d < 1e-3) return true;
        double cos = p.getViewVector(1f).dot(to.scale(1 / d));
        return cos > Math.cos(Math.toRadians(deg)) && p.hasLineOfSight(e);
    }

    /** Distinct solid blocks between two points (what a reach passes through). */
    public static int blocksBetween(Entity from, Vec3 a, Vec3 b) {
        Set<BlockPos> seen = new HashSet<>();
        Vec3 d = b.subtract(a);
        int n = Math.max(1, (int) Math.ceil(d.length() * 6));
        for (int i = 1; i < n; i++) {
            BlockPos p = BlockPos.containing(a.add(d.scale(i / (double) n)));
            if (!seen.contains(p) && !from.level().getBlockState(p).getCollisionShape(from.level(), p).isEmpty()) seen.add(p);
        }
        return seen.size();
    }

    /** The first solid block position on the segment, or null. */
    public static BlockPos firstBlock(Entity from, Vec3 a, Vec3 b) {
        var hit = from.level().clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, from));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    /** Is this stack a light you carry (a torch, lantern, glowstone...)? */
    public static boolean isLight(ItemStack s) {
        return s.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().getLightEmission() > 0;
    }

    public static boolean holdsLight(LivingEntity t) {
        return isLight(t.getMainHandItem()) || isLight(t.getOffhandItem());
    }

    /** Steers a flying curse toward {@code dest}: velocity eases toward the wanted one; the body turns to face {@code look}. */
    public static void fly(CurseEntity e, Vec3 dest, double speed, Vec3 look) {
        Vec3 d = dest.subtract(e.position());
        double len = d.length();
        Vec3 want = len < 1e-3 ? Vec3.ZERO : d.scale(Math.min(speed, len * 0.25) / len);
        Vec3 v = e.getDeltaMovement().scale(0.75).add(want.scale(0.25));
        e.setDeltaMovement(v);
        face(e, look == null ? e.position().add(v) : look);
    }

    public static void face(Entity e, Vec3 at) {
        double dx = at.x - e.getX(), dz = at.z - e.getZ();
        if (dx * dx + dz * dz < 1e-4) return;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        if (e instanceof LivingEntity l) l.yBodyRot = yaw;
    }

    /** Ground height (top of the first solid block at or below y) under a point. */
    public static double groundY(Entity e, double x, double y, double z) {
        BlockPos.MutableBlockPos p = BlockPos.containing(x, y, z).mutable();
        for (int i = 0; i < 12; i++) {
            if (!e.level().getBlockState(p).getCollisionShape(e.level(), p).isEmpty()) return p.getY() + 1;
            p.move(0, -1, 0);
        }
        return y - 12;
    }

    public static DustParticleOptions dust(int rgb, float size) {
        return new DustParticleOptions(new Vector3f(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f), size);
    }

    /** Particles spaced along a segment (count from its length), each nudged along {@code drift}. */
    public static void line(ServerLevel sl, ParticleOptions p, Vec3 a, Vec3 b, double spacing, Vec3 drift, double speed) {
        Vec3 d = b.subtract(a);
        int n = Math.max(2, (int) (d.length() / spacing));
        for (int i = 0; i <= n; i++) {
            Vec3 q = a.add(d.scale(i / (double) n));
            sl.sendParticles(p, q.x, q.y, q.z, 0, drift.x, drift.y, drift.z, speed);
        }
    }

    /**
     * Picks the nearest player within {@code range} as the target without needing line of sight (vanilla's target goals
     * always need it to pick, whatever mustSee says). Checked every 10 ticks while the curse has no target.
     */
    public static void senseThroughWalls(CurseEntity e, double range) {
        if (e.getTarget() != null || e.tickCount % 10 != 0 || e.isNoAi()) return;
        Player p = e.level().getNearestPlayer(net.minecraft.world.entity.ai.targeting.TargetingConditions.forCombat().range(range).ignoreLineOfSight(), e);
        if (p != null) e.setTarget(p);
    }

    /**
     * Adds {@code g} to the curse's goals after removing any goal of the same class, so goals() is idempotent: an
     * entity whose NBT is rewritten (e.g. /data merge) is loaded again and has its goals added a second time.
     */
    public static void goal(CurseEntity e, int priority, net.minecraft.world.entity.ai.goal.Goal g) {
        Class<?> k = g.getClass();
        drop(e, x -> x.getClass() == k);
        e.goalSelector.addGoal(priority, g);
    }

    /**
     * Removes goals the way GoalSelector.removeGoal does, stopping any that is running first (removeAllGoals only
     * drops them from the set, so a running one keeps its MOVE/LOOK flags locked and the mob never moves again).
     */
    public static void drop(CurseEntity e, java.util.function.Predicate<net.minecraft.world.entity.ai.goal.Goal> which) {
        java.util.List<net.minecraft.world.entity.ai.goal.Goal> gone = new java.util.ArrayList<>();
        for (var w : e.goalSelector.getAvailableGoals()) if (which.test(w.getGoal())) gone.add(w.getGoal());
        gone.forEach(e.goalSelector::removeGoal);
    }

    public static long now(CurseEntity e) {
        return e.level().getGameTime();
    }
}
