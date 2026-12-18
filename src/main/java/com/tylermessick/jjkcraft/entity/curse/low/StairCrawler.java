package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Stair Crawler (Grade 3, ai wall_climber): runs straight at its prey on six limbs, and a wall in the way is just more
 * floor: it climbs (clip "climb", the body pitched flat against the wall, looped on the action controller). From above,
 * or from a few blocks off, it drops or leaps onto you (pounce, contact 9 t: slowed); up close its extra arms rake twice
 * (contacts 7 t and 10 t). It takes no fall damage.
 */
public final class StairCrawler {
    private StairCrawler() {}

    public static void register() {
        CurseBehaviors.register("wall_climber", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new Hunt(e));
                e.state().putBoolean("climbing", false);
            }

            @Override
            public void tick(CurseEntity e) {
                LowKit.senseThroughWalls(e, 16);   // hears its prey on the other side of a wall or floor
                var st = e.state();
                boolean climbing = st.getBoolean("climbing");
                if (e.horizontalCollision && e.getTarget() != null && !st.getBoolean("swing")) {
                    Vec3 v = e.getDeltaMovement();
                    e.setDeltaMovement(v.x, 0.24, v.z);
                    e.fallDistance = 0;
                    st.putInt("off", 0);
                    if (!climbing) {
                        st.putBoolean("climbing", true);
                        e.playAction("climb");
                    }
                } else if (climbing) {
                    int off = st.getInt("off") + 1;
                    st.putInt("off", off);
                    if (off > 4 || e.onGround()) {
                        st.putBoolean("climbing", false);
                        if ("climb".equals(e.currentAction())) e.playAction("");
                    }
                }
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                return src.is(DamageTypeTags.IS_FALL) ? 0 : amount;
            }
        });
    }

    static final class Hunt extends LowAttackGoal {
        Hunt(CurseEntity e) {
            super(e, 1.15);
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            if (e.distanceTo(t) < 20) {
                // straight at it: walls are climbed rather than walked around
                e.getNavigation().stop();
                e.getMoveControl().setWantedPosition(t.getX(), t.getY(), t.getZ(), speed);
            } else {
                super.approach(t, gap);
            }
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            if ("pounce".equals(a.id())) {
                double dy = e.getY() - t.getY(), h = Math.hypot(e.getX() - t.getX(), e.getZ() - t.getZ());
                return (dy >= 1.5 && h <= 4.5) || (e.onGround() && gap >= 1.4 && e.hasLineOfSight(t));
            }
            return e.hasLineOfSight(t);
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (t == null) return;
            if ("pounce".equals(a.id()) && k == 3) {
                Vec3 d = t.position().subtract(e.position());
                Vec3 h = d.multiply(1, 0, 1);
                double above = -d.y;
                Vec3 dir = h.lengthSqr() < 1e-4 ? Vec3.ZERO : h.normalize();
                double pow = Math.min(0.9, 0.2 + h.length() * 0.17);
                e.setDeltaMovement(dir.x * pow, above > 1.0 ? -0.1 : 0.38, dir.z * pow);
                e.state().putBoolean("climbing", false);
            }
            if ("scratch".equals(a.id()) && k == 10 && CurseMelee.gap(e, t) <= a.reach() * 1.25 + 0.25 && e.hasLineOfSight(t))
                LowKit.hurt(e, t, a.damage() * 0.6f, 0.15);
            LowKit.face(e, t.position());
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (!"pounce".equals(a.id())) {
                super.contact(a, t);
                return;
            }
            if (CurseMelee.gap(e, t) <= 1.6 && LowKit.hurt(e, t, a.damage(), 0.3))
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
        }
    }
}
