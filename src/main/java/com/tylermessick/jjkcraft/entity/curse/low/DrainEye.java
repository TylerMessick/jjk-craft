package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.phys.Vec3;

/**
 * Drain Eye (Grade 4, ai drain_gaze): rooted in its drain and never moves. From afar it stares: the eye fixes and
 * trembles for a second (a thin line of its gaze telegraphs it), then the stare lands at 20 t if it can still see you:
 * weakened and dizzy. Up close its hair lashes. Hit it and it may sink back through the grate for 2 s, untouchable,
 * then rise again.
 */
public final class DrainEye {
    private DrainEye() {}

    public static void register() {
        CurseBehaviors.register("drain_gaze", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.removeAllGoals(g -> g instanceof RandomStrollGoal);
                var kb = e.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
                if (kb != null) kb.setBaseValue(1.0);
                e.goalSelector.addGoal(2, new Stare(e));
                if (e.state().getBoolean("sub")) e.playAction("submerge");
            }

            @Override
            public void tick(CurseEntity e) {
                e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
                if (e.state().getBoolean("sub") && LowKit.now(e) >= e.state().getLong("subUntil")) {
                    e.state().putBoolean("sub", false);
                    e.playAction("spawn");   // rises out of the grate again
                    splash(e);
                }
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                if (e.state().getBoolean("sub")) return 0;
                if (amount < e.getHealth() && !e.state().getBoolean("swing") && e.getRandom().nextFloat() < 0.35f) {
                    e.state().putBoolean("sub", true);
                    e.state().putLong("subUntil", LowKit.now(e) + 40);
                    e.playAction("submerge");
                    splash(e);
                }
                return amount;
            }
        });
    }

    static void splash(CurseEntity e) {
        if (e.level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.SPLASH, e.getX(), e.getY() + 0.15, e.getZ(), 16, 0.3, 0.05, 0.3, 0.1);
            sl.sendParticles(ParticleTypes.BUBBLE_POP, e.getX(), e.getY() + 0.1, e.getZ(), 8, 0.25, 0.02, 0.25, 0.02);
        }
    }

    static Vec3 eye(CurseEntity e) {
        return e.position().add(0, e.getBbHeight() * 0.95, 0);
    }

    static final class Stare extends LowAttackGoal {
        Stare(CurseEntity e) {
            super(e, 0);
        }

        @Override
        protected boolean enabled() {
            return !e.state().getBoolean("sub");
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            LowKit.face(e, t.position());   // turns in place; it cannot leave its drain
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            return e.hasLineOfSight(t) && (!"glare".equals(a.id()) || gap > 2.5);
        }

        @Override
        protected void started(CurseDef.Attack a, LivingEntity t) {
            LowKit.sound(e, "glare".equals(a.id()) ? "glare" : "attack", 1f, 1f);
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (t == null) return;
            LowKit.face(e, t.position());
            if ("glare".equals(a.id()) && k >= 4 && k < a.contactT() && k % 2 == 0 && e.hasLineOfSight(t) && e.level() instanceof ServerLevel sl)
                LowKit.line(sl, LowKit.dust(0xFFD23A, 0.45f), eye(e), t.getEyePosition(), 0.7, Vec3.ZERO, 0);
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (!"glare".equals(a.id())) {
                super.contact(a, t);
                return;
            }
            if (!e.hasLineOfSight(t)) return;   // broke line of sight in time
            if (e.level() instanceof ServerLevel sl) {
                LowKit.line(sl, LowKit.dust(0xFFE070, 1.8f), eye(e), t.getEyePosition(), 0.22, Vec3.ZERO, 0);
                sl.sendParticles(LowKit.dust(0xFFF0A0, 1.6f), t.getX(), t.getEyeY(), t.getZ(), 10, 0.2, 0.2, 0.2, 0);
            }
            if (LowKit.hurt(e, t, a.damage(), 0)) {
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
                t.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 70, 0));
            }
        }
    }
}
