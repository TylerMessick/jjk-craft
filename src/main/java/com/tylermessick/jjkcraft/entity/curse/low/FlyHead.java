package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Fly Head (Grade 4, ai swarm_nip): flies in a swarm of 3 to 5. Each circles its target at head height on its own
 * phase, rears back and darts in to nip (contact 5 t), then is swept back into the circle. Hurting one turns the whole
 * swarm on the attacker. Curses other than Fly Head that use swarm_nip keep the world's ground hit-and-run.
 */
public final class FlyHead {
    private FlyHead() {}

    static boolean flies(CurseEntity e) {
        return "fly_head".equals(e.curseId());
    }

    public static void register() {
        CurseBehavior ground = CurseMelee.behaviour(CurseMelee.Options.SWARM);
        CurseBehaviors.register(CurseMelee.SWARM_NIP, new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                if (!flies(e)) {
                    ground.goals(e);
                    return;
                }
                e.goalSelector.removeAllGoals(g -> g instanceof RandomStrollGoal);
                e.setNoGravity(true);
                e.goalSelector.addGoal(2, new Swarm(e));
            }

            @Override
            public void tick(CurseEntity e) {
                if (!flies(e)) return;
                e.setNoGravity(true);
                e.fallDistance = 0;
                if (e.getTarget() == null) hover(e, 1.4, 0.07);
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                if (flies(e) && src.getEntity() instanceof LivingEntity a && a != e) {
                    for (CurseEntity o : e.level().getEntitiesOfClass(CurseEntity.class, e.getBoundingBox().inflate(10), FlyHead::flies))
                        if (o != e && o.getTarget() == null) o.setTarget(a);
                }
                return amount;
            }

            @Override
            public void died(CurseEntity e, DamageSource src) {
                e.setNoGravity(false);
            }
        });
    }

    static double phase(CurseEntity e) {
        return (e.getId() * 0.6180339887) % 1.0 * Math.PI * 2;
    }

    /** Idle flight: a slow loop around where it first hovered, a block or two over the ground. */
    static void hover(CurseEntity e, double height, double speed) {
        var st = e.state();
        if (!st.contains("hx")) {
            st.putDouble("hx", e.getX());
            st.putDouble("hz", e.getZ());
        }
        double t = LowKit.now(e) * 0.04 + phase(e);
        double x = st.getDouble("hx") + Math.sin(t) * 1.3, z = st.getDouble("hz") + Math.cos(t * 0.8) * 1.3;
        double y = LowKit.groundY(e, x, e.getY() + 1, z) + height + Math.sin(t * 2.7) * 0.25;
        LowKit.fly(e, new Vec3(x, y, z), speed, null);
    }

    static final class Swarm extends LowAttackGoal {
        Swarm(CurseEntity e) {
            super(e, 1.0);
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            double a = LowKit.now(e) * 0.09 + phase(e);
            double r = 2.1 + 0.4 * Math.sin(a * 0.7);
            Vec3 dest = t.position().add(Math.sin(a) * r, t.getBbHeight() * 0.7 + 0.35 * Math.sin(a * 2.3), Math.cos(a) * r);
            LowKit.fly(e, dest, 0.34, t.getEyePosition());
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            return e.hasLineOfSight(t);
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (t == null) return;
            Vec3 to = t.getEyePosition().subtract(0, 0.3, 0).subtract(e.position());
            Vec3 dir = to.lengthSqr() < 1e-4 ? Vec3.ZERO : to.normalize();
            if (k <= 3) e.setDeltaMovement(dir.scale(-0.08).add(0, 0.03, 0));          // rears back
            else if (k == 4) e.setDeltaMovement(dir.scale(Math.min(0.7, to.length() * 0.45)));   // darts in
            else if (k > 6) e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(dir.scale(-0.05)).add(0, 0.02, 0));
            LowKit.face(e, t.getEyePosition());
        }
    }

    static AABB around(CurseEntity e, double r) {
        return e.getBoundingBox().inflate(r);
    }
}
