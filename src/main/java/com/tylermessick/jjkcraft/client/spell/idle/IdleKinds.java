package com.tylermessick.jjkcraft.client.spell.idle;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.client.spell.blood.Vol;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.idle.ItFx;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

import static com.tylermessick.jjkcraft.client.spell.blood.Vol.argb;

/**
 * Idle Transfiguration's shapes. Palette (Design tab): flesh #C98E7A, stitches #3B1F1F, soul cyan #5BE3D3; soul hits
 * flash cyan. Flesh is drawn as shaded volume on the alpha layer; only the soul (cyan) glows, on the additive layer.
 */
public final class IdleKinds {
    private IdleKinds() {}

    static final int FLESH = 0xC98E7A, FLESH_D = 0x8A5246, FLESH_L = 0xE8B8A8, STITCH = 0x3B1F1F, SOUL = 0x5BE3D3,
            SOUL_D = 0x1E7F7A, BONE = 0xE4D8C0, BONE_D = 0x9C8E74, GUM = 0x6E2A2E;

    public static void register() {
        SpellKinds.register(ItFx.PALM, IdleKinds::palm);
        SpellKinds.register(ItFx.TRANSFIG, IdleKinds::transfig);
        SpellKinds.register(ItFx.POOL, IdleKinds::pool);
        SpellKinds.register(ItFx.FORM, IdleKinds::form);
        SpellKinds.register(ItFx.SPIRIT, IdleKinds::spirit);
        SpellKinds.register(ItFx.SOUL_MARK, IdleKinds::soulMark);
        SpellKinds.register(ItFx.BURST, IdleKinds::burst);
    }

    static Vol.Paint flesh(float a) {
        return (n, u, v) -> argb(a, Pal.lerp(FLESH_D, FLESH_L, Vol.lit(n, 0.3f)));
    }

    static Vol.Paint bone(float a) {
        return (n, u, v) -> argb(a, Pal.lerp(BONE_D, BONE, Vol.lit(n, 0.35f)));
    }

    static boolean selfFirstPerson(LivingEntity e, FxCanvas c) {
        return e == Minecraft.getInstance().player && !c.camera.isDetached();
    }

    /** A soul silhouette (head, torso, arms, legs) as translucent cyan boxes in a body frame, pushed by {@code off}. */
    static void ghost(FxCanvas c, Vec3[] f, double s, Vec3 off, float a) {
        int col = argb(0.22f * a, SOUL), rim = argb(0.38f * a, SOUL);
        double[][] parts = {{-0.25, 0.75, -0.13, 0.25, 1.5, 0.13}, {-0.24, 1.5, -0.24, 0.24, 1.98, 0.24}, {-0.5, 0.78, -0.12, -0.26, 1.48, 0.12},
                {0.26, 0.78, -0.12, 0.5, 1.48, 0.12}, {-0.24, 0, -0.12, -0.01, 0.75, 0.12}, {0.01, 0, -0.12, 0.24, 0.75, 0.12}};
        for (double[] p : parts) box(c, f, s, off, p, col);
        for (double[] p : parts) {
            Vec3 a0 = Vol.at(f, s, p[0], p[1], 0).add(off), a1 = Vol.at(f, s, p[3], p[1], 0).add(off);
            Vec3 b0 = Vol.at(f, s, p[0], p[4], 0).add(off), b1 = Vol.at(f, s, p[3], p[4], 0).add(off);
            c.ribbon(Layer.HOT, a0, b0, 0.03f, rim);
            c.ribbon(Layer.HOT, a1, b1, 0.03f, rim);
        }
    }

    static void box(FxCanvas c, Vec3[] f, double s, Vec3 off, double[] b, int argb) {
        Vec3[] p = new Vec3[8];
        for (int i = 0; i < 8; i++) p[i] = Vol.at(f, s, (i & 1) == 0 ? b[0] : b[3], (i & 2) == 0 ? b[1] : b[4], (i & 4) == 0 ? b[2] : b[5]).add(off);
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        for (int[] fc : faces) c.quad(Layer.GLOW, p[fc[0]], p[fc[1]], p[fc[2]], p[fc[3]], argb);
    }

