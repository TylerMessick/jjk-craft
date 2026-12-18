package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Hospital Hand (Grade 3, ai wall_reach): it knows where you are through walls, and its arms lengthen (clip
 * "attack_grab": the arms swing level and four segments slide out, 4.5 blocks) through up to 2 blocks of wall to grab
 * you (contact 14 t) and drag you toward it. Where a wall stands in the way the arms burst through it in a spray of
 * its blocks. Up close it claws.
 */
public final class HospitalHand {
    private HospitalHand() {}

    public static final int WALL_MAX = 2;

    public static void register() {
        CurseBehaviors.register("wall_reach", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                // senses its prey through walls (no line of sight needed to choose a target)
                e.targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(e, Player.class, 10, false, false, p -> true));
                e.goalSelector.addGoal(2, new Reach(e));
            }
        });
    }

    static Vec3 chest(LivingEntity l) {
        return l.position().add(0, l.getBbHeight() * 0.6, 0);
    }

    static Vec3 shoulders(CurseEntity e) {
        double yaw = Math.toRadians(e.getYRot());
        return e.position().add(-Math.sin(yaw) * 0.45, e.getBbHeight() * 0.72, Math.cos(yaw) * 0.45);
    }

    static final class Reach extends LowAttackGoal {
        Reach(CurseEntity e) {
            super(e, 1.0);
        }

        private int walls(LivingEntity t) {
            return LowKit.blocksBetween(e, shoulders(e), chest(t));
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            if (gap <= 4.6 && walls(t) <= WALL_MAX) {
                e.getNavigation().stop();   // close enough: waits for the arms to be ready
                LowKit.face(e, t.position());
                return;
            }
            super.approach(t, gap);
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            if ("grab".equals(a.id())) return gap >= 1.0 && walls(t) <= WALL_MAX;
            return e.hasLineOfSight(t);
        }

        @Override
        protected boolean lookDuringSwing() {
            return true;
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (!"grab".equals(a.id()) || t == null || !(e.level() instanceof ServerLevel sl)) return;
            LowKit.face(e, t.position());
            if (k < 10 || k > a.contactT()) return;
            // the arms' leading tips race out along the line, leaving a thin trail of cursed energy
            double f = (k - 9) / (double) (a.contactT() - 9);
            Vec3 s = shoulders(e), tip = s.add(chest(t).subtract(s).scale(f));
            double yaw = Math.toRadians(e.getYRot());
            Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw)).scale(0.3);
            for (Vec3 off : new Vec3[]{side, side.reverse()})
                LowKit.line(sl, LowKit.dust(0x7AF0FF, 0.6f), s.add(off), tip.add(off.scale(0.4)), 0.45, Vec3.ZERO, 0);
            BlockPos wall = LowKit.firstBlock(e, s, tip);
            if (wall != null && k % 2 == 0) {   // bursting through the wall
                var bp = new BlockParticleOption(ParticleTypes.BLOCK, e.level().getBlockState(wall));
                sl.sendParticles(bp, wall.getX() + 0.5, wall.getY() + 0.5, wall.getZ() + 0.5, 12, 0.35, 0.35, 0.35, 0.12);
            }
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (!"grab".equals(a.id())) {
                super.contact(a, t);
                return;
            }
            if (CurseMelee.gap(e, t) > a.reach() * 1.15 + 0.25 || walls(t) > WALL_MAX) return;   // got out of reach
            if (LowKit.hurt(e, t, a.damage(), 0)) {
                Vec3 pull = e.position().subtract(t.position()).multiply(1, 0, 1);
                if (pull.lengthSqr() > 1e-4) pull = pull.normalize().scale(0.75);
                t.setDeltaMovement(pull.x, 0.25, pull.z);
                t.hurtMarked = true;
                if (e.level() instanceof ServerLevel sl)
                    sl.sendParticles(LowKit.dust(0x7AF0FF, 1.2f), t.getX(), t.getY() + t.getBbHeight() * 0.6, t.getZ(), 12, 0.3, 0.3, 0.3, 0);
            }
        }
    }
}
