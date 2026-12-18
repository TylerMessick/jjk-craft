package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/**
 * The fighting loop every Grade 4 and Grade 3 curse builds on (same rules as {@link CurseMelee.AttackGoal}: approach,
 * pick the strongest ready attack that reaches, play its anim, land it on its contact_t, hold through recovery_t), with
 * hooks so each curse decides where it stands ({@link #approach}), which attack may start ({@link #allowed}), what
 * happens during the swing ({@link #during}) and what the contact does ({@link #contact}).
 */
public class LowAttackGoal extends Goal {
    protected final CurseEntity e;
    protected final double speed;
    protected final Map<String, Long> readyAt = new HashMap<>();
    protected CurseDef.Attack swing;
    protected int swingT;
    private int repath;

    public LowAttackGoal(CurseEntity e, double speed) {
        this.e = e;
        this.speed = speed;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    /** False to sit the fight out (hidden, submerged...). */
    protected boolean enabled() {
        return true;
    }

    @Override
    public boolean canUse() {
        LivingEntity t = e.getTarget();
        return t != null && t.isAlive() && e.isAlive() && enabled();
    }

    @Override
    public boolean canContinueToUse() {
        if (swing != null) return e.isAlive();
        return canUse();
    }

    @Override
    public void start() {
        repath = 0;
        e.setAggressive(true);
    }

    @Override
    public void stop() {
        swing = null;
        e.state().putBoolean("swing", false);
        e.setAggressive(false);
        e.getNavigation().stop();
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    public boolean swinging() {
        return swing != null;
    }

    @Override
    public void tick() {
        LivingEntity t = e.getTarget();
        if (swing != null) {
            swingT++;
            if (t != null && lookDuringSwing()) e.getLookControl().setLookAt(t, 30f, 30f);
            during(swing, t, swingT);
            if (swingT == swing.contactT() && t != null && t.isAlive()) contact(swing, t);
            if (swingT >= swing.contactT() + swing.recoveryT()) {
                CurseDef.Attack done = swing;
                swing = null;
                e.state().putBoolean("swing", false);
                finished(done, t);
            }
            return;
        }
        if (t == null) return;
        e.getLookControl().setLookAt(t, 30f, 30f);
        long now = LowKit.now(e);
        double gap = CurseMelee.gap(e, t);
        CurseDef.Attack a = pick(t, gap, now);
        if (a != null) {
            begin(a, t, now);
            return;
        }
        approach(t, gap);
    }

    protected void begin(CurseDef.Attack a, LivingEntity t, long now) {
        swing = a;
        swingT = 0;
        readyAt.put(a.id(), now + cooldown(a));
        e.getNavigation().stop();
        e.playAction(a.anim());
        e.state().putBoolean("swing", true);
        started(a, t);
    }

    protected long cooldown(CurseDef.Attack a) {
        return Math.max(a.cooldownT(), a.contactT() + a.recoveryT());
    }

    /** Walks to the target (path refreshed every few ticks). */
    protected void approach(LivingEntity t, double gap) {
        if (--repath <= 0) {
            repath = 4 + e.getRandom().nextInt(6);
            if (!e.getNavigation().moveTo(t, speed)) repath += 10;
        }
    }

    /** The strongest ready attack that reaches and is allowed now. */
    protected CurseDef.Attack pick(LivingEntity t, double gap, long now) {
        CurseDef.Attack best = null;
        for (CurseDef.Attack a : CurseMelee.attacks(e)) {
            if (a.reach() < gap || readyAt.getOrDefault(a.id(), Long.MIN_VALUE) > now || !allowed(a, t, gap)) continue;
            if (best == null || a.damage() > best.damage()) best = a;
        }
        return best;
    }

    /** Extra conditions for an attack to start (default: the curse can see the target). */
    protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
        return e.hasLineOfSight(t);
    }

    protected boolean lookDuringSwing() {
        return true;
    }

    /** The attack's anim just started. Default: the curse's attack sound. */
    protected void started(CurseDef.Attack a, LivingEntity t) {
        LowKit.sound(e, "attack", 1f, 0.95f + e.getRandom().nextFloat() * 0.1f);
    }

    /** Every tick of the swing (root motion, telegraphs). */
    protected void during(CurseDef.Attack a, LivingEntity t, int tick) {}

    /** The contact tick. Default: a plain hit if the target is still in reach and in sight. */
    protected void contact(CurseDef.Attack a, LivingEntity t) {
        if (CurseMelee.gap(e, t) <= a.reach() * 1.25 + 0.25 && e.hasLineOfSight(t)) CurseMelee.hit(e, t, a);
    }

    /** The swing's recovery ended. */
    protected void finished(CurseDef.Attack a, LivingEntity t) {}
}
