package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Crawling Mouth (Grade 4, ai ambush_grab): lies flat in the grass with its lips sealed (clip "hide", looped on the
 * action controller) and does not move. When its prey comes within 4.5 blocks it springs (root motion at 6 t), the jaws
 * slam shut at 9 t, and if they close on the prey it holds the ankle: rooted for 1 s while the mouth hangs on. A hit
 * flushes it out of hiding; with nothing to hunt for 2 s it lies down again.
 */
public final class CrawlingMouth {
    private CrawlingMouth() {}

    public static void register() {
        CurseBehaviors.register("ambush_grab", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new Ambush(e));
                if (!e.state().contains("hidden")) hide(e);
                else if (e.state().getBoolean("hidden")) e.playAction("hide");
            }

            @Override
            public void tick(CurseEntity e) {
                var st = e.state();
                if (st.getBoolean("hidden")) {
                    e.getNavigation().stop();
                    e.setDeltaMovement(0, Math.min(0, e.getDeltaMovement().y), 0);
                    return;
                }
                boolean calm = (e.getTarget() == null || e.distanceTo(e.getTarget()) > 12) && !st.getBoolean("swing");
                int c = calm ? st.getInt("calm") + 1 : 0;
                st.putInt("calm", c);
                if (c > 40) hide(e);
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                if (e.state().getBoolean("hidden")) reveal(e);
                return amount;
            }
        });
    }

    static void hide(CurseEntity e) {
        e.state().putBoolean("hidden", true);
        e.state().putInt("calm", 0);
        e.getNavigation().stop();
        e.playAction("hide");
    }

    static void reveal(CurseEntity e) {
        e.state().putBoolean("hidden", false);
        e.state().putInt("calm", 0);
        if ("hide".equals(e.currentAction())) e.playAction("");
    }

    static final class Ambush extends LowAttackGoal {
        private Vec3 leapDir = Vec3.ZERO;

        Ambush(CurseEntity e) {
            super(e, 1.15);
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            if (e.state().getBoolean("hidden")) return;   // lies in wait: only the lunge breaks cover
            super.approach(t, gap);
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            return e.hasLineOfSight(t) && (!e.state().getBoolean("hidden") || gap <= a.reach());
        }

        @Override
        protected void started(CurseDef.Attack a, LivingEntity t) {
            e.state().putBoolean("hidden", false);
            super.started(a, t);
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (t == null) return;
            if (k == 6) {
                Vec3 d = t.position().subtract(e.position()).multiply(1, 0, 1);
                leapDir = d.lengthSqr() < 1e-4 ? Vec3.ZERO : d.normalize();
                double pow = Math.min(0.85, 0.25 + d.length() * 0.14);
                e.setDeltaMovement(leapDir.x * pow, 0.3, leapDir.z * pow);
                if (e.level() instanceof ServerLevel sl)   // grass torn up where it sprang from
                    sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SHORT_GRASS.defaultBlockState()),
                            e.getX(), e.getY() + 0.1, e.getZ(), 14, 0.5, 0.05, 0.5, 0.1);
            }
            if (k > a.contactT() && e.state().getBoolean("latched") && k <= a.contactT() + 11) {
                // holds on: the mouth stays clamped to the prey's ankle
                Vec3 at = t.position().subtract(leapDir.scale(0.55 + e.getBbWidth() * 0.5));
                e.setPos(at.x, t.getY(), at.z);
                e.setDeltaMovement(Vec3.ZERO);
                LowKit.face(e, t.position());
            }
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (CurseMelee.gap(e, t) <= 1.4) {
                if (LowKit.hurt(e, t, a.damage(), 0)) {
                    LowKit.root(t, 20);
                    e.state().putBoolean("latched", true);
                    if (e.level() instanceof ServerLevel sl)
                        sl.sendParticles(LowKit.dust(0xA01C2E, 1.0f), t.getX(), t.getY() + 0.25, t.getZ(), 10, 0.25, 0.1, 0.25, 0.02);
                }
            }
        }

        @Override
        protected void finished(CurseDef.Attack a, LivingEntity t) {
            e.state().putBoolean("latched", false);
            if (t != null) {   // lets go and scuttles back a few blocks
                Vec3 back = e.position().subtract(t.position()).multiply(1, 0, 1);
                if (back.lengthSqr() > 1e-4) back = back.normalize().scale(3);
                e.getNavigation().moveTo(e.getX() + back.x, e.getY(), e.getZ() + back.z, 1.3);
            }
        }
    }
}
