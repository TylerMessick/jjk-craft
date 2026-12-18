package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Roppongi Lump (Grade 3, ai lump_split): slow; it heaves its huge fist over the mass and slams the ground in front of
 * it (contact 14 t, everything in a 2.8-block arc ahead is hit and thrown up). The hit that takes it to half health makes
 * it swell and tear in two (clip "split", 16 t): two smaller lumps (scale 0.72, half the health each at most), each
 * carrying on the fight. Lumps that split once never split again.
 */
public final class RoppongiLump {
    private RoppongiLump() {}

    public static final float SMALL_SCALE = 0.72f;

    public static void register() {
        CurseBehaviors.register("lump_split", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                e.goalSelector.addGoal(2, new Fight(e));
                if (e.state().getBoolean("small")) small(e);
                if (e.state().contains("hp0")) {
                    e.setHealth(Math.min(e.getMaxHealth(), e.state().getFloat("hp0")));
                    e.state().remove("hp0");
                }
            }

            @Override
            public void tick(CurseEntity e) {
                long at = e.state().getLong("splitAt");
                if (at > 0 && LowKit.now(e) >= at) split(e);
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                float left = e.getHealth() - amount;
                if (!e.state().getBoolean("split") && left > 0 && left <= e.getMaxHealth() * 0.5f) {
                    e.state().putBoolean("split", true);
                    e.state().putLong("splitAt", LowKit.now(e) + 16);
                    e.getNavigation().stop();
                    e.playAction("split");
                    LowKit.sound(e, "split", 1.2f, 1f);
                }
                return amount;
            }
        });
    }

    static void small(CurseEntity e) {
        var sc = e.getAttribute(Attributes.SCALE);
        if (sc != null) sc.setBaseValue(SMALL_SCALE);
        var hp = e.getAttribute(Attributes.MAX_HEALTH);
        e.def().ifPresent(d -> { if (hp != null) hp.setBaseValue(Math.max(4, Math.round(d.hp() * 0.5f))); });
        if (e.getHealth() > e.getMaxHealth()) e.setHealth(e.getMaxHealth());
    }

    static void split(CurseEntity e) {
        e.state().putLong("splitAt", 0);
        if (!(e.level() instanceof ServerLevel sl) || !e.isAlive()) return;
        e.state().putBoolean("small", true);
        small(e);
        CurseEntity twin = CurseEntities.type(e.curseId()).create(sl);
        if (twin == null) return;
        double yaw = Math.toRadians(e.getYRot());
        Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));   // to its right and left, tearing sideways
        twin.moveTo(e.getX() - side.x * 0.7, e.getY(), e.getZ() - side.z * 0.7, e.getYRot() - 25, 0);
        e.setPos(e.getX() + side.x * 0.7, e.getY(), e.getZ() + side.z * 0.7);
        twin.state().putBoolean("split", true);
        twin.state().putBoolean("small", true);
        twin.state().putFloat("hp0", e.getHealth());
        twin.setPersistenceRequired();
        if (e.getTarget() != null) twin.setTarget(e.getTarget());
        sl.addFreshEntity(twin);
        e.setDeltaMovement(side.scale(0.25).add(0, 0.2, 0));
        twin.setDeltaMovement(side.scale(-0.25).add(0, 0.2, 0));
        // the tear: a wet spray of flesh and neon between the halves, along the seam
        Vec3 c = e.position().subtract(side.scale(0.7));
        for (int i = 0; i < 12; i++) {
            double y = c.y + 0.2 + i * 0.12;
            sl.sendParticles(LowKit.dust(i % 3 == 0 ? 0xFF4AD8 : 0xB06A6A, 1.4f), c.x, y, c.z, 2, 0.08, 0.02, 0.08, 0.0);
        }
        sl.sendParticles(ParticleTypes.SQUID_INK, c.x, c.y + 0.9, c.z, 10, 0.3, 0.4, 0.3, 0.05);
    }

    static final class Fight extends LowAttackGoal {
        Fight(CurseEntity e) {
            super(e, 1.0);
        }

        @Override
        protected boolean enabled() {
            return e.state().getLong("splitAt") == 0;
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            double yaw = Math.toRadians(e.getYRot());
            Vec3 f = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
            double reach = a.reach() * e.getScale() + e.getBbWidth() * 0.5;
            for (LivingEntity v : e.level().getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(reach), x -> x.isAlive() && !(x instanceof CurseEntity))) {
                Vec3 d = v.position().subtract(e.position()).multiply(1, 0, 1);
                if (d.length() > reach + v.getBbWidth() * 0.5 || (d.lengthSqr() > 0.04 && d.normalize().dot(f) < Math.cos(Math.toRadians(55)))) continue;
                if (LowKit.hurt(e, v, a.damage(), 0.5)) {
                    v.setDeltaMovement(v.getDeltaMovement().add(0, 0.35, 0));
                    v.hurtMarked = true;
                }
            }
            if (e.level() instanceof ServerLevel sl) {
                // the ground cracks in a crescent where the fist lands
                Vec3 fist = e.position().add(f.scale(1.0 + e.getBbWidth() * 0.4 * e.getScale()));
                BlockPos under = BlockPos.containing(fist.x, e.getY() - 0.5, fist.z);
                BlockState bs = e.level().getBlockState(under);
                if (bs.isAir()) bs = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
                var dustOf = new BlockParticleOption(ParticleTypes.BLOCK, bs);
                for (int i = -5; i <= 5; i++) {
                    double ang = Math.toRadians(i * 13);
                    Vec3 dir = f.yRot((float) ang);
                    for (int r = 0; r < 3; r++) {
                        Vec3 p = fist.add(dir.scale(0.4 + r * 0.55));
                        sl.sendParticles(dustOf, p.x, e.getY() + 0.1, p.z, 2, 0.05, 0.05, 0.05, 0.15);
                    }
                }
                // a low burst of grit thrown up from the impact point (no white flash)
                sl.sendParticles(LowKit.dust(0x5A4636, 1.6f), fist.x, e.getY() + 0.25, fist.z, 14, 0.45, 0.12, 0.45, 0.02);
            }
        }
    }
}
