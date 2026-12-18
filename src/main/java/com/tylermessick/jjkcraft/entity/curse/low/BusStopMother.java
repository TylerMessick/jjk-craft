package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Bus Stop Mother (Grade 3, ai unseen_approach): while anyone looks at her (within 35 degrees of their eye line and
 * in sight) she stands utterly still (clip "freeze"); the moment every eye is off her she glides at you fast. Unseen and
 * close she embraces (contact 13 t: 6 damage, held). Stare at her from close up and the bundle in her arms wails
 * (contact 12 t, everyone within 5 blocks: dizzy and darkened). So: keep her in view, and keep your distance.
 */
public final class BusStopMother {
    private BusStopMother() {}

    public static final double WATCH_DEG = 35;

    public static void register() {
        CurseBehaviors.register("unseen_approach", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new Approach(e));
            }

            @Override
            public void tick(CurseEntity e) {
                boolean watched = false;
                for (Player p : e.level().players()) {
                    if (p.isSpectator() || !p.isAlive() || p.distanceToSqr(e) > 32 * 32) continue;
                    if (LowKit.looking(p, e, WATCH_DEG)) {
                        watched = true;
                        break;
                    }
                }
                var st = e.state();
                boolean was = st.getBoolean("watched");
                st.putBoolean("watched", watched);
                if (watched) {
                    if (!st.getBoolean("swing")) {
                        e.getNavigation().stop();
                        e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
                        if (!was) st.putFloat("frozenYaw", e.getYRot());
                        e.setYRot(st.getFloat("frozenYaw"));
                        e.yBodyRot = st.getFloat("frozenYaw");
                        if (!"freeze".equals(e.currentAction())) e.playAction("freeze");
                    }
                } else if ("freeze".equals(e.currentAction())) {
                    e.playAction("");
                }
            }
        });
    }

    static final class Approach extends LowAttackGoal {
        Approach(CurseEntity e) {
            super(e, 1.8);
        }

        boolean watched() {
            return e.state().getBoolean("watched");
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            if (watched()) return;   // still as a post while seen
            super.approach(t, gap);
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            if ("wail".equals(a.id())) return watched() && gap <= a.reach();
            return !watched() && e.hasLineOfSight(t);
        }

        @Override
        protected void started(CurseDef.Attack a, LivingEntity t) {
            if (!"wail".equals(a.id())) super.started(a, t);
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (!"wail".equals(a.id())) {
                if (CurseMelee.gap(e, t) <= a.reach() * 1.25 + 0.25 && LowKit.hurt(e, t, a.damage(), 0))
                    t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2));
                return;
            }
            LowKit.sound(e, "wail", 1.6f, 1f);
            Vec3 bundle = e.position().add(0, e.getBbHeight() * 0.55, 0);
            if (e.level() instanceof ServerLevel sl) {
                // the scream: three dark shells pushing out from the bundle, a dome over the ground
                for (int s = 1; s <= 3; s++) {
                    double r = s * 1.4;
                    for (int lat = 0; lat < 3; lat++) {
                        double phi = Math.toRadians(lat * 28), rr = r * Math.cos(phi), y = bundle.y - 0.8 + r * Math.sin(phi) * 0.8;
                        int n = (int) (rr * 9);
                        for (int i = 0; i < n; i++) {
                            double ang = i * Math.PI * 2 / n + s;
                            sl.sendParticles(LowKit.dust(s == 1 ? 0xFF2A3A : 0x5A0A18, 1.1f), bundle.x + Math.sin(ang) * rr, y, bundle.z + Math.cos(ang) * rr,
                                    1, 0, 0, 0, 0);
                        }
                    }
                }
            }
            for (LivingEntity v : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(a.reach()), x -> x.isAlive() && !(x instanceof CurseEntity))) {
                if (v.distanceTo(e) > a.reach() + 0.5) continue;
                if (LowKit.hurt(e, v, a.damage(), 0.6)) {
                    v.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
                    v.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                }
            }
        }
    }
}