    /** A hand shape (palm and five fingers) as glowing strokes around {@code at} on the plane of (u, v), size {@code h}. */
    static void hand(FxCanvas c, Vec3 at, Vec3 u, Vec3 v, double h, int argb, float w) {
        Vec3 wrist = at.subtract(v.scale(h * 0.45));
        Vec3[] palm = {wrist.add(u.scale(-h * 0.22)), wrist.add(u.scale(h * 0.22)), at.add(u.scale(h * 0.26)).add(v.scale(h * 0.05)), at.add(u.scale(-h * 0.26)).add(v.scale(h * 0.05))};
        for (int i = 0; i < 4; i++) c.ribbon(Layer.HOT, palm[i], palm[(i + 1) % 4], w, argb);
        double[][] fing = {{-0.24, 0.4, -0.25}, {-0.09, 0.5, -0.08}, {0.07, 0.52, 0.04}, {0.21, 0.44, 0.18}, {-0.3, 0.12, -0.75}};
        for (double[] fi : fing) {
            Vec3 base = at.add(u.scale(h * fi[0])).add(v.scale(fi == fing[4] ? -h * 0.2 : h * 0.05));
            Vec3 dir = v.scale(Math.cos(fi[2])).add(u.scale(Math.sin(fi[2])));
            c.ribbon(Layer.HOT, base, base.add(dir.scale(h * fi[1])), w, w * 0.6f, argb, argb);
        }
    }

    // ---------------------------------------------------------------- Soul Touch

    /**
     * Soul Touch landing: a cyan handprint flares on the body where the palm struck, a ripple runs over the body, and the
     * soul (a translucent cyan silhouette) is jolted out of the back for a beat before it snaps back in.
     */
    static void palm(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        float t = c.age, p = c.progress();
        Vec3 dir = c.fwd();
        double s = e.getBbHeight() / 1.8;
        double yaw = Math.atan2(-dir.x, dir.z);
        Vec3 fwdBody = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        // the body seen as facing the caster: its front is -dir
        Vec3[] f = {right.scale(-1), new Vec3(0, 1, 0), fwdBody.scale(-1)};
        Vec3 face = new Vec3(0, e.getBbHeight() * 0.62, 0).subtract(dir.scale(e.getBbWidth() * 0.52));
        float flare = t < 2 ? 1 : 1 - p;
        hand(c, face, right, new Vec3(0, 1, 0), 0.55 * s * (1 + 0.15 * Math.min(1, t / 2)), argb(0.75f * flare, SOUL), 0.06f * (float) s);
        Vol.Q q = Vol.of(c);
        Vol.blob(q, Layer.HOT, face, 0.5 * s, argb(0.35f * flare, SOUL), argb(0, SOUL_D), 12, 0.1f, fx.getId());
        // ripple rings spreading over the body plane
        for (int k = 0; k < 2; k++) {
            float rk = Mth.clamp(t / 8f - k * 0.3f, 0, 1);
            if (rk <= 0 || rk >= 1) continue;
            Vol.torus(q, Layer.HOT, face, dir, 0.2 * s + rk * 0.7 * s, 0.025 * s, 20, 3, 0, (n, u, v) -> argb(0.5f * (1 - rk), SOUL));
        }
        // the soul jolted out of the back
        float jolt = t < 3 ? t / 3f : Math.max(0, 1 - (t - 3) / 7f);
        if (jolt > 0) ghost(c, f, s, dir.scale(0.75 * jolt * s), jolt);
    }

