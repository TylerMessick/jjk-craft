package com.tylermessick.jjkcraft.entity.curse;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.world.CurseVisibility;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The default curse fighting (ai "melee_basic" and "swarm_nip"), driven entirely by the data's attacks: walk to the
 * target, and when an attack is off cooldown and the target is inside its reach, stop, play the attack's anim
 * ({@link CurseEntity#playAction}), land the hit on the attack's contact tick (contact_t, default 8) if the target is
 * still in reach, hold still through recovery_t, then go again. "swarm_nip" darts back off the target at an angle
 * after every nip, so a group circles and pecks instead of stacking up.
 * <p>
 * Curse owners can reuse the pieces: {@code new CurseMelee.AttackGoal(e, options)} in their own {@code goals}, and
 * {@link #hit} to land any attack with the same rules (fear damage on non-sorcerers, knockback by tier).
 */
public final class CurseMelee {
    private CurseMelee() {}

    public static final String MELEE_BASIC = "melee_basic", SWARM_NIP = "swarm_nip";

    /** speed: navigation speed modifier; hitAndRun: back off after each swing, retreatDist blocks for retreatT ticks. */
    public record Options(double speed, boolean hitAndRun, double retreatDist, int retreatT) {
        public static final Options MELEE = new Options(1.0, false, 0, 0);
        public static final Options SWARM = new Options(1.15, true, 4.5, 16);
    }

    static void register() {
        CurseBehaviors.register(MELEE_BASIC, behaviour(Options.MELEE));
        CurseBehaviors.register(SWARM_NIP, behaviour(Options.SWARM));
    }

    /** A behaviour that only adds the attack goal with these options. */
    public static CurseBehavior behaviour(Options o) {
        return new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new AttackGoal(e, o));
            }
        };
    }

    /** The attacks a curse fights with: its data's, or one plain strike when it has no data yet. */
    public static List<CurseDef.Attack> attacks(CurseEntity e) {
        return e.def().map(CurseDef::attacks).filter(l -> !l.isEmpty()).orElseGet(() -> List.of(new CurseDef.Attack("strike",
                (float) e.getAttributeValue(Attributes.ATTACK_DAMAGE), 1.2f + e.getBbWidth() * 0.4f, 24, "attack")));
    }

    /** Gap between two hitboxes (0 when they touch or overlap). */
    public static double gap(Entity a, Entity b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        double h = Math.max(0, Math.sqrt(dx * dx + dz * dz) - (a.getBbWidth() + b.getBbWidth()) * 0.5);
        double v = Math.max(0, Math.max(b.getBoundingBox().minY - a.getBoundingBox().maxY, a.getBoundingBox().minY - b.getBoundingBox().maxY));
        return Math.sqrt(h * h + v * v);
    }

    /**
     * Lands one attack on {@code t}: fear damage (jjkcraft:fear, bypasses armor) plus a moment of dread (Slowness) on
     * someone who cannot see curses, an ordinary mob attack otherwise; knockback grows with the curse's tier.
     */
    public static boolean hit(CurseEntity e, LivingEntity t, CurseDef.Attack a) {
        boolean sees = CurseVisibility.seesCurses(t);
        DamageSource src = sees ? e.damageSources().mobAttack(e) : CurseVisibility.fear(e);
        if (!t.hurt(src, a.damage())) return false;
        int tier = CurseGrades.tier(e.grade());
        double yaw = Math.toRadians(e.getYRot());
        t.knockback(0.2 + 0.12 * tier, Math.sin(yaw), -Math.cos(yaw));
        if (!sees) t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 0, false, false, true));
        e.setLastHurtMob(t);
        return true;
    }

    /** Approach, swing on contact tick, respect cooldown_t and reach; optional hit-and-run. */
    public static class AttackGoal extends Goal {
        protected final CurseEntity e;
        protected final Options o;
        private final Map<String, Long> readyAt = new HashMap<>();
        private CurseDef.Attack swing;
        private int swingT, repath, retreatLeft;
        private Vec3 retreatTo;

        public AttackGoal(CurseEntity e, Options o) {
            this.e = e;
            this.o = o;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            LivingEntity t = e.getTarget();
            return t != null && t.isAlive() && e.isAlive();
        }

        @Override
        public boolean canContinueToUse() {
            if (swing != null) return e.isAlive();
            LivingEntity t = e.getTarget();
            return t != null && t.isAlive() && e.isAlive() && e.isWithinRestriction(t.blockPosition());
        }

        @Override
        public void start() {
            repath = 0;
            e.setAggressive(true);
        }

        @Override
        public void stop() {
            swing = null;
            retreatLeft = 0;
            e.setAggressive(false);
            e.getNavigation().stop();
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        /** True while an attack is wound up or recovering. */
        public boolean swinging() {
            return swing != null;
        }

        @Override
        public void tick() {
            LivingEntity t = e.getTarget();
            if (swing != null) {
                swingT++;
                if (t != null) e.getLookControl().setLookAt(t, 30f, 30f);
                if (swingT == swing.contactT() && t != null && t.isAlive()
                        && gap(e, t) <= swing.reach() * 1.25 + 0.25 && e.hasLineOfSight(t)) {
                    hit(e, t, swing);
                }
                if (swingT >= swing.contactT() + swing.recoveryT()) {
                    swing = null;
                    if (o.hitAndRun() && t != null) startRetreat(t);
                }
                return;
            }
            if (t == null) return;
            e.getLookControl().setLookAt(t, 30f, 30f);
            if (retreatLeft > 0) {
                retreatLeft--;
                if (retreatLeft % 6 == 0 || e.getNavigation().isDone())
                    e.getNavigation().moveTo(retreatTo.x, retreatTo.y, retreatTo.z, o.speed() * 1.2);
                return;
            }
            long now = e.level().getGameTime();
            double gap = gap(e, t);
            CurseDef.Attack a = pick(gap, now);
            if (a != null && e.hasLineOfSight(t)) {
                swing = a;
                swingT = 0;
                readyAt.put(a.id(), now + Math.max(a.cooldownT(), a.contactT() + a.recoveryT()));
                e.getNavigation().stop();
                e.playAction(a.anim());
                return;
            }
            if (--repath <= 0) {
                repath = 4 + e.getRandom().nextInt(6);
                if (!e.getNavigation().moveTo(t, o.speed())) repath += 10;
            }
        }

        /** The hardest-hitting attack that is ready and reaches. */
        protected CurseDef.Attack pick(double gap, long now) {
            CurseDef.Attack best = null;
            for (CurseDef.Attack a : attacks(e)) {
                if (a.reach() < gap || readyAt.getOrDefault(a.id(), Long.MIN_VALUE) > now) continue;
                if (best == null || a.damage() > best.damage()) best = a;
            }
            return best;
        }

        private void startRetreat(LivingEntity t) {
            Vec3 away = e.position().subtract(t.position()).multiply(1, 0, 1);
            if (away.lengthSqr() < 1e-4) away = new Vec3(e.getRandom().nextGaussian(), 0, e.getRandom().nextGaussian());
            double turn = Math.toRadians(e.getRandom().nextBoolean() ? 50 : -50);
            Vec3 dir = away.normalize().yRot((float) turn);
            retreatTo = e.position().add(dir.scale(o.retreatDist()));
            retreatLeft = o.retreatT();
            e.getNavigation().moveTo(retreatTo.x, retreatTo.y, retreatTo.z, o.speed() * 1.2);
        }
    }
}
