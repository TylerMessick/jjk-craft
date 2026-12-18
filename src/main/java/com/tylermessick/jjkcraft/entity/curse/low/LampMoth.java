package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.phys.Vec3;

/**
 * Lamp Moth (Grade 4, ai lamp_dive): flies circles three blocks over its prey with its lantern lit. It folds its wings
 * high and dives (from 7 t) through the prey in a cone of scale dust (contact 10 t): blinded 2.5 s. It is drawn to
 * light: someone holding a torch or a lantern is circled faster and dived at twice as often.
 */
public final class LampMoth {
    private LampMoth() {}

    public static void register() {
        CurseBehaviors.register("lamp_dive", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.removeAllGoals(g -> g instanceof RandomStrollGoal);
                e.setNoGravity(true);
                e.goalSelector.addGoal(2, new Dive(e));
            }

            @Override
            public void tick(CurseEntity e) {
                e.setNoGravity(true);
                e.fallDistance = 0;
                if (e.getTarget() == null) FlyHead.hover(e, 2.2, 0.06);
                if (e.tickCount % 7 == 0 && e.level() instanceof ServerLevel sl)   // an ember drifts down from the lantern
                    sl.sendParticles(LowKit.dust(0xFFB040, 0.5f), e.getX(), e.getY() + 0.35, e.getZ(), 1, 0.08, 0.02, 0.08, 0);
            }

            @Override
            public void died(CurseEntity e, DamageSource src) {
                e.setNoGravity(false);
            }
        });
    }

    static final class Dive extends LowAttackGoal {
        private Vec3 diveDir = Vec3.ZERO;

        Dive(CurseEntity e) {
            super(e, 1.0);
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            boolean lit = LowKit.holdsLight(t);
            double a = LowKit.now(e) * (lit ? 0.07 : 0.045) + FlyHead.phase(e);
            Vec3 dest = t.position().add(Math.sin(a) * 3.6, 2.8 + 0.3 * Math.sin(a * 3), Math.cos(a) * 3.6);
            LowKit.fly(e, dest, lit ? 0.3 : 0.22, t.getEyePosition());
        }

        @Override
        protected long cooldown(CurseDef.Attack a) {
            LivingEntity t = e.getTarget();
            long c = super.cooldown(a);
            return t != null && LowKit.holdsLight(t) ? c / 2 : c;
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (t == null) return;
            if (k < 7) {
                e.setDeltaMovement(e.getDeltaMovement().scale(0.6).add(0, 0.04, 0));   // rises as the wings fold up
            } else if (k == 7) {
                Vec3 to = t.getEyePosition().subtract(0, 0.4, 0).subtract(e.position());
                diveDir = to.lengthSqr() < 1e-4 ? new Vec3(0, -1, 0) : to.normalize();
                e.setDeltaMovement(diveDir.scale(Math.min(0.9, 0.35 + to.length() * 0.18)));
            } else if (k > 12) {
                e.setDeltaMovement(e.getDeltaMovement().scale(0.7).add(0, 0.06, 0));   // pulls up out of the dive
            }
            if (k >= 7 && k <= 12 && e.level() instanceof ServerLevel sl)   // the dust trail it sheds
                sl.sendParticles(LowKit.dust(0xE8D8A0, 1.1f), e.getX(), e.getY() + 0.5, e.getZ(), 3, 0.2, 0.1, 0.2, 0);
            LowKit.face(e, t.position());
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (e.level() instanceof ServerLevel sl) {
                // a cone of scale dust thrown ahead along the dive
                Vec3 o = e.position().add(0, 0.5, 0);
                for (int i = 0; i < 4; i++) {
                    for (int j = 0; j < 8; j++) {
                        double r = 0.15 + i * 0.25, ang = j * Math.PI / 4 + i;
                        Vec3 side = diveDir.cross(new Vec3(0, 1, 0));
                        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
                        side = side.normalize();
                        Vec3 up = side.cross(diveDir).normalize();
                        Vec3 p = o.add(diveDir.scale(i * 0.6)).add(side.scale(Math.cos(ang) * r)).add(up.scale(Math.sin(ang) * r));
                        sl.sendParticles(LowKit.dust(i % 2 == 0 ? 0xF0E4B8 : 0xC8B070, 1.2f), p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0);
                    }
                }
                sl.sendParticles(ParticleTypes.WHITE_ASH, o.x, o.y, o.z, 20, 0.6, 0.4, 0.6, 0.02);
            }
            if (CurseMelee.gap(e, t) <= 2.4) {
                if (LowKit.hurt(e, t, a.damage(), 0.2)) t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0));
            }
        }
    }
}
