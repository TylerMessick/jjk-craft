package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Grass Lurker (Grade 4, ai snare_rake): from range it rears and drives its forelegs into the ground; roots race along
 * the ground to where the prey stood when it reared (3 to 11 t) and burst up in five spikes (contact 11 t): whoever is
 * still on that spot is snared (Slowness III 3 s, rooted 1 s). Step off the line to dodge. Up close a foreleg rakes.
 */
public final class GrassLurker {
    private GrassLurker() {}

    public static void register() {
        CurseBehaviors.register("snare_rake", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new Fight(e));
            }
        });
    }

    static final class Fight extends LowAttackGoal {
        private Vec3 aim = Vec3.ZERO;

        Fight(CurseEntity e) {
            super(e, 1.05);
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            if (!e.hasLineOfSight(t)) return false;
            return !"snare".equals(a.id()) || gap >= 1.8;
        }

        @Override
        protected void started(CurseDef.Attack a, LivingEntity t) {
            aim = t.position();
            super.started(a, t);
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (!"snare".equals(a.id()) || !(e.level() instanceof ServerLevel sl)) return;
            int from = 3, to = a.contactT();
            if (k < from || k > to) return;
            // the roots run under the turf: a churn of earth and grass at the head of the run, two steps a tick
            Vec3 start = e.position();
            for (int s = 0; s < 2; s++) {
                double f = Math.min(1, (k - from + s * 0.5) / (double) (to - from));
                Vec3 p = start.add(aim.subtract(start).scale(f));
                double gy = LowKit.groundY(e, p.x, p.y + 1, p.z);
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()), p.x, gy + 0.05, p.z, 4, 0.12, 0.02, 0.12, 0.05);
                sl.sendParticles(LowKit.dust(0x3C5A22, 0.9f), p.x, gy + 0.15, p.z, 2, 0.1, 0.05, 0.1, 0);
            }
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (!"snare".equals(a.id())) {
                super.contact(a, t);
                return;
            }
            if (e.level() instanceof ServerLevel sl) {
                double gy = LowKit.groundY(e, aim.x, aim.y + 1, aim.z);
                // five root spikes burst up in a star around the spot, leaning outward as they rise
                for (int i = 0; i < 5; i++) {
                    double ang = i * Math.PI * 2 / 5 + 0.3;
                    for (int h = 0; h < 8; h++) {
                        double r = 0.25 + h * 0.06, y = gy + h * 0.2;
                        double x = aim.x + Math.sin(ang) * r, z = aim.z + Math.cos(ang) * r;
                        sl.sendParticles(LowKit.dust(h < 4 ? 0x4A3A22 : 0x5E7A32, 1.3f - h * 0.08f), x, y, z, 1, 0.02, 0.02, 0.02, 0);
                    }
                }
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()), aim.x, gy + 0.2, aim.z, 24, 0.4, 0.2, 0.4, 0.15);
            }
            AABB box = new AABB(BlockPos.containing(aim)).inflate(0.9, 0.5, 0.9);
            for (LivingEntity v : e.level().getEntitiesOfClass(LivingEntity.class, box, x -> x.isAlive() && !(x instanceof CurseEntity))) {
                if (v.position().distanceTo(aim) > 1.5) continue;
                if (LowKit.hurt(e, v, a.damage(), 0)) {
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
                    LowKit.root(v, 20);
                }
            }
        }
    }
}
