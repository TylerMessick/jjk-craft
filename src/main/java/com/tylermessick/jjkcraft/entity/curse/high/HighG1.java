package com.tylermessick.jjkcraft.entity.curse.high;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.Fx;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Grade 1 behaviours. */
final class HighG1 {
    private HighG1() {}

    // =============================================================================================== Prism Serpent
    /** Circles overhead; rams down a telegraphed line, then hangs exposed; armoured scales halve every other blow. */
    static final class PrismSerpent extends HighCurse {
        PrismSerpent() { super("prism_serpent"); }

        @Override
        protected boolean flier() { return true; }

        @Override
        protected double keepAt(CurseEntity e) { return 7; }

        @Override
        protected double hoverAbove(CurseEntity e) { return 4.5; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (s(e).getInt("ramT") > 0) return null;
            if (d < 18 && ready(e, "ram") && e.hasLineOfSight(t)) return "ram";
            if (d < 16 && ready(e, "shards")) return "shards";
            return null;
        }

        @Override
        protected void during(CurseEntity e, String atk, int t, @Nullable LivingEntity tg) {
            if (atk.equals("ram") && t == 0 && tg != null) {
                Vec3 from = e.position().add(0, 1, 0);
                Vec3 dir = tg.position().add(0, tg.getBbHeight() * 0.5, 0).subtract(from).normalize();
                var s = s(e);
                s.putDouble("rx", dir.x);
                s.putDouble("ry", dir.y);
                s.putDouble("rz", dir.z);
                add(e, fx(e, "ch_prism_line", from, 0.5f, 16).setLen((float) (e.distanceTo(tg) + 4)).setDir(dir));
            }
        }

        @Override
        protected boolean faceDuring(String atk) {
            return !atk.equals("ram");
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            if (atk.equals("ram")) {
                s(e).putInt("ramT", 16);
                s(e).put("hit", new ListTag());
            } else if (atk.equals("shards") && t != null) {
                Vec3 from = e.position().add(0, 1.2, 0);
                Vec3 aim = t.position().add(0, t.getBbHeight() * 0.5, 0).subtract(from).normalize();
                for (int k = -2; k <= 2; k++) {
                    Vec3 v = aim.yRot((float) Math.toRadians(k * 11)).scale(0.8);
                    SpellFx f = add(e, fx(e, "ch_shard", from, 0.35f, 40).setStyle(k + 2));
                    HighWorld.shoot(e, from, v, 0.004, 0.35, 32, f, (p, hitE) -> {
                        if (hitE != null) {
                            hit(e, hitE, damage(e, "shards"));
                            Fx.knock(hitE, p.vel(), 0.4);
                        }
                        add(e, fx(e, "spark", p.pos(), 0.6f, 10));
                    });
                }
            }
        }

        @Override
        protected void extra(CurseEntity e, @Nullable LivingEntity t) {
            var s = s(e);
            int rt = s.getInt("ramT");
            if (rt <= 0) return;
            Vec3 dir = new Vec3(s.getDouble("rx"), s.getDouble("ry"), s.getDouble("rz"));
            e.setDeltaMovement(dir.scale(1.2));
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            e.setYRot(yaw);
            e.yBodyRot = yaw;
            e.yHeadRot = yaw;
            ListTag hit = s.getList("hit", 3);
            for (LivingEntity v : victims(e, e.position().add(0, 1, 0), 1.8)) {
                if (hit.contains(IntTag.valueOf(v.getId()))) continue;
                hit.add(IntTag.valueOf(v.getId()));
                hit(e, v, damage(e, "ram"));
                Fx.knock(v, dir.add(0, 0.4, 0), 1.6);
                sound(e, "impact", 1.6f, 1f);
            }
            s.put("hit", hit);
            if (--rt <= 0 || e.horizontalCollision || e.verticalCollision) {
                rt = 0;
                s.putLong("exposedUntil", e.level().getGameTime() + 45);
                e.setDeltaMovement(dir.scale(0.2));
            }
            s.putInt("ramT", rt);
        }

        @Override
        protected float defend(CurseEntity e, DamageSource src, float amount) {
            if (e.level().getGameTime() < s(e).getLong("exposedUntil")) return amount;
            // the plates turn the blow aside unless it comes from below, at the soft banded belly
            var att = src.getEntity();
            if (att != null && att.getY() + att.getBbHeight() * 0.5 < e.getY() - 0.5) return amount;
            add(e, fx(e, "spark", e.position().add(0, 1, 0), 0.8f, 8));
            sound(e, "deflect", 1f, 1.2f);
            return amount * 0.5f;
        }
    }