    /**
     * A body being reshaped: flesh bulges swell out of it at fixed points and twist, dark stitches spiral around it as
     * the seams pull, and a cyan pulse runs up the body at the end, when the new shape takes.
     */
    static void transfig(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        Vol.Q q = Vol.of(c);
        float t = c.age, T = Math.max(1, c.len());
        float k = Mth.clamp(t / T, 0, 1);
        double h = e.getBbHeight(), w = e.getBbWidth() * 0.55;
        Random rnd = new Random(fx.getId() * 61L);
        for (int i = 0; i < 9; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2 + k * 1.4 * (i % 2 == 0 ? 1 : -1);
            double y = h * (0.15 + 0.75 * rnd.nextDouble());
            float g = Mth.clamp(k * 1.6f - i * 0.07f, 0, 1);
            if (g <= 0) continue;
            Vec3 at = new Vec3(Math.cos(ang) * w, y, Math.sin(ang) * w);
            double r = (0.12 + 0.18 * rnd.nextDouble()) * g * (1 + 0.15 * Math.sin(t * 1.3 + i));
            Vec3 out = new Vec3(Math.cos(ang), 0.2 * (rnd.nextDouble() - 0.5), Math.sin(ang)).normalize();
            Vec3[] b = Vol.basis(out);
            Vol.ellipsoid(q, Layer.GLOW, at.add(out.scale(r * 0.4)), out.scale(1.2), b[0], b[1], r, 10, flesh(0.97f));
        }
        // stitches spiralling round the body: a dark seam with crossbars
        int n = 30;
        for (int i = 0; i < n * k; i++) {
            double u = i / (double) n;
            double ang = u * Math.PI * 5 + t * 0.15;
            Vec3 a = new Vec3(Math.cos(ang) * w * 1.08, h * u, Math.sin(ang) * w * 1.08);
            double ang2 = (u + 1.0 / n) * Math.PI * 5 + t * 0.15;
            Vec3 b2 = new Vec3(Math.cos(ang2) * w * 1.08, h * (u + 1.0 / n), Math.sin(ang2) * w * 1.08);
            c.ribbon(Layer.GLOW, a, b2, 0.04f, argb(0.95f, STITCH));
            if (i % 2 == 0) {
                Vec3 tan = b2.subtract(a).normalize(), up = new Vec3(0, 1, 0).subtract(tan.scale(tan.y)).normalize();
                c.ribbon(Layer.GLOW, a.subtract(up.scale(0.07)), a.add(up.scale(0.07)), 0.03f, argb(0.95f, STITCH));
            }
        }
        if (k > 0.75f) {
            float s = (k - 0.75f) / 0.25f;
            c.ring(Layer.HOT, new Vec3(0, h * s, 0), (float) (w * 1.4), 0.12f, 24, argb(0.6f * (1 - s * 0.5f), SOUL), false);
        }
    }

