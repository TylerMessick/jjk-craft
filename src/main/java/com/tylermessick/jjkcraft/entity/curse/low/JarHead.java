package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Jar Head (Grade 4, ai jar_shell): the clay jar it wears soaks up blows (armour 6 from the data) and it butts with it.
 * The hit that takes it to half health cracks the jar open (clip "shatter", clay shards flying off the head): armour
 * gone, a little faster, and now it tips the jar and pours brine in a cone ahead (contact 10 t: poisoned 3 s).
 */
public final class JarHead {
    private JarHead() {}

    public static void register() {
        CurseBehaviors.register("jar_shell", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new Fight(e));
                if (e.state().getBoolean("broken")) applyBroken(e);
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                float left = e.getHealth() - amount;
                if (!e.state().getBoolean("broken") && left > 0 && left <= e.getMaxHealth() * 0.5f) shatter(e);
                return amount;
            }
        });
    }

    static void applyBroken(CurseEntity e) {
        var ar = e.getAttribute(Attributes.ARMOR);
        if (ar != null) ar.setBaseValue(0);
        var sp = e.getAttribute(Attributes.MOVEMENT_SPEED);
        e.def().ifPresent(d -> { if (sp != null) sp.setBaseValue(d.speed() * 1.25); });
    }

    static void shatter(CurseEntity e) {
        e.state().putBoolean("broken", true);
        applyBroken(e);
        e.playAction("shatter");
        LowKit.sound(e, "shatter", 1.2f, 1f);
        if (e.level() instanceof ServerLevel sl) {
            // shards burst outward from the jar (head height), brine spills down the body
            Vec3 head = e.position().add(0, e.getBbHeight() * 0.78, 0);
            var clay = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TERRACOTTA.defaultBlockState());
            for (int i = 0; i < 14; i++) {
                double a = i * Math.PI * 2 / 14, el = (i % 3 - 1) * 0.5;
                sl.sendParticles(clay, head.x, head.y, head.z, 0, Math.sin(a) * Math.cos(el), Math.sin(el) + 0.3, Math.cos(a) * Math.cos(el), 0.35);
            }
            for (int i = 0; i < 8; i++)
                sl.sendParticles(LowKit.dust(0x3AD8B0, 0.8f), head.x + Math.sin(i) * 0.25, head.y - i * 0.12, head.z + Math.cos(i) * 0.25, 1, 0.02, 0, 0.02, 0);
        }
    }

    static final class Fight extends LowAttackGoal {
        Fight(CurseEntity e) {
            super(e, 1.0);
        }

        @Override
        protected boolean allowed(CurseDef.Attack a, LivingEntity t, double gap) {
            if (!e.hasLineOfSight(t)) return false;
            return !"spill".equals(a.id()) || e.state().getBoolean("broken");
        }

        @Override
        protected void during(CurseDef.Attack a, LivingEntity t, int k) {
            if (!"spill".equals(a.id()) || k < 8 || k > 24 || !(e.level() instanceof ServerLevel sl)) return;
            // brine pours from the tipped jar in an arc onto the ground ahead
            double yaw = Math.toRadians(e.getYRot());
            Vec3 f = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            Vec3 mouth = e.position().add(f.scale(0.55)).add(0, e.getBbHeight() * 0.85, 0);
            for (int i = 0; i <= 8; i++) {
                double s = i / 8.0;
                Vec3 p = mouth.add(f.scale(s * 2.4)).add(0, 0.35 * s - 1.25 * s * s, 0);
                sl.sendParticles(LowKit.dust(i % 2 == 0 ? 0x2AB894 : 0x7AF0D0, 1.6f), p.x, p.y, p.z, 2, 0.06, 0.04, 0.06, 0);
            }
            if (k % 3 == 0) sl.sendParticles(ParticleTypes.FALLING_WATER, mouth.x + f.x * 2.4, mouth.y - 0.9, mouth.z + f.z * 2.4, 6, 0.4, 0.1, 0.4, 0);
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            if (!"spill".equals(a.id())) {
                super.contact(a, t);
                return;
            }
            double yaw = Math.toRadians(e.getYRot());
            Vec3 f = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            for (LivingEntity v : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(a.reach()), x -> x.isAlive() && !(x instanceof CurseEntity))) {
                Vec3 d = v.position().subtract(e.position()).multiply(1, 0, 1);
                if (d.length() > a.reach() + v.getBbWidth() * 0.5 || (d.lengthSqr() > 0.01 && d.normalize().dot(f) < Math.cos(Math.toRadians(50)))) continue;
                if (LowKit.hurt(e, v, a.damage(), 0.1)) v.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
            }
        }
    }
}