    // =============================================================================================== Tunnel Maw
    /** Inhales a cone of air that drags you into its teeth and holds you inside; burrows and bursts up beneath you. */
    static final class TunnelMaw extends HighCurse {
        TunnelMaw() { super("tunnel_maw"); }

        @Override
        protected double keepAt(CurseEntity e) { return 3.0; }

        Vec3 mouth(CurseEntity e) {
            return e.position().add(Fx.flat(e.getViewVector(1f)).scale(1.4)).add(0, 1.1, 0);
        }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (e.isInvisible()) return null;
            if (d < 2.8 && ready(e, "swallow")) return "swallow";
            if (d < 12 && ready(e, "inhale")) return "inhale";
            if (d > 6 && d < 24 && ready(e, "burrow")) return "burrow";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "inhale" -> {
                    Vec3 dir = Fx.flat(e.getViewVector(1f));
                    add(e, fx(e, "ch_suction", mouth(e), 1.4f, 50).setLen(reach(e, atk)).setDir(dir));
                    HighWorld.every(e, 0, 48, i -> {
                        Vec3 m = mouth(e);
                        for (LivingEntity v : Fx.cone(e.level(), m, Fx.flat(e.getViewVector(1f)), 28, reach(e, "inhale"), e)) {
                            if (v instanceof CurseEntity) continue;
                            Fx.pull(v, m, 0.13);
                            if (v.position().distanceTo(m) < 2.3 && !current(e).equals("swallow")) {
                                force(e, "swallow");
                                return;
                            }
                        }
                    });
                }
                case "swallow" -> {
                    Vec3 m = mouth(e);
                    List<LivingEntity> in = victims(e, m, reach(e, atk) + 0.5);
                    if (in.isEmpty()) return;
                    LivingEntity v = in.get(0);
                    hit(e, v, damage(e, atk));
                    effect(v, MobEffects.DARKNESS, 70, 0);
                    s(e).putFloat("heldDmg", 0);
                    s(e).putInt("held", v.getId());
                    HighCurses.note(id, "swallowed");
                    HighWorld.every(e, 0, 50, i -> {
                        if (!v.isAlive() || s(e).getInt("held") != v.getId()) return;
                        Vec3 inside = e.position().add(Fx.flat(e.getViewVector(1f)).scale(0.4)).add(0, 0.4, 0);
                        if (i % 2 == 0) Fx.teleport(v, inside);
                        v.setDeltaMovement(Vec3.ZERO);
                        if (i % 10 == 9) hit(e, v, 2);
                        if (i == 49 || s(e).getFloat("heldDmg") >= 20) spit(e, v);
                    });
                }
                case "burrow" -> {
                    // sinks, then a crack runs under the ground to the prey and it erupts there
                    e.setInvisible(true);
                    e.setInvulnerable(true);
                    s(e).putLong("burrowUntil", e.level().getGameTime() + 40);
                    LivingEntity prey = t;
                    Vec3 start = Fx.surface(e.level(), e.position().add(0, 0.5, 0));
                    SpellFx trail = add(e, fx(e, "ch_burrow", start, 1.4f, 40));
                    Vec3[] p = {start};
                    HighWorld.every(e, 0, 32, i -> {
                        Vec3 goal = prey != null && prey.isAlive() ? prey.position() : p[0];
                        Vec3 to = new Vec3(goal.x - p[0].x, 0, goal.z - p[0].z);
                        if (to.length() > 0.5) p[0] = Fx.surface(e.level(), p[0].add(to.normalize().scale(Math.min(0.75, to.length()))).add(0, 0.6, 0));
                        trail.setPos(p[0]);
                        if (i == 31) emerge(e, p[0]);
                    });
                }
                case "emerge" -> {
                    add(e, fx(e, "ch_shock", Fx.surface(e.level(), e.position().add(0, 0.5, 0)), 3.2f, 20).setStyle(1));
                    for (LivingEntity v : victims(e, e.position(), 3.0)) {
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(e.position()).add(0, 2, 0), 1.6);
                    }
                }
                default -> {}
            }
        }

        void emerge(CurseEntity e, Vec3 at) {
            if (e.level().noCollision(e, e.getBoundingBox().move(at.subtract(e.position())))) Fx.teleport(e, at);
            e.setInvisible(false);
            e.setInvulnerable(false);
            force(e, "emerge");
        }

        void spit(CurseEntity e, LivingEntity v) {
            s(e).remove("held");
            Fx.knock(v, Fx.flat(e.getViewVector(1f)).add(0, 0.8, 0), 1.8);
            sound(e, "spit", 1.4f, 1f);
        }

        @Override
        protected float defend(CurseEntity e, DamageSource src, float amount) {
            if (s(e).contains("held")) s(e).putFloat("heldDmg", s(e).getFloat("heldDmg") + amount);
            return amount;
        }

        @Override
        protected void extra(CurseEntity e, @Nullable LivingEntity t) {
            if (e.isInvisible() && e.level().getGameTime() > s(e).getLong("burrowUntil") + 10) {      // after a reload mid-burrow
                e.setInvisible(false);
                e.setInvulnerable(false);
            }
        }

        @Override
        protected void approach(CurseEntity e, LivingEntity t) {
            if (!e.isInvisible()) super.approach(e, t);
        }
    }

    // =============================================================================================== Hanging Shrine
    /** Hangs over you; its noose limbs hoist you off the ground and drop you; its bell's toll staggers. */
    static final class HangingShrine extends HighCurse {
        HangingShrine() { super("hanging_shrine"); }

        @Override
        protected boolean flier() { return true; }

        @Override
        protected double keepAt(CurseEntity e) { return 4.5; }

        @Override
        protected double hoverAbove(CurseEntity e) { return 3.5; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 9 && ready(e, "noose")) return "noose";
            if (d < 7.5 && ready(e, "toll")) return "toll";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            if (atk.equals("noose") && t != null && e.distanceTo(t) <= reach(e, atk) + 1) {
                hit(e, t, damage(e, atk));
                Vec3 anchor = Fx.surface(e.level(), t.position().add(0, 0.5, 0)).add(0, 3.4, 0);
                SpellFx rope = add(e, fx(e, "ch_rope", e.position().add(0, 0.4, 0), 0.1f, 44).setTarget(t.position().add(0, t.getBbHeight() * 0.85, 0)));
                HighCurses.note(id, "hoisted");
                HighWorld.every(e, 0, 42, i -> {
                    if (!t.isAlive()) return;
                    rope.setPos(e.position().add(0, 0.4, 0));
                    rope.setTarget(t.position().add(0, t.getBbHeight() * 0.85, 0));
                    if (i < 40) {
                        t.setDeltaMovement(anchor.subtract(t.position()).scale(0.25));
                        t.hurtMarked = true;
                        t.fallDistance = 0;
                    } else if (i == 40) {
                        rope.discard();
                        t.setDeltaMovement(0, -1.2, 0);
                        t.hurtMarked = true;
                        hit(e, t, 4);
                    }
                });
            } else if (atk.equals("toll")) {
                Vec3 g = Fx.surface(e.level(), e.position());
                add(e, fx(e, "ch_toll", g, reach(e, atk), 26));
                for (LivingEntity v : victims(e, g, reach(e, atk))) {
                    hit(e, v, damage(e, atk));
                    effect(v, MobEffects.CONFUSION, 120, 0);
                    Fx.knock(v, v.position().subtract(g), 0.8);
                }
            }
        }
    }

    // =============================================================================================== Crowd of Hands
    /** Hands burst out of the ground in a line toward you and grab; it leaps on you as one mass; it throws what it catches. */
    static final class CrowdOfHands extends HighCurse {
        CrowdOfHands() { super("crowd_of_hands"); }

        @Override
        protected double keepAt(CurseEntity e) { return 2.2; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 3.2 && ready(e, "throw")) return "throw";
            if (d < 11 && ready(e, "grasp")) return "grasp";
            if (d > 4 && d < 10 && ready(e, "leap")) return "leap";
            return null;
        }

        @Override
        protected void during(CurseEntity e, String atk, int t, @Nullable LivingEntity tg) {
            if (atk.equals("leap") && t == 6 && tg != null) {
                Vec3 to = tg.position().subtract(e.position());
                e.setDeltaMovement(to.x / 9, 0.62, to.z / 9);
            }
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "grasp" -> {
                    Vec3 dir = t != null ? flatDir(e, t) : Fx.flat(e.getViewVector(1f));
                    List<Vec3> path = Fx.groundPath(e.level(), e.position().add(dir.scale(1.2)), dir, reach(e, atk), 1.0);
                    ListTag hitIds = new ListTag();
                    for (int k = 0; k < path.size(); k++) {
                        Vec3 p = path.get(k);
                        int kk = k;
                        HighWorld.laterAlways(e, k * 2, () -> {
                            add(e, fx(e, "ch_hand", p, 0.9f, 28).setStyle(kk % 3).setDir(dir));
                            for (LivingEntity v : victims(e, p, 1.2)) {
                                if (hitIds.contains(IntTag.valueOf(v.getId()))) continue;
                                hitIds.add(IntTag.valueOf(v.getId()));
                                hit(e, v, damage(e, "grasp"));
                                Fx.root(v, 30);
                                soundAt(e, id, "impact", p, 1f);
                            }
                        });
                    }
                }
                case "leap" -> {
                    Vec3 g = Fx.surface(e.level(), e.position().add(0, 0.5, 0));
                    add(e, fx(e, "ch_shock", g, 3.5f, 20));
                    for (LivingEntity v : victims(e, g, 3.2)) {
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(g).add(0, 0.6, 0), 1.2);
                    }
                }
                case "throw" -> {
                    if (melee(e, t, atk, 0) && t != null) {
                        Vec3 back = flatDir(e, t).scale(-1);
                        t.setDeltaMovement(back.x * 1.1, 1.05, back.z * 1.1);
                        t.hurtMarked = true;
                        sound(e, "impact", 1.3f, 0.8f);
                    }
                }
                default -> {}
            }
        }
    }

    // =============================================================================================== Kiln Father
    /** Lobs fired clay that hardens on what it hits (heavy slow); opens its furnace for a cone of heat; clay-fist slam. */
    static final class KilnFather extends HighCurse {
        KilnFather() { super("kiln_father"); }

        @Override
        protected double keepAt(CurseEntity e) { return 2.6; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 3.8 && ready(e, "slam")) return "slam";
            if (d < 7 && ready(e, "breath")) return "breath";
            if (d > 3 && d < 18 && ready(e, "throw") && e.hasLineOfSight(t)) return "throw";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "throw" -> {
                    if (t == null) return;
                    Vec3 side = Fx.flat(e.getViewVector(1f)).yRot((float) Math.toRadians(-90));
                    Vec3 from = e.position().add(0, e.getBbHeight() * 0.95, 0).add(side.scale(0.7));
                    Vec3 goal = t.position().add(t.getDeltaMovement().scale(10)).add(0, 0.6, 0);
                    Vec3 to = goal.subtract(from);
                    double flat = Math.sqrt(to.x * to.x + to.z * to.z);
                    double T = Math.max(10, flat / 0.55), g = 0.05;
                    Vec3 vel = new Vec3(to.x / T, (to.y + 0.5 * g * T * T) / T, to.z / T);
                    SpellFx ball = add(e, fx(e, "ch_clay", from, 0.38f, 80));
                    HighWorld.shoot(e, from, vel, g, 0.4, 80, ball, (p, hitE) -> {
                        Vec3 at = hitE != null ? hitE.position() : p.pos();
                        soundAt(e, id, "impact", at, 1.2f);
                        if (hitE != null) {
                            hit(e, hitE, damage(e, "throw"));
                            harden(e, hitE);
                        } else {
                            Vec3 g0 = Fx.surface(e.level(), at.add(0, 0.6, 0));
                            add(e, fx(e, "ch_clay_shell", g0, 1.2f, 100).setStyle(1));
                            for (LivingEntity v : victims(e, g0, 1.6)) harden(e, v);
                        }
                    });
                }
                case "breath" -> {
                    Vec3 dir = Fx.flat(e.getViewVector(1f));
                    add(e, fx(e, "ch_heat", e.position().add(0, e.getBbHeight() * 0.48, 0).add(dir.scale(0.6)), 1f, 32).setLen(reach(e, atk)).setDir(dir));
                    HighWorld.every(e, 0, 28, i -> {
                        if (i % 4 != 0) return;
                        Vec3 d = Fx.flat(e.getViewVector(1f));
                        for (LivingEntity v : Fx.cone(e.level(), e.position().add(0, 1.4, 0), d, 32, reach(e, "breath"), e)) {
                            if (v instanceof CurseEntity) continue;
                            v.setRemainingFireTicks(Math.max(v.getRemainingFireTicks(), 80));
                            hit(e, v, damage(e, "breath"));
                        }
                    });
                }
                case "slam" -> {
                    Vec3 p = Fx.surface(e.level(), e.position().add(Fx.flat(e.getViewVector(1f)).scale(2)).add(0, 0.5, 0));
                    add(e, fx(e, "ch_shock", p, 3f, 18));
                    for (LivingEntity v : victims(e, p, 2.6)) {
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(p).add(0, 1, 0), 1.1);
                    }
                }
                default -> {}
            }
        }

        void harden(CurseEntity e, LivingEntity v) {
            effect(v, MobEffects.MOVEMENT_SLOWDOWN, 70, 3);
            effect(v, MobEffects.DIG_SLOWDOWN, 70, 1);
            Fx.root(v, 36);                           // set hard: no step, no jump, until the shell cracks
            add(e, fx(e, "ch_clay_shell", v.position(), v.getBbWidth(), 70).setFollow(v).setLen(v.getBbHeight()));
            HighCurses.note(id, "hardened");
        }
    }

    // =============================================================================================== Orchard Widow
    /** Shakes rotten fruit down on you (poison patches), roots erupt under your feet, and at low health it grieves and heals. */
    static final class OrchardWidow extends HighCurse {
        OrchardWidow() { super("orchard_widow"); }

        @Override
        protected double keepAt(CurseEntity e) { return 5.0; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (e.getHealth() < e.getMaxHealth() * 0.6f && ready(e, "grieve")) return "grieve";
            if (d < 11 && ready(e, "roots")) return "roots";
            if (d < 13 && ready(e, "fruit")) return "fruit";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "fruit" -> {
                    if (t == null) return;
                    Vec3 c = t.position();
                    for (int k = 0; k < 4; k++) {
                        double a = Math.toRadians(k * 90 + e.getRandom().nextInt(40));
                        double r = k == 0 ? 0.3 : 1.6;
                        Vec3 from = c.add(Math.cos(a) * r, 5.5, Math.sin(a) * r);
                        SpellFx f = add(e, fx(e, "ch_fruit", from, 0.3f, 60).setStyle(k));
                        HighWorld.shoot(e, from, new Vec3(0, -0.05, 0), 0.04, 0.35, 60, f, (p, hitE) -> {
                            Vec3 g = Fx.surface(e.level(), p.pos().add(0, 0.6, 0));
                            if (hitE != null) hit(e, hitE, damage(e, "fruit"));
                            add(e, fx(e, "ch_rot", g, 1.8f, 90));
                            soundAt(e, id, "impact", g, 1f);
                            HighWorld.every(e, 0, 90, i -> {
                                if (i % 15 == 0) for (LivingEntity v : victims(e, g, 1.8)) effect(v, MobEffects.POISON, 60, 0);
                            });
                        });
                    }
                }
                case "roots" -> {
                    if (t == null) return;
                    Vec3 g = Fx.surface(e.level(), t.position().add(0, 0.5, 0));
                    add(e, fx(e, "ch_root", g, 1.6f, 14));
                    HighWorld.laterAlways(e, 12, () -> {
                        add(e, fx(e, "ch_root", g, 1.6f, 32).setStyle(1));
                        soundAt(e, id, "impact", g, 1.3f);
                        for (LivingEntity v : victims(e, g, 1.7)) {
                            hit(e, v, damage(e, "roots"));
                            Fx.root(v, 40);
                            Fx.knock(v, new Vec3(0, 1, 0), 0.5);
                        }
                    });
                }
                case "grieve" -> {
                    add(e, fx(e, "ch_spores", e.position(), 4f, 64).setFollow(e).setLen(e.getBbHeight()));
                    HighWorld.every(e, 0, 60, i -> {
                        if (i % 10 == 0) e.heal(3);
                        if (i % 20 == 0) for (LivingEntity v : victims(e, e.position(), 4)) effect(v, MobEffects.POISON, 50, 0);
                    });
                }
                default -> {}
            }
        }
    }
}