    /** A pool of flesh on the ground: folded radial ridges that twitch, a dark stitched rim, the colour of raw skin. */
    static void pool(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), t = c.age, p = c.progress();
        float a = Mth.clamp(t / 4f, 0, 1) * (1 - p * p);
        if (a <= 0) return;
        int seg = 22;
        double r = R * (0.5 + 0.5 * Mth.clamp(t / 6f, 0, 1));
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            double ridge = 0.06 + 0.06 * Math.sin(i * 2.3 + t * 0.4);
            Vec3 ctr = c.onGround(Vec3.ZERO, 0.08f + (float) ridge);
            Vec3 o0 = c.onGround(new Vec3(Math.cos(a0) * r, 0, Math.sin(a0) * r), 0.03f);
            Vec3 o1 = c.onGround(new Vec3(Math.cos(a1) * r, 0, Math.sin(a1) * r), 0.03f);
            float l = 0.55f + 0.45f * (float) Math.sin(i * 1.7);
            c.quad(Layer.GLOW, ctr, ctr, o1, o0, argb(0.95f * a, Pal.lerp(FLESH_D, FLESH, l)));
            c.ribbon(Layer.GLOW, o0.add(0, 0.02, 0), o1.add(0, 0.02, 0), 0.06f, argb(0.95f * a, STITCH));
        }
        for (int i = 0; i < 6; i++) {
            double ang = i * 1.05 + 0.3;
            Vec3 at = c.onGround(new Vec3(Math.cos(ang) * r * 0.55, 0, Math.sin(ang) * r * 0.55), 0.05f);
            Vol.sphere(q, Layer.GLOW, at, 0.1 + 0.04 * Math.sin(t * 0.8 + i), 8, flesh(0.95f * a));
        }
    }

    // ---------------------------------------------------------------- Body Repel

    /**
     * Body Repel's shapes on the caster, in the body frame. Blade arm: the right forearm stretched into a long tapered
     * blade of flesh with a bone edge, held forward and down. Wing glide: two bat-like wings of skin on finger bones from
     * the shoulder blades, spread wider while falling. Spike shell: bone spikes out of the back, the shoulders and the
     * forearms, each rooted in a swollen collar of flesh. The flesh twists into the shape over the first ticks.
     */
    static void form(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        Vol.Q q = Vol.of(c);
        Vec3[] f = Vol.body(e, c.partial);
        double s = e.getBbHeight() / 1.8 / (e.isCrouching() ? 0.83 : 1);
        float t = c.age, grow = Mth.clamp(t / 6f, 0, 1);
        grow = 1 - (1 - grow) * (1 - grow);
        boolean self = selfFirstPerson(e, c);
        switch (fx.style()) {
            case 1 -> {
                if (self) {
                    // first person: the blade juts from the lower right of the view
                    Vec3 cam = c.cam;
                    Vec3 look = Vec3.directionFromRotation(e.getXRot(), e.getYRot());
                    Vec3 r = look.cross(new Vec3(0, 1, 0)).normalize();
                    Vec3 base = cam.add(look.scale(0.55)).add(r.scale(0.32)).add(0, -0.38, 0);
                    Vec3 tip = base.add(look.scale(1.3 * grow)).add(r.scale(-0.12)).add(0, 0.12, 0);
                    blade(q, c, base, tip, r, 0.09, grow);
                    return;
                }
                Vec3 elbow = Vol.at(f, s, 0.38, 1.05, 0.05);
                Vec3 tip = Vol.at(f, s, 0.42, 0.85 - 0.25 * grow, 0.2 + 1.45 * grow);
                Vol.tube(q, Layer.GLOW, new Vec3[]{Vol.at(f, s, 0.37, 1.38, 0), elbow, Vol.at(f, s, 0.39, 0.86, 0.2)},
                        new double[]{0.15 * s, 0.17 * s, 0.15 * s}, 8, flesh(0.97f));
                blade(q, c, Vol.at(f, s, 0.39, 0.86, 0.2), tip, f[0], 0.13 * s, grow);
            }
            case 2 -> {
                float fall = e.onGround() ? 0 : Mth.clamp((float) -e.getDeltaMovement().y * 4, 0, 1);
                float spread = 0.55f + 0.45f * Math.max(fall, 0.3f);
                float flap = (float) Math.sin(t * (e.onGround() ? 0.15 : 0.4)) * 0.12f;
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 root = Vol.at(f, s, side * 0.14, 1.36, -0.16);
                    Vec3 shoulder = root.add(Vol.at(f, s, side * 0.5 * grow, 0.25, -0.15));
                    Vec3[] tips = new Vec3[4];
                    for (int k = 0; k < 4; k++) {
                        double ang = (0.2 + k * 0.38) * spread + flap;
                        tips[k] = shoulder.add(Vol.at(f, s, side * Math.cos(ang) * (1.6 - k * 0.15) * grow, Math.sin(ang - 0.6) * (1.3 - k * 0.1) * grow - 0.2 * k, -0.25 - 0.08 * k));
                    }
                    Vol.tube(q, Layer.GLOW, new Vec3[]{root, shoulder}, new double[]{0.07 * s, 0.06 * s}, 6, bone(0.97f));
                    for (int k = 0; k < 4; k++) Vol.cone(q, Layer.GLOW, shoulder, tips[k], 0.045 * s, 0.015 * s, 5, bone(0.97f));
                    Vec3 hip = Vol.at(f, s, side * 0.26, 0.85, -0.05);
                    Vec3[] edge = {tips[0], tips[1], tips[2], tips[3], hip};
                    for (int k = 0; k < 4; k++) {
                        float l = 0.45f + 0.12f * k;
                        int col = argb(0.82f, Pal.lerp(FLESH_D, FLESH, l));
                        Vec3 mid = edge[k].lerp(edge[k + 1], 0.5).lerp(shoulder, 0.18);
                        c.quad(Layer.GLOW, shoulder, edge[k], mid, edge[k + 1], col);
                    }
                }
            }
            case 3 -> {
                double[][] spikes = {{0, 1.42, -0.14, 0, 0.2, -1, 0.7}, {-0.14, 1.25, -0.14, -0.3, 0.1, -1, 0.6}, {0.14, 1.25, -0.14, 0.3, 0.1, -1, 0.6},
                        {0, 1.05, -0.14, 0, -0.1, -1, 0.55}, {-0.12, 0.9, -0.14, -0.3, -0.2, -1, 0.45}, {0.12, 0.9, -0.14, 0.3, -0.2, -1, 0.45},
                        {-0.4, 1.5, -0.02, -0.6, 0.7, -0.3, 0.55}, {0.4, 1.5, -0.02, 0.6, 0.7, -0.3, 0.55}, {-0.47, 1.05, -0.08, -1, 0.1, -0.5, 0.35},
                        {0.47, 1.05, -0.08, 1, 0.1, -0.5, 0.35}, {-0.07, 1.62, -0.18, -0.2, 0.5, -1, 0.5}, {0.07, 1.62, -0.18, 0.2, 0.5, -1, 0.5}};
                for (double[] sp : spikes) {
                    Vec3 root = Vol.at(f, s, sp[0], sp[1], sp[2]);
                    Vec3 dir = Vol.at(f, 1, sp[3], sp[4], sp[5]).normalize();
                    Vec3 tip = root.add(dir.scale(sp[6] * s * grow));
                    Vol.sphere(q, Layer.GLOW, root, 0.08 * s, 7, flesh(0.97f));
                    Vol.cone(q, Layer.GLOW, root, tip, 0.065 * s, 0.0, 6, bone(0.98f));
                }
            }
            default -> {}
        }
    }

    static void blade(Vol.Q q, FxCanvas c, Vec3 base, Vec3 tip, Vec3 side, double w, float grow) {
        Vec3 d = tip.subtract(base);
        Vec3 up = d.cross(side).normalize();
        int n = 6;
        Vec3[] spine = new Vec3[n + 1];
        double[] rad = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double u = i / (double) n;
            spine[i] = base.add(d.scale(u)).add(up.scale(Math.sin(u * Math.PI) * w * 0.4));
            rad[i] = w * (1 - u * 0.85) * (i == n ? 0.1 : 1);
        }
        Vol.tube(q, Layer.GLOW, spine, rad, 6, flesh(0.97f));
        // the bone edge: a thin pale fin along the top, serrated
        for (int i = 0; i < n; i++) {
            Vec3 a = spine[i].add(up.scale(rad[i] * 0.9)), b = spine[i + 1].add(up.scale(rad[i + 1] * 0.9));
            Vec3 ea = a.add(up.scale(w * 0.9 * (1 - i / (double) n))), eb = b.add(up.scale(w * 0.6 * (1 - (i + 1) / (double) n)));
            c.quad(Layer.GLOW, a, b, eb, ea.lerp(eb, 0.35), argb(0.98f, Pal.lerp(BONE_D, BONE, 0.7f)));
        }
        // stitches across the join
        Vec3 j = spine[1];
        c.ribbon(Layer.GLOW, j.add(up.scale(-w)), j.add(up.scale(w)), 0.025f, argb(0.95f, STITCH));
    }

    // ---------------------------------------------------------------- Instant Spirit Body

    /**
     * The Instant Spirit Body over the caster's (enlarged) body: heavy bone plates over the shoulders and chest, forearms
     * swollen into clawed gauntlets, a ridge of spikes down the spine, a crown of curved horns behind the head, and
     * stitched seams across the torso that glow soul cyan and pulse. It unfolds over the first ticks and folds away at
     * the end.
     */
    static void spirit(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        Vol.Q q = Vol.of(c);
        Vec3[] f = Vol.body(e, c.partial);
        double s = e.getBbHeight() / 1.8 / (e.isCrouching() ? 0.83 : 1);
        float t = c.age, life = Math.max(1, fx.life());
        float k = Mth.clamp(t / 8f, 0, 1) * Mth.clamp((life - t) / 10f, 0, 1);
        if (k <= 0) return;
        float pulse = 0.6f + 0.4f * (float) Math.sin(t * 0.35);
        boolean self = selfFirstPerson(e, c);
        if (self) {
            // first person: claws at the edges of the view
            Vec3 cam = c.cam, look = Vec3.directionFromRotation(e.getXRot(), e.getYRot());
            Vec3 r = look.cross(new Vec3(0, 1, 0)).normalize();
            for (int side = -1; side <= 1; side += 2) {
                Vec3 base = cam.add(look.scale(0.6)).add(r.scale(side * 0.42)).add(0, -0.42, 0);
                for (int i = 0; i < 3; i++) {
                    Vec3 tip = base.add(look.scale(0.32 * k)).add(r.scale(side * (-0.05 + i * 0.05))).add(0, 0.1 + i * 0.03, 0);
                    Vol.cone(q, Layer.GLOW, base.add(r.scale(side * i * 0.04)), tip, 0.025, 0.0, 5, bone(0.97f));
                }
            }
            return;
        }
        // shoulder and chest plates
        for (int side = -1; side <= 1; side += 2) {
            Vec3 sh = Vol.at(f, s, side * 0.38, 1.47, 0);
            Vec3[] b = {f[0].scale(side), f[1], f[2]};
            Vol.ellipsoid(q, Layer.GLOW, sh, b[0].scale(1.1), b[1].scale(0.7), b[2].scale(0.9), 0.24 * s * k, 12, bone(0.98f));
            for (int i = 0; i < 3; i++) {
                Vec3 root = sh.add(Vol.at(f, s, side * 0.1, 0.08, -0.12 + i * 0.12));
                Vol.cone(q, Layer.GLOW, root, root.add(Vol.at(f, s, side * 0.22, 0.32 - i * 0.05, -0.05).scale(k)), 0.05 * s, 0, 5, bone(0.98f));
            }
            // gauntlets with three claws
            Vec3 wrist = Vol.at(f, s, side * 0.4, 0.82, 0.08);
            Vol.ellipsoid(q, Layer.GLOW, Vol.at(f, s, side * 0.4, 0.98, 0.04), f[0], f[1].scale(1.6), f[2], 0.15 * s * k, 10, flesh(0.97f));
            for (int i = 0; i < 3; i++) {
                Vec3 root = wrist.add(Vol.at(f, s, side * (0.04 * (i - 1)), -0.04, 0.05));
                Vec3 tip = root.add(Vol.at(f, s, side * 0.04 * (i - 1), -0.36, 0.2 + 0.04 * i).scale(k));
                Vol.cone(q, Layer.GLOW, root, tip, 0.04 * s, 0, 5, bone(0.98f));
            }
        }
        Vol.ellipsoid(q, Layer.GLOW, Vol.at(f, s, 0, 1.2, 0.07), f[0].scale(1.0), f[1].scale(1.3), f[2].scale(0.45), 0.3 * s * k, 14, flesh(0.9f));
        // spine ridge
        for (int i = 0; i < 6; i++) {
            Vec3 root = Vol.at(f, s, 0, 0.85 + i * 0.13, -0.15);
            Vol.cone(q, Layer.GLOW, root, root.add(Vol.at(f, s, 0, 0.12, -0.3 - 0.05 * (i % 2)).scale(k)), 0.06 * s, 0, 5, bone(0.98f));
        }
        // horn crown behind the head
        for (int i = -2; i <= 2; i++) {
            Vec3 root = Vol.at(f, s, i * 0.09, 1.82, -0.18);
            Vec3 mid = root.add(Vol.at(f, s, i * 0.06, 0.22, -0.1).scale(k));
            Vec3 tip = mid.add(Vol.at(f, s, i * 0.08, 0.14, 0.08).scale(k));
            Vol.tube(q, Layer.GLOW, new Vec3[]{root, mid, tip}, new double[]{0.045 * s, 0.03 * s, 0.0}, 5, bone(0.98f));
        }
        // stitched seams: dark thread with soul-cyan light seeping out
        double[][] seams = {{-0.22, 1.42, 0.2, 0.2, 0.98, 0.2}, {0.18, 1.4, 0.2, -0.16, 0.95, 0.2}, {-0.12, 1.92, 0.28, 0.14, 1.66, 0.28}};
        for (double[] sm : seams) {
            Vec3 a = Vol.at(f, s, sm[0], sm[1], sm[2]), b = Vol.at(f, s, sm[3], sm[4], sm[5]);
            c.ribbon(Layer.HOT, a, b, 0.07f * (float) s, argb(0.5f * pulse * k, SOUL));
            c.ribbon(Layer.GLOW, a, b, 0.03f * (float) s, argb(0.95f * k, STITCH));
            Vec3 d = b.subtract(a), side = d.cross(f[2]).normalize();
            for (int i = 1; i < 6; i++) {
                Vec3 p = a.add(d.scale(i / 6.0));
                c.ribbon(Layer.GLOW, p.add(side.scale(-0.06 * s)), p.add(side.scale(0.06 * s)), 0.025f * (float) s, argb(0.95f * k, STITCH));
            }
        }
        // the soul showing through: a faint cyan rim around the body
        Vol.blob(q, Layer.HOT, Vol.at(f, s, 0, 1.2, 0.12), 0.35 * s, argb(0.18f * pulse * k, SOUL), argb(0, SOUL_D), 12, 0.1f, 2);
    }

    // ---------------------------------------------------------------- Self-Embodiment of Perfection

    /**
     * Soul stacks on a body inside Self-Embodiment of Perfection: one cyan hand mark per stack circling above the head,
     * and cyan cracks spreading over the body as the stacks rise toward the transfiguration.
     */
    static void soulMark(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        int n = Math.max(0, fx.style());
        float t = c.age;
        double h = e.getBbHeight();
        Vec3 top = new Vec3(0, h + 0.35, 0);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / Math.max(1, n) + t * 0.05;
            Vec3 at = top.add(Math.cos(a) * 0.45, 0, Math.sin(a) * 0.45);
            Vec3 u = new Vec3(-Math.sin(a), 0, Math.cos(a)), v = new Vec3(0, 1, 0);
            hand(c, at, u, v, 0.22, argb(0.7f, SOUL), 0.03f);
        }
        if (n > 0 && !(selfFirstPerson(e, c))) {
            Random rnd = new Random(e.getId() * 7L);
            double w = e.getBbWidth() * 0.55;
            for (int i = 0; i < n * 3; i++) {
                double ang = rnd.nextDouble() * Math.PI * 2, y = h * (0.2 + 0.7 * rnd.nextDouble());
                Vec3 a = new Vec3(Math.cos(ang) * w, y, Math.sin(ang) * w);
                Vec3 b = new Vec3(Math.cos(ang + 0.35) * w, y + (rnd.nextDouble() - 0.5) * 0.4, Math.sin(ang + 0.35) * w);
                c.ribbon(Layer.HOT, a, b, 0.04f, argb(0.25f + 0.08f * n, SOUL));
            }
        }
    }

    /** An isomer bursting: chunks of flesh flung out and falling, dark blood spatter, and a cyan puff of soul. */
    static void burst(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float p = c.progress(), t = c.age, s = c.size();
        Random rnd = new Random(fx.getId() * 101L);
        Vec3 d = c.fwd();
        for (int i = 0; i < 14; i++) {
            Vec3 v = d.scale(0.4).add(rnd.nextGaussian(), rnd.nextGaussian() * 0.5 + 0.4, rnd.nextGaussian()).normalize();
            double sp = s * (0.12 + rnd.nextDouble() * 0.12);
            Vec3 at = v.scale(sp * t).add(0, -0.03 * t * t, 0);
            Vol.sphere(q, Layer.GLOW, at, 0.08 + rnd.nextDouble() * 0.1, 7, flesh(0.97f * (1 - p * p)));
        }
        for (int i = 0; i < 10; i++) {
            Vec3 v = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() * 0.4, rnd.nextGaussian()).normalize();
            c.ribbon(Layer.GLOW, v.scale(0.2 * s), v.scale((0.5 + p) * s).add(0, -0.2 * p, 0), 0.08f, 0.02f, argb(0.85f * (1 - p), GUM), argb(0, STITCH));
        }
        Vol.blob(q, Layer.HOT, Vec3.ZERO, s * (0.4 + p), argb(0.4f * (1 - p), SOUL), argb(0, SOUL_D), 12, 0.3f, fx.getId());
    }
}
