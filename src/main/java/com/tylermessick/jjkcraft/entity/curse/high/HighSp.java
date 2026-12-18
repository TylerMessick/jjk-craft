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

/**
 * Special-grade wanderers: two phases each. Phase one is the set-piece fight; at half health the "phase" clip plays,
 * a burst throws everyone back, a phase-two aura follows the body and the curse gets faster with a new attack.
 */
final class HighSp {
    private HighSp() {}

    abstract static class Special extends HighCurse {
        Special(String id) { super(id); }

        @Override
        protected boolean special() { return true; }
    }

    static boolean front(CurseEntity e, LivingEntity v, double cosHalf) {
        Vec3 f = Fx.flat(e.getViewVector(1f));
        Vec3 to = v.position().subtract(e.position());
        to = new Vec3(to.x, 0, to.z);
        return to.lengthSqr() < 0.5 || f.dot(to.normalize()) > cosHalf;
    }

    // =============================================================================================== Grave Bloom
    /** Phase one rooted in its grave: vine whip, a volley of tombstone petals, a spore cloud. Phase two it tears its
     * roots free, walks, and reaps around itself while the buried hands grab. */
    static final class GraveBloom extends Special {
        GraveBloom() { super("grave_bloom"); }

        @Override
        protected double keepAt(CurseEntity e) { return 3.0; }

        @Override
        protected int auraStyle() { return 0; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (phase2(e) && d < 5.5 && ready(e, "harvest")) return "harvest";
            if (d < 5 && ready(e, "whip")) return "whip";
            if (d < 9 && ready(e, "spores")) return "spores";
            if (d < 18 && ready(e, "petals")) return "petals";
            return null;
        }

