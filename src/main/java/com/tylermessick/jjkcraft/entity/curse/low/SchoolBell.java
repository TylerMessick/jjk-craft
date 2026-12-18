package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * School Bell (Grade 3, ai bell_toll): the toll. Its legs brace and the bell heaves back for a second (the tell), then
 * the clapper head strikes the lip (contact 20 t): a deep toll, and a shell of sound rolls out over the ground to
 * 7 blocks for 6 ticks; everything inside is stunned 1.5 s (unable to move, swing or dig) and takes 2 damage. Get
 * clear during the heave. Close up the clapper head bites.
 */
public final class SchoolBell {
    private SchoolBell() {}

    public static final double TOLL_RADIUS = 7;

    public static void register() {
        CurseBehaviors.register("bell_toll", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new Toll(e));
            }

            @Override
            public void tick(CurseEntity e) {
                long at = e.state().getLong("tollAt");
                long k = LowKit.now(e) - at;
                if (at > 0 && k >= 0 && k < 7 && e.level() instanceof ServerLevel sl) shell(e, sl, 0.8 + k * (TOLL_RADIUS - 0.8) / 6.0);
            }
        });
    }

    /** One step of the expanding toll: a low dome of gold sound at radius r, three latitudes, thinning as it spreads. */
    static void shell(CurseEntity e, ServerLevel sl, double r) {
        Vec3 c = e.position();
        for (int lat = 0; lat < 3; lat++) {
            double phi = Math.toRadians(8 + lat * 22), rr = r * Math.cos(phi), y = c.y + 0.15 + r * Math.sin(phi) * 0.45;
            int n = (int) Math.max(14, rr * 11);
            for (int i = 0; i < n; i++) {
                double a = (i + lat * 0.5) * Math.PI * 2 / n;
                double x = c.x + Math.sin(a) * rr, z = c.z + Math.cos(a) * rr;
                double gy = Math.max(y, LowKit.groundY(e, x, y + 1, z) + 0.12);
                sl.sendParticles(LowKit.dust(lat == 0 ? 0xFFD84A : 0xC89A30, 2.0f - lat * 0.4f), x, gy, z, 1, 0, 0, 0, 0);
            }
        }
    }

    static final class Toll extends LowAttackGoal {
        Toll(CurseEntity e) {
            super(e, 1.0);
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            return "toll".equals(a.id()) || e.hasLineOfSight(t);
        }

        @Override
        protected void started(CurseDef.Attack a, LivingEntity t) {
            if (!"toll".equals(a.id())) super.started(a, t);
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (!"toll".equals(a.id())) {
                super.contact(a, t);
                return;
            }
            LowKit.sound(e, "toll", 3.0f, 1f);
            e.state().putLong("tollAt", LowKit.now(e));
            for (LivingEntity v : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(TOLL_RADIUS), x -> x.isAlive() && !(x instanceof CurseEntity))) {
                if (v.distanceTo(e) > TOLL_RADIUS) continue;
                if (LowKit.hurt(e, v, a.damage(), 0.25)) {
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 9));
                    v.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 30, 3));
                    v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 2));
                }
            }
        }
    }
}
