package com.tylermessick.jjkcraft.entity.curse.high;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.Fx;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Grade 2 behaviours (design: each fight turns on one thing the player has to read). */
final class HighG2 {
    private HighG2() {}

    // =============================================================================================== Smile Curse
    /** Freezes while watched; the moment you look away it is standing behind you, grinning, and bites. */
    static final class Smile extends HighCurse {
        Smile() { super("smile_curse"); }

        static boolean watched(CurseEntity e, LivingEntity t) {
            if (!(t instanceof Player)) return false;
            Vec3 look = t.getViewVector(1f);
            Vec3 to = e.position().add(0, e.getBbHeight() * 0.6, 0).subtract(t.getEyePosition());
            if (to.lengthSqr() < 1e-4) return true;
            return look.dot(to.normalize()) > 0.78 && t.hasLineOfSight(e);
        }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            var s = s(e);
            if (watched(e, t)) return null;
            long now = e.level().getGameTime();
            if (d > 3.5 && now >= s.getLong("tpAt")) {
                if (teleportBehind(e, t)) return null;
            }
            if (d < 2.6) return "bite";
            if (d < 4.4) return "reach";
            return null;
        }

        boolean teleportBehind(CurseEntity e, LivingEntity t) {
            Vec3 back = Fx.flat(t.getViewVector(1f)).scale(-1);
            for (double dist : new double[]{1.8, 1.3, 2.4}) {
                Vec3 dest = Fx.surface(e.level(), t.position().add(back.scale(dist)).add(0, 0.5, 0));
                if (Math.abs(dest.y - t.getY()) > 2) continue;
                if (!e.level().noCollision(e, e.getBoundingBox().move(dest.subtract(e.position())))) continue;
                add(e, fx(e, "ch_smear", e.position(), e.getBbWidth(), 14).setLen(e.getBbHeight()));
                Fx.teleport(e, dest);
                face(e, t);
                add(e, fx(e, "ch_smear", dest, e.getBbWidth(), 14).setLen(e.getBbHeight()).setStyle(1));
                e.playAction("appear");
                sound(e, "teleport", 1.2f, 1f);
                var s = s(e);
                s.putLong("tpAt", e.level().getGameTime() + 110);
                s.putLong("biteAt", e.level().getGameTime() + 9);
                HighCurses.note(id, "teleported");
                return true;
            }
            return false;
        }

        /** Teleports behind the target and bites at once (smoke scene). */
        boolean blinkNow(CurseEntity e) {
            LivingEntity t = target(e);
            return t != null && teleportBehind(e, t);
        }

        @Override
        protected void extra(CurseEntity e, @Nullable LivingEntity t) {
            var s = s(e);
            long now = e.level().getGameTime();
            if (s.contains("biteAt") && now >= s.getLong("biteAt")) {
                s.remove("biteAt");
                if (t != null) force(e, "bite");
            }
            if (t != null && !attacking(e) && watched(e, t)) {
                e.getNavigation().stop();
                if (now >= s.getLong("stareAt")) {
                    e.playAction("stare");
                    s.putLong("stareAt", now + 40);
                }
            }
        }