        @Override
        protected void approach(CurseEntity e, LivingEntity t) {
            if (phase2(e)) super.approach(e, t);
            else {
                e.getNavigation().stop();
                face(e, t);
            }
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "whip" -> {
                    for (LivingEntity v : victims(e, e.position(), reach(e, atk))) {
                        if (!front(e, v, 0.3)) continue;
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(e.position()), 1.0);
                    }
                    sound(e, "impact", 1.2f, 1f);
                }
                case "petals" -> {
                    if (t == null) return;
                    Vec3 from = e.position().add(0, 2.2, 0);
                    Vec3 aim = t.position().add(0, 1, 0).subtract(from).normalize();
                    for (int k = 0; k < 6; k++) {
                        Vec3 v = aim.yRot((float) Math.toRadians((k - 2.5) * 13)).scale(0.75);
                        SpellFx f = add(e, fx(e, "ch_petal", from, 0.5f, 40).setStyle(k));
                        HighWorld.shoot(e, from, v, 0.012, 0.45, 34, f, (p, hitE) -> {
                            if (hitE != null) {
                                hit(e, hitE, damage(e, "petals"));
                                Fx.knock(hitE, p.vel(), 0.6);
                            }
                            add(e, fx(e, "ch_shock", Fx.surface(e.level(), p.pos().add(0, 0.6, 0)), 0.9f, 12).setStyle(2));
                            soundAt(e, id, "impact", p.pos(), 0.9f);
                        });
                    }
                }
                case "spores" -> {
                    add(e, fx(e, "ch_spores", e.position(), reach(e, atk), 80).setStyle(1).setLen(e.getBbHeight()));
                    HighWorld.every(e, 0, 80, i -> {
                        if (i % 20 == 0) for (LivingEntity v : victims(e, e.position(), reach(e, "spores"))) {
                            effect(v, MobEffects.WITHER, 60, 0);
                            hit(e, v, 2);
                        }
                    });
                }
                case "harvest" -> {
                    for (LivingEntity v : victims(e, e.position(), reach(e, atk))) {
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(e.position()), 1.4);
                    }
                    graveHands(e, 4.0, 8);
                    sound(e, "impact", 1.6f, 0.8f);
                }
                default -> {}
            }
        }

        void graveHands(CurseEntity e, double r, int n) {
            for (int k = 0; k < n; k++) {
                double a = Math.PI * 2 * k / n;
                Vec3 p = Fx.surface(e.level(), e.position().add(Math.cos(a) * r, 0.5, Math.sin(a) * r));
                int st = 3 + k % 2;
                HighWorld.laterAlways(e, k, () -> {
                    add(e, fx(e, "ch_hand", p, 0.8f, 26).setStyle(st).setDir(p.subtract(e.position())));
                    for (LivingEntity v : victims(e, p, 1.2)) Fx.root(v, 20);
                });
            }
        }

        @Override
        protected void phaseBurst(CurseEntity e) {
            graveHands(e, 3.0, 10);
        }
    }

    // =============================================================================================== Night Parade Herald
    /** Phase one leads a phantom procession that marches across the field, lances you with its lantern's gaze, spears
     * with its banner pole. Phase two the procession folds into it: faster, every stamp of its drum a shockwave. */
    static final class Herald extends Special {
        Herald() { super("night_parade_herald"); }

        @Override
        protected double keepAt(CurseEntity e) { return 3.0; }

        @Override
        protected int auraStyle() { return 1; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 3.8 && ready(e, "pole")) return "pole";
            if (phase2(e) && d < 8 && ready(e, "drum")) return "drum";
            if (d < 18 && ready(e, "procession")) return "procession";
            if (d < 18 && ready(e, "gaze") && e.hasLineOfSight(t)) return "gaze";
            return null;
        }

        Vec3 lantern(CurseEntity e) {
            return e.position().add(0, e.getBbHeight() * 0.95, 0);
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "pole" -> {
                    if (melee(e, t, atk, 0.9)) sound(e, "impact", 1.2f, 1f);
                }
                case "gaze" -> {
                    if (t == null) return;
                    SpellFx beam = add(e, fx(e, "ch_beam", lantern(e), 0.22f, 28).setTarget(t.position().add(0, 1.2, 0)));
                    Vec3[] aim = {t.position().add(0, 1.2, 0)};
                    HighWorld.every(e, 0, 26, i -> {
                        Vec3 want = t.position().add(0, t.getBbHeight() * 0.6, 0);
                        aim[0] = aim[0].add(want.subtract(aim[0]).scale(0.25));             // the gaze lags, so it can be outrun
                        beam.setPos(lantern(e));
                        beam.setTarget(aim[0]);
                        if (i % 5 == 0 && t.isAlive() && aim[0].distanceTo(want) < 1.2 && e.hasLineOfSight(t)) {
                            hit(e, t, damage(e, "gaze"));
                            t.setRemainingFireTicks(Math.max(t.getRemainingFireTicks(), 40));
                        }
                    });
                }
                case "procession" -> {
                    if (t == null) return;
                    Vec3 dir = flatDir(e, t);
                    Vec3 across = new Vec3(-dir.z, 0, dir.x);
                    Vec3 c = t.position();
                    Vec3 start = c.subtract(across.scale(11));
                    SpellFx[] ph = new SpellFx[7];
                    for (int k = 0; k < ph.length; k++) ph[k] = add(e, fx(e, "ch_phantom", start, 0.7f, 75).setStyle(k).setDir(across));
                    ListTag hitIds = new ListTag();
                    HighWorld.every(e, 0, 72, i -> {
                        for (int k = 0; k < ph.length; k++) {
                            double along = i * 0.34 - k * 1.5;
                            if (along < 0) continue;
                            Vec3 p = Fx.surface(e.level(), start.add(across.scale(along)).add(0, 1.2, 0));
                            ph[k].setPos(p);
                            for (LivingEntity v : victims(e, p, 1.0)) {
                                if (hitIds.contains(IntTag.valueOf(v.getId()))) continue;
                                hitIds.add(IntTag.valueOf(v.getId()));
                                hit(e, v, damage(e, "procession"));
                                Fx.knock(v, across.add(0, 0.4, 0), 1.2);
                            }
                        }
                    });
                }
                case "drum" -> {
                    Vec3 g = Fx.surface(e.level(), e.position().add(0, 0.5, 0));
                    add(e, fx(e, "ch_shock", g, reach(e, atk), 22).setStyle(3));
                    for (LivingEntity v : victims(e, g, reach(e, atk))) {
                        if (!v.onGround()) continue;                                          // jump the beat
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(g).add(0, 0.8, 0), 0.9);
                        effect(v, MobEffects.MOVEMENT_SLOWDOWN, 40, 1);
                    }
                }
                default -> {}
            }
        }
    }

    // =============================================================================================== Shibuya Conductor
    /** Phase one flags phantom trains through along rails it lays across your position, and punches tickets.
     * Phase two its clock breaks: it blinks at you in dashes and everything comes faster. */
    static final class Conductor extends Special {
        Conductor() { super("shibuya_conductor"); }

        @Override
        protected double keepAt(CurseEntity e) { return 2.4; }

        @Override
        protected int auraStyle() { return 2; }

        @Override
        protected float cooldownScale(CurseEntity e) {
            return phase2(e) ? 0.55f : 1f;
        }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 3.2 && ready(e, "punch")) return "punch";
            if (phase2(e) && d > 3 && d < 11 && ready(e, "rush")) return "rush";
            if (d < 26 && ready(e, "last_train")) return "last_train";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "punch" -> {
                    if (melee(e, t, atk, 0.5) && t != null) {
                        effect(t, MobEffects.MOVEMENT_SLOWDOWN, 40, 0);
                        sound(e, "impact", 1.2f, 1.1f);
                    }
                }
                case "last_train" -> {
                    if (t == null) return;
                    Vec3 dir = flatDir(e, t);
                    Vec3 line = e.getRandom().nextBoolean() ? new Vec3(-dir.z, 0, dir.x) : new Vec3(dir.z, 0, -dir.x);
                    Vec3 start = Fx.surface(e.level(), t.position().subtract(line.scale(16)).add(0, 1.5, 0));
                    add(e, fx(e, "ch_rail", start, 1.2f, 72).setLen(32).setDir(line).setStyle(1));
                    SpellFx[] train = new SpellFx[1];
                    ListTag hitIds = new ListTag();
                    HighWorld.every(e, 30, 42, i -> {
                        Vec3 head = start.add(line.scale(i * 0.95));
                        head = new Vec3(head.x, Fx.surface(e.level(), head.add(0, 1.5, 0)).y, head.z);
                        if (train[0] == null) {
                            train[0] = add(e, fx(e, "ch_train", head, 1.3f, 44).setLen(9).setDir(line));
                            soundAt(e, id, "train", t.position(), 3f);
                        }
                        train[0].setPos(head);
                        for (LivingEntity v : Fx.line(e.level(), head, head.subtract(line.scale(9)), 1.4, e)) {
                            if (v instanceof CurseEntity || hitIds.contains(IntTag.valueOf(v.getId()))) continue;
                            hitIds.add(IntTag.valueOf(v.getId()));
                            hit(e, v, damage(e, "last_train"));
                            Fx.knock(v, line.add(0, 0.7, 0), 2.2);
                        }
                    });
                }
                case "rush" -> {
                    if (t == null) return;
                    Vec3 dir = flatDir(e, t);
                    Vec3 dest = Fx.surface(e.level(), t.position().subtract(dir.scale(1.3)).add(0, 0.5, 0));
                    if (e.level().noCollision(e, e.getBoundingBox().move(dest.subtract(e.position())))) {
                        add(e, fx(e, "ch_smear", e.position(), e.getBbWidth(), 14).setLen(e.getBbHeight()).setStyle(3).setTarget(dest));
                        Fx.teleport(e, dest);
                        face(e, t);
                    }
                    if (e.distanceTo(t) < reach(e, atk)) {
                        hit(e, t, damage(e, atk));
                        sound(e, "impact", 1.3f, 1.2f);
                    }
                }
                default -> {}
            }
        }
    }

    // =============================================================================================== Veil Keeper
    /** Phase one drops its curtain over you both: a ring of hanging veil you cannot leave and darkness inside, where it is
     * tougher; the weighted hem lashes. Phase two the curtain splits open and every eye on it burns whatever it sees. */
    static final class VeilKeeper extends Special {
        VeilKeeper() { super("veil_keeper"); }

        @Override
        protected double keepAt(CurseEntity e) { return 3.0; }

        @Override
        protected int auraStyle() { return 3; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            long now = e.level().getGameTime();
            if (d < 4.6 && ready(e, "unveil")) return "unveil";
            if (phase2(e) && d < 15 && ready(e, "gaze") && e.hasLineOfSight(t)) return "gaze";
            if (d < 10 && ready(e, "drape") && now > s(e).getLong("veilUntil")) return "drape";
            return null;
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "unveil" -> {
                    for (LivingEntity v : victims(e, e.position(), reach(e, atk))) {
                        if (!front(e, v, -0.2)) continue;
                        hit(e, v, damage(e, atk));
                        Vec3 side = Fx.flat(e.getViewVector(1f)).yRot((float) Math.toRadians(90));
                        Fx.knock(v, side.add(0, 0.3, 0), 1.0);
                    }
                }
                case "drape" -> {
                    Vec3 c = t == null ? e.position() : e.position().add(t.position()).scale(0.5);
                    c = Fx.surface(e.level(), c.add(0, 0.5, 0));
                    double r = 6;
                    int life = 180;
                    add(e, fx(e, "ch_veil", c, (float) r, life));
                    var s = s(e);
                    s.putLong("veilUntil", e.level().getGameTime() + life);
                    s.putDouble("vx", c.x);
                    s.putDouble("vy", c.y);
                    s.putDouble("vz", c.z);
                    Vec3 cc = c;
                    for (LivingEntity v : victims(e, c, r)) hit(e, v, damage(e, atk));
                    HighWorld.every(e, 0, life, i -> {
                        for (LivingEntity v : victims(e, cc, r + 2)) {
                            Vec3 off = v.position().subtract(cc);
                            double d = Math.sqrt(off.x * off.x + off.z * off.z);
                            if (d > r - 0.5 && d < r + 2) {                                // the curtain holds them in
                                Vec3 in = new Vec3(-off.x, 0, -off.z).normalize();
                                v.setDeltaMovement(in.x * 0.35, v.getDeltaMovement().y, in.z * 0.35);
                                v.hurtMarked = true;
                            }
                            if (i % 20 == 0 && d < r) effect(v, MobEffects.DARKNESS, 40, 0);
                        }
                    });
                }
                case "gaze" -> {
                    if (t == null) return;
                    HighWorld.every(e, 0, 30, i -> {
                        if (i % 6 != 0 || !t.isAlive()) return;
                        if (e.hasLineOfSight(t) && e.distanceTo(t) < 15) {
                            add(e, fx(e, "ch_gaze", e.position().add(0, e.getBbHeight() * 0.6, 0), 0.4f, 8).setTarget(t.position().add(0, 1.3, 0)));
                            hit(e, t, damage(e, "gaze"));
                        }
                    });
                }
                default -> {}
            }
        }

        @Override
        protected float defend(CurseEntity e, DamageSource src, float amount) {
            var s = s(e);
            if (e.level().getGameTime() < s.getLong("veilUntil")
                    && e.position().distanceTo(new Vec3(s.getDouble("vx"), s.getDouble("vy"), s.getDouble("vz"))) < 6) return amount * 0.75f;
            return amount;
        }
    }

    // =============================================================================================== Wanderer of Ruin
    /** Phase one: the ringed staff, and rubble that falls out of nowhere on marked ground around you. Phase two it
     * straightens under its ruin and leaps, bringing the whole weight down. */
    static final class Wanderer extends Special {
        Wanderer() { super("wanderer_of_ruin"); }

        @Override
        protected double keepAt(CurseEntity e) { return 2.6; }

        @Override
        protected int auraStyle() { return 4; }

        @Override
        protected String choose(CurseEntity e, LivingEntity t, double d) {
            if (d < 4 && ready(e, "staff")) return "staff";
            if (phase2(e) && d > 3 && d < 13 && ready(e, "topple")) return "topple";
            if (d < 15 && ready(e, "collapse")) return "collapse";
            return null;
        }

        @Override
        protected void during(CurseEntity e, String atk, int t, @Nullable LivingEntity tg) {
            if (atk.equals("topple") && t == 6 && tg != null) {
                Vec3 to = tg.position().subtract(e.position());
                e.setDeltaMovement(to.x / 10, 0.7, to.z / 10);
            }
        }

        @Override
        protected void contact(CurseEntity e, String atk, @Nullable LivingEntity t) {
            switch (atk) {
                case "staff" -> {
                    for (LivingEntity v : victims(e, e.position(), reach(e, atk))) {
                        if (!front(e, v, 0.1)) continue;
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(e.position()), 1.0);
                    }
                    sound(e, "impact", 1.2f, 1f);
                }
                case "collapse" -> {
                    if (t == null) return;
                    Vec3 c = t.position();
                    for (int k = 0; k < 8; k++) {
                        double a = Math.toRadians(k * 47 + 13), r = k == 0 ? 0 : 1.6 + (k % 3) * 1.1;
                        Vec3 g = Fx.surface(e.level(), c.add(Math.cos(a) * r, 0.5, Math.sin(a) * r));
                        int delay = k * 2;
                        HighWorld.laterAlways(e, delay, () -> add(e, fx(e, "ch_rubble", g, 1.4f, 22)));
                        HighWorld.laterAlways(e, delay + 20, () -> {
                            add(e, fx(e, "ch_rubble", g, 1.4f, 26).setStyle(1));
                            soundAt(e, id, "impact", g, 1.2f);
                            for (LivingEntity v : victims(e, g, 1.5)) {
                                hit(e, v, damage(e, "collapse"));
                                effect(v, MobEffects.MOVEMENT_SLOWDOWN, 40, 1);
                            }
                        });
                    }
                }
                case "topple" -> {
                    Vec3 g = Fx.surface(e.level(), e.position().add(0, 0.5, 0));
                    add(e, fx(e, "ch_shock", g, 4.5f, 24).setStyle(1));
                    for (LivingEntity v : victims(e, g, 4.2)) {
                        hit(e, v, damage(e, atk));
                        Fx.knock(v, v.position().subtract(g).add(0, 0.8, 0), 1.5);
                    }
                }
                default -> {}
            }
        }
    }
}
