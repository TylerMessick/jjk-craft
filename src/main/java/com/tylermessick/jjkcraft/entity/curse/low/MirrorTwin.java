package com.tylermessick.jjkcraft.entity.curse.low;

import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.curse.CurseBehavior;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseMelee;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Mirror Twin (Grade 3, ai mirror_copy): your reflection. Within a couple of blocks it keeps facing you and copies your
 * sidesteps as a reflection would. It remembers the last blow you landed on it and answers with that same blow (clip
 * "attack_mirror", contact 8 t, damage = your last hit, 2 to 9). A quarter of your blows (never a killing one) it
 * reflects instead (clip "reflect"): it takes half and half comes back at you, at most 6.
 */
public final class MirrorTwin {
    private MirrorTwin() {}

    public static void register() {
        CurseBehaviors.register("mirror_copy", new CurseBehavior() {
            @Override
            public void goals(CurseEntity e) {
                LowKit.goal(e, 2, new Copy(e));
            }

            @Override
            public void tick(CurseEntity e) {
                // track the target's motion ourselves (a player's old position is reset before mobs tick)
                LivingEntity t = e.getTarget();
                var st = e.state();
                if (t == null) return;
                if (st.contains("tx")) {
                    st.putDouble("tdx", t.getX() - st.getDouble("tx"));
                    st.putDouble("tdz", t.getZ() - st.getDouble("tz"));
                }
                st.putDouble("tx", t.getX());
                st.putDouble("tz", t.getZ());
            }

            @Override
            public float hurt(CurseEntity e, DamageSource src, float amount) {
                if (!(src.getEntity() instanceof Player p) || src.getDirectEntity() != p) return amount;
                var st = e.state();
                st.putFloat("copy", Mth.clamp(amount, 2f, 9f));
                long now = LowKit.now(e);
                // never reflects a killing blow; what comes back is capped (Grade 3: a blow, not an execution)
                if (amount < e.getHealth() && now >= st.getLong("reflectReady") && !st.getBoolean("swing") && e.getRandom().nextFloat() < 0.25f) {
                    st.putLong("reflectReady", now + 60);
                    e.playAction("reflect");
                    LowKit.sound(e, "reflect", 1.2f, 1f);
                    p.hurt(e.damageSources().thorns(e), Math.min(amount * 0.5f, 6f));
                    if (e.level() instanceof ServerLevel sl)
                        LowKit.line(sl, LowKit.dust(0xDFFAFF, 1.0f), e.position().add(0, 1.2, 0), p.position().add(0, 1.2, 0), 0.3, Vec3.ZERO, 0);
                    return amount * 0.5f;
                }
                return amount;
            }
        });
    }

    static final class Copy extends LowAttackGoal {
        Copy(CurseEntity e) {
            super(e, 1.1);
        }

        @Override
        protected void approach(LivingEntity t, double gap) {
            if (gap > 1.9) {
                super.approach(t, gap);
                return;
            }
            // close: mirror the target's sidesteps (same world direction, as a reflection facing you does)
            var st = e.state();
            Vec3 move = new Vec3(st.getDouble("tdx"), 0, st.getDouble("tdz"));
            Vec3 axis = t.position().subtract(e.position()).multiply(1, 0, 1);
            if (axis.lengthSqr() > 1e-4) axis = axis.normalize();
            Vec3 lat = move.subtract(axis.scale(move.dot(axis)));
            Vec3 keep = gap < 0.8 ? axis.scale(-0.08) : gap > 1.5 ? axis.scale(0.1) : Vec3.ZERO;
            e.getNavigation().stop();
            e.setDeltaMovement(lat.x + keep.x, e.getDeltaMovement().y, lat.z + keep.z);
            LowKit.face(e, t.position());
        }

        @Override
        protected void contact(CurseDef.Attack a, LivingEntity t) {
            float dmg = e.state().contains("copy") ? e.state().getFloat("copy") : a.damage();
            if (CurseMelee.gap(e, t) <= a.reach() * 1.25 + 0.25 && e.hasLineOfSight(t)) {
                CurseMelee.hit(e, t, new CurseDef.Attack(a.id(), dmg, a.reach(), a.cooldownT(), a.anim(), a.contactT(), a.recoveryT()));
            }
            if (e.level() instanceof ServerLevel sl) {
                // the slash: a mirrored arc of glints across its front, high left to low right
                double yaw = Math.toRadians(e.getYRot());
                Vec3 f = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), r = new Vec3(-f.z, 0, f.x);
                for (int i = 0; i <= 10; i++) {
                    double s = i / 10.0, ang = (s - 0.5) * 2.2;
                    Vec3 p = e.position().add(f.scale(0.9 * Math.cos(ang) + 0.3)).add(r.scale(Math.sin(ang) * 1.0)).add(0, 1.7 - s * 0.9, 0);
                    sl.sendParticles(LowKit.dust(i % 2 == 0 ? 0xFFFFFF : 0x9AF4FF, 1.0f), p.x, p.y, p.z, 1, 0, 0, 0, 0);
                }
            }
        }
    }
}