        @Override
        protected void approach(CurseEntity e, LivingEntity t) {
            if (watched(e, t)) e.getNavigation().stop();
            else super.approach(e, t);
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            if (atk.equals("bite") && t != null) {
                // from behind it bites harder: the prey is not facing it
                boolean behind = t.getViewVector(1f).dot(e.position().subtract(t.position()).normalize()) < 0.2;
                if (e.distanceTo(t) <= reach(e, atk) + 0.8) {
                    hit(e, t, damage(e, atk) * (behind ? 1.5f : 1f));
                    sound(e, "impact", 1.2f, 1f);
                }
            } else if (atk.equals("reach")) {
                if (melee(e, t, atk, 0.6)) sound(e, "impact", 1f, 1.2f);
            }
        }
    }

    // =============================================================================================== Bridge Weeper
    /** Floods the ground it stands on with its tears (slows, drowns, heals it); drags you in with long arms; wails. */
    static final class Weeper extends HighCurse {
        Weeper() { super("bridge_weeper"); }

        @Override
        protected double keepAt(CurseEntity e) { return 3.0; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            long now = e.level().getGameTime();
            if (d < 8 && ready(e, "weep") && now > s(e).getLong("poolUntil")) return "weep";
            if (d < 4.6 && ready(e, "drag")) return "drag";
            if (d < 6 && ready(e, "wail")) return "wail";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "drag" -> {
                    if (t != null && e.distanceTo(t) <= reach(e, atk) + 0.8) {
                        add(e, fx(e, "ch_rope", eye(e).add(flatDir(e, t).scale(1.2)), 0.12f, 14).setStyle(1).setTarget(t.position().add(0, 1, 0)));
                        Fx.pull(t, e.position().add(0, 0.6, 0), 1.3);
                        Fx.root(t, 20);
                        hit(e, t, damage(e, atk));
                        sound(e, "impact", 1.2f, 0.9f);
                    }
                }
                case "wail" -> {
                    Vec3 dir = Fx.flat(e.getViewVector(1f));
                    add(e, fx(e, "ch_wail", eye(e), 1f, 18).setLen(reach(e, atk)).setDir(dir));
                    for (LivingEntity v : Fx.cone(e.level(), eye(e), dir, 40, reach(e, atk), e)) {
                        if (v instanceof CurseEntity) continue;
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, dir.add(0, 0.3, 0), 1.3);
                        effect(v, MobEffects.MOVEMENT_SLOWDOWN, 60, 1);
                    }
                }
                case "weep" -> {
                    Vec3 c = Fx.surface(e.level(), e.position().add(0, 0.5, 0));
                    int life = 240;
                    add(e, fx(e, "ch_pool", c, 5.5f, life));
                    s(e).putLong("poolUntil", e.level().getGameTime() + life);
                    HighWorld.every(e, 0, life, i -> {
                        if (i % 10 != 0) return;
                        for (LivingEntity v : victims(e, c, 5.5)) {
                            if (Math.abs(v.getY() - c.y) > 1.5) continue;
                            effect(v, MobEffects.MOVEMENT_SLOWDOWN, 25, 1);
                            if (i % 20 == 0) v.hurt(e.damageSources().drown(), 2);
                        }
                        if (i % 20 == 0 && e.position().distanceTo(c) < 5.5) e.heal(1.5f);
                    });
                }
                default -> {}
            }
        }
    }

    // =============================================================================================== Rail Centipede
    /** Rears and lays its rails along the ground, then charges down that line; hitting terrain derails and stuns it. */
    static final class Centipede extends HighCurse {
        Centipede() { super("rail_centipede"); }

        @Override
        protected double keepAt(CurseEntity e) { return 2.0; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            var s = s(e);
            if (s.getInt("chargeT") > 0 || e.level().getGameTime() < s.getLong("stunUntil")) return null;
            if (d < 2.8 && ready(e, "bite")) return "bite";
            if (d > 4.5 && d < 16 && ready(e, "charge") && e.hasLineOfSight(t)) return "charge";
            return null;
        }

        @Override
        protected void during(CurseEntity e, String atk, int t, @Nullable LivingEntity tg) {
            if (atk.equals("charge") && t == 0 && tg != null) {
                Vec3 dir = flatDir(e, tg);
                s(e).putDouble("cdx", dir.x);
                s(e).putDouble("cdz", dir.z);
                add(e, fx(e, "ch_rail", Fx.surface(e.level(), e.position().add(0, 0.5, 0)), 0.9f, 34).setLen(reach(e, atk)).setDir(dir));
            }
        }

        @Override
        protected boolean faceDuring(String atk) {
            return !atk.equals("charge");
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            if (atk.equals("bite")) {
                if (melee(e, t, atk, 0.5)) sound(e, "impact", 1f, 1f);
            } else if (atk.equals("charge")) {
                s(e).putInt("chargeT", 30);
                s(e).put("hit", new ListTag());
                sound(e, "horn", 2.5f, 1f);
            }
        }

        @Override
        protected void approach(CurseEntity e, LivingEntity t) {
            var s = s(e);
            if (s.getInt("chargeT") > 0 || e.level().getGameTime() < s.getLong("stunUntil")) return;
            super.approach(e, t);
        }

        @Override
        protected void extra(CurseEntity e, @Nullable LivingEntity t) {
            var s = s(e);
            int ct = s.getInt("chargeT");
            if (ct <= 0) return;
            Vec3 dir = new Vec3(s.getDouble("cdx"), 0, s.getDouble("cdz"));
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            e.setYRot(yaw);
            e.yBodyRot = yaw;
            e.yHeadRot = yaw;
            e.getNavigation().stop();
            e.setDeltaMovement(dir.x * 0.85, e.getDeltaMovement().y, dir.z * 0.85);
            ListTag hit = s.getList("hit", 3);
            for (LivingEntity v : victims(e, e.position().add(dir.scale(1.2)), 1.6)) {
                if (hit.contains(IntTag.valueOf(v.getId()))) continue;
                hit.add(IntTag.valueOf(v.getId()));
                hit(e, v, damage(e, "charge"));
                Fx.knock(v, dir.add(0, 0.6, 0), 1.8);
                sound(e, "impact", 1.5f, 0.8f);
            }
            s.put("hit", hit);
            if (e.horizontalCollision && ct < 28) {
                derail(e, dir);
                return;
            }
            s.putInt("chargeT", ct - 1);
        }

        void derail(CurseEntity e, Vec3 dir) {
            var s = s(e);
            s.putInt("chargeT", 0);
            s.putLong("stunUntil", e.level().getGameTime() + 60);
            e.setDeltaMovement(Vec3.ZERO);
            e.playAction("derail");
            Vec3 front = e.position().add(dir.scale(e.getBbWidth() * 0.8)).add(0, 0.6, 0);
            add(e, fx(e, "ch_derail", front, 1.6f, 30).setDir(dir));
            var bs = e.level().getBlockState(BlockPos.containing(front.add(dir.scale(0.6))));
            if (bs.isAir()) bs = e.level().getBlockState(BlockPos.containing(front.add(0, -1, 0)));
            ((ServerLevel) e.level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, bs), front.x, front.y, front.z, 40, 0.6, 0.5, 0.6, 0.2);
            sound(e, "derail", 2f, 1f);
            HighCurses.note(id, "derailed");
        }

        @Override
        protected float defend(CurseEntity e, DamageSource src, float amount) {
            return e.level().getGameTime() < s(e).getLong("stunUntil") ? amount * 2f : amount;   // derailed: belly up
        }
    }

    // =============================================================================================== Well Mouth
    /** Rooted to its spot: hauls everything nearby toward its shaft and down into the ground; whatever reaches it is swallowed. */
    static final class WellMouth extends HighCurse {
        WellMouth() { super("well_mouth"); }

        @Override
        protected double keepAt(CurseEntity e) { return 2.2; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 2.4 && ready(e, "swallow")) return "swallow";
            if (d < 3.4 && ready(e, "snatch")) return "snatch";
            if (d < 9 && ready(e, "pull")) return "pull";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "snatch" -> {
                    if (melee(e, t, atk, 0)) {
                        Fx.pull(t, e.position(), 0.8);
                        sound(e, "impact", 1f, 1f);
                    }
                }
                case "pull" -> {
                    Vec3 c = Fx.surface(e.level(), e.position().add(0, 0.5, 0));
                    float r = reach(e, atk);
                    add(e, fx(e, "ch_vortex", c, r, 50));
                    List<Integer> sunk = new ArrayList<>();
                    HighWorld.every(e, 0, 48, i -> {
                        for (LivingEntity v : victims(e, c, r)) {
                            double d = v.position().distanceTo(c);
                            Fx.pull(v, c.add(0, -0.4, 0), 0.07 + 0.05 * (1 - d / r));
                            effect(v, MobEffects.MOVEMENT_SLOWDOWN, 10, 1);
                            if (d < 3 && !sunk.contains(v.getId())) {
                                sunk.add(v.getId());
                                add(e, fx(e, "ch_sink", v.position(), v.getBbWidth(), 40).setFollow(v));
                                Fx.root(v, 14);
                            }
                            if (d < 1.9 && !current(e).equals("swallow")) {
                                force(e, "swallow");
                                return;
                            }
                        }
                    });
                }
                case "swallow" -> {
                    for (LivingEntity v : victims(e, e.position(), reach(e, atk) + 0.6)) {
                        hit(e, v, damage(e, atk));
                        effect(v, MobEffects.DARKNESS, 70, 0);
                        Fx.knock(v, v.position().subtract(e.position()).add(0, 1.2, 0), 1.4);  // spat back out
                        sound(e, "impact", 1.4f, 0.8f);
                    }
                }
                default -> {}
            }
        }

        @Override
        protected void approach(CurseEntity e, LivingEntity t) {
            // it creeps toward prey only when nothing is in reach of its pull
            if (e.distanceTo(t) > 8.5) super.approach(e, t);
            else {
                e.getNavigation().stop();
                face(e, t);
            }
        }
    }

    // =============================================================================================== Doll Choir
    /** Its song roots every listener while three little dolls crawl in to bite; hurting it enough breaks the song. */
    static final class DollChoir extends HighCurse {
        DollChoir() { super("doll_choir"); }

        @Override
        protected double keepAt(CurseEntity e) { return 5.0; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 10 && ready(e, "sing")) return "sing";
            if (d < 5 && ready(e, "shriek")) return "shriek";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            if (atk.equals("shriek")) {
                Vec3 dir = Fx.flat(e.getViewVector(1f));
                add(e, fx(e, "ch_wail", eye(e), 0.8f, 14).setLen(reach(e, atk)).setDir(dir).setStyle(1));
                for (LivingEntity v : Fx.cone(e.level(), eye(e), dir, 45, reach(e, atk), e)) {
                    if (v instanceof CurseEntity) continue;
                    hit(e, v, damage(e, atk));
                    Fx.knock(v, dir, 1.0);
                }
                return;
            }
            // the song
            s(e).putFloat("songDmg", 0);
            List<LivingEntity> listeners = victims(e, e.position(), reach(e, atk));
            Vec3 head = e.position().add(0, 1.3, 0);
            for (LivingEntity v : listeners) {
                Fx.root(v, 50);
                add(e, fx(e, "ch_bind", v.position(), v.getBbWidth(), 50).setFollow(v));
                add(e, fx(e, "ch_song", head, 0.5f, 50).setTarget(v.position().add(0, v.getBbHeight() * 0.7, 0)));
            }
            if (listeners.isEmpty()) return;
            for (int k = 0; k < 3; k++) {
                LivingEntity prey = listeners.get(k % listeners.size());
                double a = Math.toRadians(e.getYRot() + (k - 1) * 50);
                Vec3[] p = {Fx.surface(e.level(), e.position().add(-Math.sin(a) * 1.4, 0.5, Math.cos(a) * 1.4))};
                SpellFx doll = add(e, fx(e, "ch_doll", p[0], 0.5f, 90).setStyle(k));
                HighWorld.every(e, 4 + k * 3, 80, i -> {
                    if (doll.isRemoved()) return;
                    Vec3 to = prey.position().subtract(p[0]);
                    Vec3 step = new Vec3(to.x, 0, to.z);
                    if (step.length() < 0.7 || !prey.isAlive()) {
                        if (prey.isAlive()) {
                            hit(e, prey, 3);
                            effect(prey, MobEffects.MOVEMENT_SLOWDOWN, 40, 1);
                            soundAt(e, id, "impact", p[0], 0.8f);
                        }
                        doll.discard();
                        return;
                    }
                    step = step.normalize().scale(0.17);
                    p[0] = Fx.surface(e.level(), p[0].add(step).add(0, 0.6, 0));
                    doll.setPos(p[0]);
                    doll.setDir(step);
                });
            }
        }

        @Override
        protected float defend(CurseEntity e, DamageSource src, float amount) {
            if (current(e).equals("sing")) {
                float got = s(e).getFloat("songDmg") + amount;
                s(e).putFloat("songDmg", got);
                if (got >= 8 && s(e).getInt("atkT") < 50) {        // the song breaks
                    s(e).remove("atk");
                    e.playAction("attack_shriek");
                    sound(e, "break", 1.4f, 1f);
                    HighCurses.note(id, "song broken");
                }
            }
            return amount;
        }
    }

    // =============================================================================================== Fog Tailor
    /** Rolls out a fog it can blink through; pins thrown from its blades stitch you in place for a double-damage snip. */
    static final class FogTailor extends HighCurse {
        FogTailor() { super("fog_tailor"); }

        @Override
        protected double keepAt(CurseEntity e) { return 2.0; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            long now = e.level().getGameTime();
            if (now > s(e).getLong("fogUntil") && d < 10 && ready(e, "fog")) return "fog";
            if (d < 2.9 && ready(e, "shears")) return "shears";
            if (d > 3.5 && d < 12 && ready(e, "needles") && e.hasLineOfSight(t)) return "needles";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "fog" -> {
                    Vec3 c = Fx.surface(e.level(), e.position().add(0, 0.5, 0));
                    int life = 320;
                    add(e, fx(e, "ch_fog", c, 8, life));
                    var s = s(e);
                    s.putLong("fogUntil", e.level().getGameTime() + life);
                    s.putDouble("fx", c.x);
                    s.putDouble("fy", c.y);
                    s.putDouble("fz", c.z);
                }
                case "shears" -> {
                    if (t != null && e.distanceTo(t) <= reach(e, atk) + 0.8) {
                        boolean stitched = Fx.rooted(t);
                        hit(e, t, damage(e, atk) * (stitched ? 2f : 1f));
                        sound(e, stitched ? "snip_big" : "impact", 1.2f, 1f);
                    }
                }
                case "needles" -> {
                    if (t == null) return;
                    Vec3 from = e.position().add(0, e.getBbHeight() * 0.45, 0);
                    Vec3 aim = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(from).normalize();
                    for (int k = -1; k <= 1; k++) {
                        Vec3 v = aim.yRot((float) Math.toRadians(k * 7)).scale(0.95);
                        SpellFx f = add(e, fx(e, "ch_needle", from, 0.3f, 40).setTarget(from));
                        HighWorld.shoot(e, from, v, 0, 0.35, 30, f, (p, hitE) -> {
                            if (hitE == null) return;
                            hit(e, hitE, damage(e, "needles"));
                            if (!Fx.rooted(hitE)) {
                                Fx.root(hitE, 40);
                                add(e, fx(e, "ch_thread", hitE.position(), hitE.getBbWidth(), 40).setFollow(hitE));
                                soundAt(e, id, "stitch", hitE.position(), 1f);
                                HighCurses.note(id, "stitched");
                            }
                        });
                    }
                }
                default -> {}
            }
        }

        boolean inFog(CurseEntity e, Vec3 p) {
            var s = s(e);
            if (e.level().getGameTime() > s.getLong("fogUntil")) return false;
            return p.distanceTo(new Vec3(s.getDouble("fx"), s.getDouble("fy"), s.getDouble("fz"))) < 8;
        }

        @Override
        protected void extra(CurseEntity e, @Nullable LivingEntity t) {
            var s = s(e);
            long now = e.level().getGameTime();
            if (now > s.getLong("fogUntil")) return;
            Vec3 c = new Vec3(s.getDouble("fx"), s.getDouble("fy"), s.getDouble("fz"));
            if (now % 10 == 0) for (LivingEntity v : victims(e, c, 8)) effect(v, MobEffects.MOVEMENT_SLOWDOWN, 20, 0);
            // blinks between the fog banks around its prey
            if (t != null && !attacking(e) && inFog(e, e.position()) && inFog(e, t.position()) && now >= s.getLong("blinkAt")) {
                s.putLong("blinkAt", now + 70);
                double a = e.getRandom().nextDouble() * Math.PI * 2;
                Vec3 dest = Fx.surface(e.level(), t.position().add(Math.cos(a) * 3, 0.5, Math.sin(a) * 3));
                if (dest.distanceTo(c) < 8 && e.level().noCollision(e, e.getBoundingBox().move(dest.subtract(e.position())))) {
                    add(e, fx(e, "ch_smear", e.position(), e.getBbWidth(), 12).setLen(e.getBbHeight()).setStyle(2));
                    Fx.teleport(e, dest);
                    face(e, t);
                    sound(e, "blink", 1f, 1f);
                }
            }
        }

        @Override
        protected float defend(CurseEntity e, DamageSource src, float amount) {
            return inFog(e, e.position()) ? amount * 0.7f : amount;
        }
    }
}
