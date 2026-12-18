package com.tylermessick.jjkcraft.client.spell.limitless;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;
import static com.tylermessick.jjkcraft.client.spell.limitless.LmDraw.*;

/**
 * Limitless technique: client-only drawing (SpellKinds.register calls), run in client setup.
 * Every shape is authored: it has one centre or one path (the hands, the beam, the well's axis), its own timing, and the
 * technique palette. Orbs are volumes (shaded sphere meshes, orbit ribbons, spikes), never flat discs or rings; nothing
 * is scattered at random: seeded streaks follow spirals, cones and great circles. tools/preview/m2-limitless.html is a
 * line-for-line port of this file, so tune there and keep the two in step.
 */
public final class LimitlessKinds {
    private LimitlessKinds() {}

    public static void register() {
        SpellKinds.register("infinity_dimple", LimitlessKinds::infinityDimple);
        SpellKinds.register("infinity_ripple", LimitlessKinds::infinityRipple);
        SpellKinds.register("infinity_on", LimitlessKinds::infinityOn);
        SpellKinds.register("blue_fold", LimitlessKinds::blueFold);
        SpellKinds.register("blue_core", LimitlessKinds::blueCore);
        SpellKinds.register("maximum_blue", LimitlessKinds::maximumBlue);
        SpellKinds.register("red_charge", LimitlessKinds::redCharge);
        SpellKinds.register("red_beam", LimitlessKinds::redBeam);
        SpellKinds.register("purple_charge", LimitlessKinds::purpleCharge);
        SpellKinds.register("purple_sphere", LimitlessKinds::purpleSphere);
        SpellKinds.register("purple_wake", LimitlessKinds::purpleWake);
        SpellKinds.register("lm_debris", LimitlessKinds::debrisTrail);
    }

    // ================================================================ orbs

    /**
     * Blue: a navy body with lighter bands winding round it, a luminous blue heart, a cyan limb, two orbit ribbons, and
     * (with {@code swirl}) streaks spiralling inward with tiny debris converging on it.
     */
    static void blueOrb(FxCanvas c, Vec3 at, float r, float t, int seed, float alpha, float swirl) {
        if (r <= 0.01f || alpha <= 0.01f) return;
        Vec3 ax = rotate(unit(seed * 3 + 1).add(0, 1.6, 0).normalize(), UP, t * 0.03);
        if (swirl > 0) blueStreaks(c, at, r, t, seed, alpha * swirl);
        globe(c, Layer.GLOW, at, r * 1.16f, g(BLUE_DEEP, BLUE, 0f, 0.55f * alpha, 2.4f).bands(6, 3, 0.55f, -0.5f).noise(0.05f).axis(ax, t * 0.12f), t, seed);
        globe(c, Layer.INK, at, r, g(BLUE_INK, BLUE_DEEP, 0.92f * alpha, 0.8f * alpha, 1.4f).bands(5, 4, 0.35f, -0.7f).noise(0.03f).axis(ax, t * 0.2f), t, seed + 1);
        globe(c, Layer.HOT, at, r * 0.98f, g(BLUE_DEEP, BLUE_MID, 0.14f * alpha, 0.65f * alpha, 1.6f).bands(5, 4, 0.85f, -0.7f).noise(0.03f).axis(ax, t * 0.2f), t, seed + 1);
        float pul = 1 + 0.1f * Mth.sin(t * 0.9f);
        globe(c, Layer.HOT, at, r * 0.5f * pul, g(BLUE_MID, BLUE, 0.35f * alpha, 0f, 0.7f).grid(7, 12), t, seed + 2);
        globe(c, Layer.HOT, at, r * 0.26f * pul, g(SIX, BLUE_MID, 0.7f * alpha, 0f, 0.8f).grid(6, 10), t, seed + 3);
        for (int i = 0; i < 2; i++) {
            Vec3 n = rotate(unit(seed * 5 + i * 11 + 4), ax, t * (0.05f + 0.03f * i));
            orbit(c, Layer.HOT, at, r * (1.22f + 0.1f * i), n, t * (0.35f - 0.12f * i) + i * 2, 0.035f + 0.05f * r, SIX, BLUE, 0.7f * alpha, 0.25f * alpha, r);
        }
    }

    static void blueStreaks(FxCanvas c, Vec3 at, float r, float t, int seed, float alpha) {
        Vec3 ax = unit(seed * 9 + 5).add(0, 2, 0).normalize();
        Vec3[] b0 = basis(ax);
        for (int i = 0; i < 16; i++) {
            float p = frac(hash(seed, i) + t / 22f), tilt = (hash(seed, i + 30) - 0.5f) * 1.6f;
            Vec3 n = ax.add(b0[0].scale(tilt)).normalize();
            Vec3[] b = basis(n);
            float th0 = hash(seed, i + 60) * Mth.TWO_PI;
            Vec3[] pts = new Vec3[10];
            for (int j = 0; j < 10; j++) {
                float pj = Math.max(0, p - j * 0.03f), rad = Mth.lerp(easeIn(pj), 3.1f, 1.0f) * r;
                double th = th0 + 3.2 * pj + 2.2 * pj * pj;
                pts[j] = at.add(b[0].scale(Math.cos(th) * rad)).add(b[1].scale(Math.sin(th) * rad));
            }
            float a = (float) Math.pow(Mth.sin(p * Mth.PI), 0.8) * 0.8f * alpha;
            line(c, Layer.GLOW, pts, 0.025f + 0.06f * r, 0f, Pal.lerp(BLUE, SIX, p), BLUE_DEEP, a, 0f);
            line(c, Layer.HOT, new Vec3[]{pts[0], pts[1], pts[2], pts[3]}, 0.012f + 0.03f * r, 0f, SIX, BLUE, a * 0.75f, 0f);
        }
        for (int i = 0; i < 12; i++) {
            float p = frac(hash(seed, i + 300) + t / 16f);
            Vec3 sw = rotate(unit(seed * 5 + i), UP, p * 2.2);
            float rad = Mth.lerp(p * p, 3.4f, 1.0f) * r;
            float s = (0.025f + 0.035f * hash(seed, i + 9)) * (0.6f + 0.6f * r) * (1 - 0.6f * p);
            c.billboard(Layer.GLOW, at.add(sw.scale(rad)), s, i * 41 + t * 9, argb(0.85f * Mth.sin(p * Mth.PI) * alpha, DUST));
        }
    }

    /**
     * Red: a dark crimson outline, a plasma body, a bright crimson heart, outward spikes with dark outlines, heat
     * shimmer rising off it and motes driven away.
     */
    static void redOrb(FxCanvas c, Vec3 at, float r, float t, int seed, float alpha) {
        if (r <= 0.005f || alpha <= 0.01f) return;
        Vec3 ax = rotate(unit(seed + 3), UP, t * 0.05);
        Vec3[] vv = view(c, at);
        for (int i = 0; i < 6; i++) {
            float p = frac(hash(seed, i + 90) + t / 14f), x0 = (hash(seed, i + 91) - 0.5f) * 1.6f * r;
            Vec3[] pts = new Vec3[7];
            for (int j = 0; j < 7; j++) {
                float u = j / 6f, y = r * (0.6f + 2.4f * (p * 0.7f + u * 0.5f));
                float x = x0 * (1 + u) + Mth.sin(u * 7 + t * 0.6f + i) * 0.12f * r;
                pts[j] = at.add(vv[0].scale(x)).add(vv[1].scale(y));
            }
            line(c, Layer.GLOW, pts, 0.05f * r + 0.02f, 0.01f, RED, RED_DARK, 0.28f * alpha * Mth.sin(p * Mth.PI), 0f);
        }
        globe(c, Layer.GLOW, at, r * 1.12f, g(RED_INK, RED_INK, 0f, 0.95f * alpha, 5f).noise(0.04f).axis(ax, t * 0.1f), t, seed);
        globe(c, Layer.GLOW, at, r, g(RED, RED_DARK, 0.95f * alpha, 0.95f * alpha, 1.3f).bands(4, 3, 0.3f, 0.8f).noise(0.05f).axis(ax, t * 0.25f), t, seed + 1);
        globe(c, Layer.HOT, at, r * 0.7f, g(RED_HOT, RED, 0.75f * alpha, 0f, 1f).grid(6, 10), t, seed + 2);
        Vec3[][] sp = new Vec3[14][];
        for (int i = 0; i < 14; i++) {
            Vec3 d = rotate(unit(seed * 11 + i), ax, t * 0.12);
            float len = r * (0.9f + hash(seed, i) * 1.4f) * (0.65f + 0.35f * Mth.sin(t * 0.9f + i * 1.7f));
            sp[i] = new Vec3[]{at.add(d.scale(r * 0.8f)), at.add(d.scale(r * 0.95f + len))};
        }
        float sw = 0.05f + r * 0.2f;
        for (Vec3[] s : sp) c.ribbon(Layer.GLOW, s[0], s[1], sw * 1.9f, 0f, argb(0.85f * alpha, RED_INK), argb(0f, RED_INK));
        for (Vec3[] s : sp) c.ribbon(Layer.HOT, s[0], s[1], sw, 0f, argb(0.85f * alpha, RED_HOT), argb(0f, RED));
        for (int i = 0; i < 12; i++) {
            float p = frac(hash(seed, i + 40) + t / 10f);
            Vec3 d = unit(seed * 3 + i + 77);
            Vec3 q = at.add(d.scale(r * 1.05f + p * (0.4f + 2.6f * r)));
            c.ribbon(Layer.HOT, q, q.add(d.scale(0.06f + 0.12f * p)), 0.03f, 0f, argb(0.75f * (1 - p) * alpha, RED_HOT), argb(0f, RED));
        }
    }

    /**
     * Purple: a churning violet mass with a dark torn outline, a lavender heart, blue and red filaments still twisting
     * inside it, white noise (Design tab: purple always has white noise inside) and crackling arcs on its surface.
     */
    static void purpleMass(FxCanvas c, Vec3 at, float r, float t, int seed, float alpha) {
        if (r <= 0.01f || alpha <= 0.01f) return;
        Vec3 ax = rotate(new Vec3(0.3, 1, 0.2).normalize(), UP, t * 0.04);
        globe(c, Layer.GLOW, at, r * 1.07f, g(PURPLE_INK, PURPLE_INK, 0f, 0.9f * alpha, 4.5f).noise(0.07f).grid(11, 20).axis(ax, t * 0.15f), t * 1.4f, seed);
        globe(c, Layer.GLOW, at, r, g(PURPLE, PURPLE_DEEP, 0.9f * alpha, 0.95f * alpha, 1.4f).bands(3, 5, 0.4f, 1.1f).noise(0.06f).grid(11, 20).axis(ax, t * 0.3f), t * 1.4f, seed + 1);
        globe(c, Layer.HOT, at, r * 0.96f, g(PURPLE_MID, PURPLE_LIGHT, 0f, 0.45f * alpha, 2.5f).bands(4, -3, 0.6f, -1.3f).noise(0.06f).grid(11, 20).axis(ax, -t * 0.2f), t * 1.4f, seed + 1);
        globe(c, Layer.HOT, at, r * 0.55f * (1 + 0.06f * Mth.sin(t * 1.3f)), g(LAVENDER, PURPLE, 0.5f * alpha, 0f, 1f).grid(7, 12), t, seed + 2);
        // blue and red filaments twisting inside
        for (int k = 0; k < 4; k++) {
            Vec3 n = rotate(unit(seed * 17 + k), ax, t * (0.12f + 0.05f * k) * (k % 2 == 1 ? -1 : 1));
            Vec3[] b = basis(n);
            float rr = r * (0.38f + 0.12f * k);
            Vec3[] pts = new Vec3[17];
            for (int j = 0; j <= 16; j++) {
                double a = j / 16.0 * Math.PI * 1.6 + t * 0.35 * (k % 2 == 1 ? 1 : -1) + k;
                double wv = Math.sin(a * 3 + t * 0.8 + k) * 0.25 * rr;
                pts[j] = at.add(b[0].scale(Math.cos(a) * rr)).add(b[1].scale(Math.sin(a) * rr)).add(n.scale(wv));
            }
            boolean red = k % 2 == 1;
            line(c, Layer.HOT, pts, 0.02f + 0.05f * r, 0.02f + 0.05f * r, red ? RED : BLUE_MID, red ? RED_HOT : SIX, 0f, 0.7f * alpha);
        }
        // white noise inside, re-seeded every tick
        int tick = (int) t;
        int specks = Math.min(70, 16 + (int) (r * 18));
        for (int i = 0; i < specks; i++) {
            Vec3 d = unit(tick * 977 + i * 31 + seed);
            float rr = (float) Math.cbrt(hash(tick * 31 + i, seed)) * r * 0.85f;
            float sz = (0.012f + 0.025f * hash(i, tick)) * Math.max(0.6f, r);
            c.billboard(Layer.HOT, at.add(d.scale(rr)), sz, i * 37, argb(0.55f * hash(i + 7, tick) * alpha, 0xF2EEFF));
        }
        // crackling arcs on the near surface, re-seeded every 2 ticks
        int slot = (int) (t / 2);
        Vec3 vc = toCam(c, at);
        for (int i = 0; i < 5; i++) {
            Vec3 d = unit(slot * 131 + i * 7 + seed);
            if (d.dot(vc) < 0.1) d = d.subtract(vc.scale(2 * d.dot(vc) - 0.2)).normalize();
            Vec3[] bd = basis(d);
            Vec3 tan = bd[hash(slot, i) < 0.5f ? 0 : 1];
            Vec3[] pts = new Vec3[6];
            for (int j = 0; j < 6; j++) {
                Vec3 q = d.add(tan.scale((j - 2.5) * 0.14)).add(bd[1].scale((hash(slot * 7 + i, j) - 0.5) * 0.12)).normalize();
                pts[j] = at.add(q.scale(r * (1.03f + 0.06f * hash(slot + i, j))));
            }
            float al = (0.5f + 0.5f * hash(slot, i + 3)) * alpha;
            line(c, Layer.GLOW, pts, 0.06f + 0.04f * r, 0.06f + 0.04f * r, PURPLE_INK, PURPLE_INK, 0.6f * al, 0.6f * al);
            line(c, Layer.HOT, pts, 0.025f + 0.02f * r, 0.025f + 0.02f * r, i % 2 == 1 ? SIX : LAVENDER, LAVENDER, 0.85f * al, 0.6f * al);
        }
    }

    // ================================================================ Infinity

    /**
     * A patch of space grid pressed in where something is stopped: lines bend into a dimple toward the holder and
     * shimmer; faint cyan with a blue fringe, fading out at the patch edge. {@code n} points back the way it came.
     */
    static void spaceGrid(FxCanvas c, Vec3 at, Vec3 n, float s, float depth, float wave, float waveSpeed, float alpha) {
        if (alpha <= 0.01f) return;
        Vec3[] b = basis(n);
        int lines = 7, pts = 11;
        float h = 2 * s / (lines - 1);
        for (int pass = 0; pass < 2; pass++) {
            int rgb = pass == 0 ? SIX : BLUE;
            float pa = pass == 0 ? 0.30f : 0.16f;
            Vec3 shift = n.scale(pass == 0 ? 0 : 0.025);
            for (int dir = 0; dir < 2; dir++) {
                for (int i = 0; i < lines; i++) {
                    Vec3[] p = new Vec3[pts];
                    float[] a = new float[pts];
                    for (int k = 0; k < pts; k++) {
                        float x = -s + 2 * s * k / (pts - 1), y = -s + h * i;
                        float gx = dir == 0 ? x : y, gy = dir == 0 ? y : x;
                        float r = Mth.sqrt(gx * gx + gy * gy) / s;
                        float d = -depth * (float) Math.exp(-r * r * 2.6f) + wave * Mth.sin(r * 9f - c.age * waveSpeed) * (float) Math.exp(-r * 1.8f);
                        p[k] = at.add(b[0].scale(gx)).add(b[1].scale(gy)).add(n.scale(d)).add(shift);
                        float e = clamp01(1 - r * r);
                        a[k] = alpha * pa * e * e;
                    }
                    for (int k = 0; k + 1 < pts; k++) {
                        if (a[k] + a[k + 1] < 0.01f) continue;
                        c.ribbon(Layer.GLOW, p[k], p[k + 1], 0.018f, 0.018f, argb(a[k], rgb), argb(a[k + 1], rgb));
                    }
                }
            }
        }
        // a pinpoint where space is most folded
        float g = 0.5f + 0.5f * Mth.sin(c.age * 1.3f);
        c.billboard(Layer.HOT, at.add(n.scale(-depth)), 0.035f + 0.02f * g, c.age * 7, argb(alpha * 0.45f, SIX));
    }

    static void infinityDimple(SpellFx fx, FxCanvas c) {
        float a = clamp01(c.age / 5f);
        spaceGrid(c, Vec3.ZERO, c.fwd(), c.size(), 0.16f * c.size(), 0.025f, 0.35f, a);
    }

    static void infinityRipple(SpellFx fx, FxCanvas c) {
        float t = c.age;
        float a = clamp01(t / 2f) * clamp01((fx.life() - t) / 6f);
        float s = c.size() * (1f + 0.25f * easeOut(t / 10f));
        spaceGrid(c, Vec3.ZERO, c.fwd(), s, 0.28f * c.size() * (float) Math.exp(-t / 5f), 0.06f * (float) Math.exp(-t / 7f), 1.2f, a);
    }

    /**
     * On switch-on: a shimmer of bent light hugs the holder's outline (measured like the CE aura's silhouette) and one
     * bright band sweeps up the body and over the head, then it is gone. Never drawn round the holder's own camera.
     */
    static void infinityOn(SpellFx fx, FxCanvas c) {
        float life = Math.max(1, fx.life());
        float p = clamp01(c.age / life), fade = clamp01((life - c.age) / 5f) * clamp01(c.age / 1.5f);
        if (fade <= 0.01f) return;
        Entity holder = fx.follow();
        float h = holder != null ? holder.getBbHeight() : 1.8f;
        float yaw = holder instanceof LivingEntity le ? Mth.rotLerp(c.partial, le.yBodyRotO, le.yBodyRot) : -fx.aimYaw();
        Vec3 eye = new Vec3(0, h * 0.9, 0);
        if (c.cam.distanceToSqr(eye) < 0.36) return;
        Vec3 vw = new Vec3(0, h * 0.5, 0).subtract(c.cam);
        Vec3 side = new Vec3(vw.z, 0, -vw.x);
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 back = vw.normalize().scale(-0.2);
        float t = c.age, ys = -0.15f + 1.3f * easeOut(p);
        int n = 20;
        for (int pass = 0; pass < 2; pass++) {
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                for (int i = 0; i < n; i++) {
                    float y0 = 0.02f + 0.92f * i / n, y1 = 0.02f + 0.92f * (i + 1) / n;
                    float a0 = outlineBand(y0, ys, fade), a1 = outlineBand(y1, ys, fade);
                    if (a0 + a1 < 0.01f) continue;
                    if (pass == 0) {
                        c.ribbon(Layer.GLOW, outlinePt(side, sgn, y0, 0.03f, h, yaw, t), outlinePt(side, sgn, y1, 0.03f, h, yaw, t), 0.16f, 0.16f,
                                argb(a0 * 0.35f, BLUE_MID), argb(a1 * 0.35f, BLUE_MID));
                    } else {
                        c.ribbon(Layer.HOT, outlinePt(side, sgn, y0, 0, h, yaw, t), outlinePt(side, sgn, y1, 0, h, yaw, t), 0.03f, 0.03f,
                                argb(a0 * 0.8f, SIX), argb(a1 * 0.8f, SIX));
                    }
                }
            }
        }
        // over the head
        float hy = 0.94f, hw = silhouette(hy, side, yaw) + 0.07f, ah = outlineBand(1.0f, ys, fade);
        if (ah > 0.01f) {
            Vec3[] arc = new Vec3[11];
            for (int k = 0; k <= 10; k++) {
                double a = Math.PI * k / 10;
                arc[k] = side.scale(Math.cos(a) * hw).add(0, hy * h + Math.sin(a) * 0.16, 0);
            }
            line(c, Layer.GLOW, arc, 0.16f, 0.16f, BLUE_MID, BLUE_MID, ah * 0.35f, ah * 0.35f);
            line(c, Layer.HOT, arc, 0.03f, 0.03f, SIX, SIX, ah * 0.8f, ah * 0.8f);
        }
        // ripples across the body at the band
        for (int k = 0; k < 3; k++) {
            float y = ys + (k - 1) * 0.035f;
            if (y < 0.02f || y > 0.95f) continue;
            float a = outlineBand(y, ys, fade) * 0.3f, w = silhouette(y, side, yaw) + 0.07f;
            Vec3[] pts = new Vec3[9];
            for (int j = 0; j <= 8; j++) {
                float u = j / 8f * 2 - 1;
                pts[j] = side.scale(u * w).add(0, y * h + 0.02f * Mth.sin(u * 9 + t * 1.4f + k), 0).add(back.scale(Math.sqrt(Math.max(0, 1 - u * u))));
            }
            line(c, Layer.GLOW, pts, 0.03f, 0.03f, SIX, SIX, a, a);
        }
        // glints riding the band on each side
        if (ys >= 0 && ys <= 1) {
            for (int sgn = -1; sgn <= 1; sgn += 2)
                glint(c, outlinePt(side, sgn, Math.min(0.93f, ys), 0.02f, h, yaw, t), 0.18f, 0.03f, SIX, 0.7f * fade, 20 + t * 9 * sgn);
        }
    }

    /** Alpha of the outline at height y: a faint whole outline plus the bright band at ys. */
    private static float outlineBand(float y, float ys, float fade) {
        float d = y - ys;
        return (0.10f * fade + 0.75f * (float) Math.exp(-d * d / (2 * 0.06f * 0.06f))) * fade;
    }

    private static Vec3 outlinePt(Vec3 side, int sgn, float y, float off, float h, float yaw, float t) {
        float hw = silhouette(y, side, yaw) + 0.07f + off + 0.02f * Mth.sin(y * 23 + t * 1.1f + sgn);
        return side.scale(sgn * hw).add(0, y * h, 0);
    }

    // ================================================================ Blue

    /** Space pinching shut: streaks on a sphere collapse into {@code at} as k runs 0 to 1, twisting as they go. */
    static void pinch(FxCanvas c, Vec3 at, float R, float k, float t, int seed, float alpha) {
        if (alpha <= 0.01f) return;
        for (int i = 0; i < 18; i++) {
            Vec3 d = unit(seed * 13 + i), ax = unit(seed * 13 + i + 50);
            Vec3[] pts = new Vec3[6];
            for (int j = 0; j < 6; j++) {
                float kk = clamp01(k - j * 0.05f), rad = R * (1 - easeIn(kk)) * (1 + j * 0.12f) + 0.04f;
                pts[j] = at.add(rotate(d, ax, kk * 1.6f + j * 0.1f).scale(rad));
            }
            line(c, Layer.GLOW, pts, 0.09f, 0.02f, BLUE_MID, BLUE_DEEP, 0.55f * alpha, 0f);
            line(c, Layer.HOT, new Vec3[]{pts[0], pts[1], pts[2]}, 0.035f, 0.01f, SIX, BLUE, 0.85f * alpha, 0f);
        }
    }

    /**
     * Blink: space pinches shut round where the caster stood, a compressed after-image line with speed lines runs to
     * where they reappear, and space pinches in round them there.
     */
    static void blueFold(SpellFx fx, FxCanvas c) {
        float t = c.age, life = Math.max(1, fx.life());
        Vec3 tgt = fx.target();
        Vec3 end = tgt == null ? c.fwd().scale(8) : tgt.subtract(c.world);
        Vec3 d = end.lengthSqr() < 1e-4 ? c.fwd() : end.normalize();
        Vec3[] b = basis(d);
        int seed = fx.getId();
        if (t < 9 && !camInside(c, Vec3.ZERO, 1.0)) {
            float k = clamp01(t / 6f), fade = 1 - clamp01((t - 6) / 3f);
            pinch(c, Vec3.ZERO, 1.7f, k, t, seed, fade);
            blueOrb(c, Vec3.ZERO, 0.36f * (1 - easeIn(k)) + 0.03f, t, seed, fade, 0);
            if (t > 5 && t < 8) glint(c, Vec3.ZERO, 0.9f * (1 - (t - 5) / 3f), 0.05f, SIX, 0.8f, 30);
        }
        if (t < life) {
            float a = 1 - smooth(t / life), head = Math.min(1, (t + 1) / 2f);
            int n = 16;
            Vec3[] core = new Vec3[n + 1];
            for (int k = 0; k <= n; k++) core[k] = end.scale(head * k / n);
            line(c, Layer.GLOW, core, 0.55f * a, 0.35f * a, BLUE_DEEP, BLUE, 0.4f * a, 0.3f * a);
            line(c, Layer.HOT, core, 0.11f * a, 0.08f * a, SIX, SIX, 0.8f * a, 0.65f * a);
            for (int s = 0; s < 8; s++) {
                double ang = s * Math.PI * 2 / 8 + hash(seed, s) * 0.5;
                Vec3 q = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang))).scale(0.25f + 0.2f * hash(seed, s + 8));
                float u0 = hash(seed, s + 16) * 0.5f, u1 = Math.min(1, u0 + 0.3f + 0.2f * hash(seed, s + 24));
                c.ribbon(Layer.HOT, end.scale(u0 * head).add(q), end.scale(u1 * head).add(q), 0f, 0.05f * a, argb(0f, BLUE), argb(0.6f * a, SIX));
            }
        }
        if (t < 10 && !camInside(c, end, 1.3)) {
            float k = clamp01((t - 0.5f) / 6f), fade = clamp01(t / 1.5f) * (1 - clamp01((t - 7) / 3f));
            pinch(c, end, 1.5f, k, t, seed + 3, fade);
            blueOrb(c, end, 0.3f * Mth.sin(Math.min(1, t / 8f) * Mth.PI) + 0.02f, t, seed + 1, fade, 0);
        }
    }

    /** Blue's pull point: a Blue orb with its inward swirl; grows in over 6 ticks, implodes over the last 6. size = scale. */
    static void blueCore(SpellFx fx, FxCanvas c) {
        float t = c.age, life = Math.max(1, fx.life());
        float grow = easeOut3(t / 6f), end = clamp01((life - t) / 6f);
        float s = c.size() * grow * (0.15f + 0.85f * end);
        if (s <= 0.01f) return;
        blueOrb(c, Vec3.ZERO, 0.65f * s, t, fx.getId(), 1f, 1f);
        if (t > life - 3) glint(c, Vec3.ZERO, 1.2f * (life - t) / 3f, 0.06f, SIX, 0.8f, 45);
    }

    // ================================================================ Maximum Blue

    /**
     * Maximum Blue, drawn from the well's ground point: the core (a big Blue orb) rises to {@code len}; six spiral arms
     * wind up from the ground into it, turning the way the debris and the caught mobs orbit, with streaks riding them;
     * dashed pull lines run inward along the terrain. The last 12 ticks speed everything up and crush it into the core.
     */
    static void maximumBlue(SpellFx fx, FxCanvas c) {
        float t = c.age, life = Math.max(1, fx.life());
        float R = c.size(), lift = c.len();
        int seed = fx.getId();
        float rise = easeOut3(t / 10f), end = clamp01((life - t) / 12f);
        float speed = 1 + (1 - end) * 1.5f, in = clamp01(t / 4f);
        Vec3 core = new Vec3(0, lift * rise, 0);
        for (int i = 0; i < 16; i++) {
            double ang = i * Math.PI * 2 / 16 + hash(seed, i) * 0.2;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            for (int j = 0; j < 3; j++) {
                float q = frac(hash(seed, i * 7 + j) + j / 3f + t * speed / 22f);
                float d0 = Mth.lerp(q, R, 0.9f), d1 = d0 + 0.7f * (1 - q * 0.6f);
                float al = 0.42f * Mth.sin(q * Mth.PI) * in * end;
                c.ribbon(Layer.GLOW, c.onGround(dir.scale(d0), 0.06f), c.onGround(dir.scale(d1), 0.06f), 0.07f, 0.03f, argb(al, SIX), argb(al * 0.3f, BLUE));
            }
        }
        // the vortex arms
        int arms = 6, m = 22;
        Vec3[][] pts = new Vec3[arms][m + 1];
        float[][] al = new float[arms][m + 1];
        for (int i = 0; i < arms; i++) {
            for (int j = 0; j <= m; j++) {
                float u = j / (float) m;
                float rad = Mth.lerp((float) Math.pow(u, 0.8), R * 0.92f, 0.9f * (0.4f + 0.6f * end));
                double th = i * Math.PI * 2 / arms + u * 4.2 + t * 0.16 * speed;
                Vec3 flat = new Vec3(Math.cos(th) * rad, 0, Math.sin(th) * rad);
                double gy = c.onGround(flat, 0.12f).y;
                pts[i][j] = new Vec3(flat.x, Mth.lerp((float) Math.pow(u, 1.5), (float) gy, (float) core.y), flat.z);
                al[i][j] = Mth.sin(Mth.PI * Math.min(1, u * 1.15f)) * in;
            }
        }
        for (int i = 0; i < arms; i++) {
            for (int j = 0; j < m; j++) {
                float u = j / (float) m, u1 = (j + 1) / (float) m;
                int col = Pal.lerp(BLUE_DEEP, BLUE_MID, u);
                c.ribbon(Layer.GLOW, pts[i][j], pts[i][j + 1], 0.42f * (1 - 0.5f * u), 0.42f * (1 - 0.5f * u1), argb(0.3f * al[i][j], col), argb(0.3f * al[i][j + 1], col));
            }
        }
        for (int i = 0; i < arms; i++) {
            for (int j = 0; j < m; j++) {
                int col = Pal.lerp(BLUE, SIX, j / (float) m);
                c.ribbon(Layer.HOT, pts[i][j], pts[i][j + 1], 0.07f, 0.07f, argb(0.55f * al[i][j], col), argb(0.55f * al[i][j + 1], col));
            }
        }
        // streaks riding the funnel
        for (int i = 0; i < 20; i++) {
            float p = frac(hash(seed, i + 50) + t * speed / 26f);
            float th0 = hash(seed, i + 90) * Mth.TWO_PI, r0 = R * (0.75f + 0.2f * hash(seed, i + 130));
            Vec3[] s = new Vec3[6];
            for (int j = 0; j < 6; j++) {
                float pj = Math.max(0, p - j * 0.025f);
                float rad = Mth.lerp((float) Math.pow(pj, 0.8), r0, 0.9f);
                double th = th0 + pj * 4.2 + t * 0.16 * speed;
                Vec3 flat = new Vec3(Math.cos(th) * rad, 0, Math.sin(th) * rad);
                double gy = c.onGround(flat, 0.15f).y;
                s[j] = new Vec3(flat.x, Mth.lerp((float) Math.pow(pj, 1.5), (float) gy, (float) core.y), flat.z);
            }
            line(c, Layer.HOT, s, 0.06f, 0f, SIX, BLUE, Mth.sin(p * Mth.PI) * 0.8f * in, 0f);
        }
        float cs = (1.0f + 0.08f * Mth.sin(t * 0.5f)) * (0.2f + 0.8f * end) * easeOut3(t / 6f);
        blueOrb(c, core, 1.05f * cs, t, seed, 1f, 1f);
        if (t > life - 4) glint(c, core, 2.4f * (life - t) / 4f, 0.1f, SIX, 0.8f, 30);
    }

    // ================================================================ Red

    /** Right-hand fingertip through the red_charge clip (tools/anim/clips.py), body frame {right, up, forward}. */
    static Vec3 redHand(FxCanvas c, float t) {
        float[][] k = {
                {0, 0.40f, 0.86f, 0.00f},
                {5, 0.40f, 1.17f, -0.20f},
                {16, 0.42f, 1.22f, -0.25f},
                {18, 0.27f, 1.40f, 0.86f},
        };
        float[] a = k[0], b = k[k.length - 1];
        float u = 1;
        for (int i = 0; i + 1 < k.length; i++) {
            if (t <= k[i + 1][0]) {
                a = k[i];
                b = k[i + 1];
                u = (t - a[0]) / (b[0] - a[0]);
                u = i == 0 ? easeOut(u) : i == 2 ? easeIn(u) : smooth(u);
                break;
            }
        }
        return body(c, Mth.lerp(u, a[1], b[1]), Mth.lerp(u, a[2], b[2]), Mth.lerp(u, a[3], b[3]));
    }

    /** Red charging at the drawn-back fingertips; style 1 = released, the orb rides the thrust in. */
    static void redCharge(SpellFx fx, FxCanvas c) {
        float t = c.age;
        float chargeT = Math.max(1, c.size());
        boolean released = c.style() == 1;
        Vec3 hand = redHand(c, Math.min(t, 18));
        if (!released && t > chargeT) hand = redHand(c, chargeT); // held at full charge until the thrust
        float grow = easeOut(t / chargeT);
        float pulse = 1 + 0.08f * Mth.sin(t * (0.6f + t * 0.06f));
        float r = (0.06f + 0.26f * grow) * pulse;
        if (released && t > chargeT) r *= 1 - clamp01((t - chargeT) / 3f) * 0.5f;
        redOrb(c, hand, r, t, fx.getId(), clamp01(t / 2f));
        // the anticipation glint as the charge tops out
        float g = clamp01(1 - Math.abs(t - (chargeT - 1)) / 4f);
        glint(c, hand, 0.3f + 0.9f * g, 0.045f, RED_HOT, 0.8f * g, 20 + t * 3);
    }

    /** A cone shell along {@code f}, apex at {@code apex} and opening backward, shaded brighter where seen edge-on. */
    static void coneShell(FxCanvas c, Vec3 apex, Vec3 f, float len, float rad, float alpha, float t, float seed) {
        Vec3[] b = basis(f);
        int seg = 16, rings = 4;
        Vec3 vc = toCam(c, apex.subtract(f.scale(len * 0.5f)));
        Vec3[][] P = new Vec3[rings + 1][seg + 1];
        for (int i = 0; i <= rings; i++) {
            float u = i / (float) rings;
            for (int j = 0; j <= seg; j++) {
                double a = j * Math.PI * 2 / seg + seed;
                Vec3 q = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
                P[i][j] = apex.subtract(f.scale(len * u)).add(q.scale(rad * Math.pow(u, 0.75) * (1 + 0.06 * Math.sin(a * 3 + t))));
            }
        }
        for (int i = 0; i < rings; i++) {
            float u = (i + 0.5f) / rings;
            int col = Pal.lerp(RED, RED_DARK, u);
            for (int j = 0; j < seg; j++) {
                double a = (j + 0.5) * Math.PI * 2 / seg + seed;
                Vec3 q = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
                Vec3 nrm = q.scale(len).add(f.scale(rad)).normalize();
                float rim = 1 - (float) Math.abs(nrm.dot(vc));
                float al = alpha * (0.06f + 0.94f * rim * rim * rim) * Mth.sin(Mth.PI * Math.min(1, u * 1.2f + 0.1f));
                if (al > 0.004f) c.quad(Layer.GLOW, P[i][j], P[i][j + 1], P[i + 1][j + 1], P[i + 1][j], argb(al, col));
            }
        }
    }

    /**
     * Red fired: a crimson lance from the fingertips (len blocks along the aim) with a dark outline and a hot core, two
     * dark strands twisting round it, a spiked head riding the front, cone-shaped pressure shells flaring back along the
     * path as the front passes, dust shoved outward, and a swelling burst of spikes where it stops, held about a second.
     * size = radius.
     */
    static void redBeam(SpellFx fx, FxCanvas c) {
        float t = c.age, L = Math.max(1, c.len()), r = c.size();
        int seed = fx.getId();
        Vec3 f = c.fwd(), ux = c.right(), uy = c.up();
        float vis = 1 - smooth((t - 8) / 10f);
        float w = (t < 1.5f ? Mth.lerp(t / 1.5f, 1.6f, 1f) : 1f) * (1 - 0.55f * smooth((t - 7) / 11f));
        float front = L * smooth(t / 4f) + 0.01f;
        float reach = Math.min(L, front * 1.3f + 1);
        for (float st = 2.5f; st <= L; st += 3.5f) {
            float la = t - 4 * smooth(st / L) * 0.9f;
            if (la < 0 || la > 8) continue;
            float e = la / 8f;
            coneShell(c, f.scale(st + 0.4f), f, (1.0f + 2.2f * easeOut(e)) * r, (0.7f + 2.0f * easeOut(e)) * r, 0.55f * (float) Math.pow(1 - e, 1.3), t, st);
        }
        if (vis > 0.01f) {
            int n = Math.max(2, (int) (reach / 1.5f));
            Vec3[] axis = new Vec3[n + 1];
            float[] k = new float[n + 1];
            for (int i = 0; i <= n; i++) {
                axis[i] = f.scale(reach * i / n);
                k[i] = Math.min(1, reach * i / n / 1.2f + 0.15f) * r * w;
            }
            // the game sorts each translucent batch by distance, so the lance is drawn in INK (after the cone shells'
            // GLOW) and its outline is nudged away from the camera to stay under the body
            for (int i = 0; i < n; i++) c.ribbon(Layer.GLOW, axis[i], axis[i + 1], 2.2f * k[i], 2.2f * k[i + 1], argb(0.22f * vis, RED_DARK), argb(0.22f * vis, RED_DARK));
            for (int i = 0; i < n; i++) c.ribbon(Layer.INK, nudge(c, axis[i], -0.08f), nudge(c, axis[i + 1], -0.08f), 1.15f * k[i], 1.15f * k[i + 1], argb(0.9f * vis, RED_INK), argb(0.9f * vis, RED_INK));
            for (int i = 0; i < n; i++) c.ribbon(Layer.INK, axis[i], axis[i + 1], 0.85f * k[i], 0.85f * k[i + 1], argb(0.97f * vis, RED), argb(0.97f * vis, RED));
            for (int s = 0; s < 2; s++) {
                int m = Math.max(4, (int) (reach * 2));
                Vec3[] h = new Vec3[m + 1];
                for (int i = 0; i <= m; i++) {
                    float d = reach * i / m;
                    double ph = d * 2.1 + t * 0.9 + s * Math.PI;
                    float rad = 0.5f * r * w * Math.min(1, d / 1.5f);
                    h[i] = nudge(c, f.scale(d).add(ux.scale(Math.cos(ph) * rad)).add(uy.scale(Math.sin(ph) * rad)), 0.06f);
                }
                line(c, Layer.INK, h, 0.1f, 0.1f, RED_INK, RED_DARK, 0.7f * vis, 0.7f * vis);
            }
            for (int i = 0; i < n; i++) c.ribbon(Layer.HOT, axis[i], axis[i + 1], 0.4f * k[i], 0.4f * k[i + 1], argb(0.8f * vis, RED_HOT), argb(0.8f * vis, RED_HOT));
            if (front < L) redOrb(c, f.scale(front), 0.6f * r, t, seed + 4, 1f);
        }
        // dust shoved out from the path
        for (int i = 0; i < 22; i++) {
            float st = hash(seed, i) * L;
            float la = t - 4 * smooth(st / L) * 0.9f;
            if (la < 0 || la > 9) continue;
            float e = la / 9f;
            double ang = hash(seed, i + 50) * Math.PI * 2;
            Vec3 q = ux.scale(Math.cos(ang)).add(uy.scale(Math.sin(ang)));
            Vec3 base = f.scale(st);
            c.ribbon(Layer.GLOW, base.add(q.scale(r * (0.7f + 2.0f * easeOut(e)))), base.add(q.scale(r * (1.0f + 2.6f * easeOut(e)))),
                    0.06f, 0.0f, argb(0.45f * (1 - e), 0xF0C8CC), argb(0f, RED));
        }
        // muzzle
        if (t < 4) redOrb(c, Vec3.ZERO, 0.55f * r * (1 - t / 4f), t, seed + 2, 1f);
        // the burst where it stops: a swelling red shell, spikes thrown out, held a moment
        float bt = t - 4 * 0.9f;
        if (bt >= 0 && bt < 22) {
            float e = bt / 22f, a = 1 - smooth((bt - 10) / 12f);
            Vec3 E = f.scale(L);
            globe(c, Layer.GLOW, E, r * (1.2f + 2.4f * easeOut3(bt / 6f)), g(RED_DARK, RED, 0.12f * a, 0.55f * a, 1.8f).noise(0.12f).bands(3, 4, 0.4f, 1f), t, seed + 8);
            if (bt < 14) redOrb(c, E, r * 1.1f * (1 - bt / 14f) + 0.1f, t, seed + 9, 1f);
            for (int j = 0; j < 16; j++) {
                Vec3 d = unit(seed * 7 + j);
                if (d.dot(f) > 0.2) d = d.subtract(f.scale(2 * d.dot(f)));
                float len = (1.2f + 3.0f * easeOut(e)) * r * (0.7f + 0.6f * hash(seed, j + 9));
                spike(c, E.add(d.scale(0.4f * r)), E.add(d.scale(len)), 0.16f * (1 - e) + 0.03f, RED_HOT, 0.85f * a, 1f);
            }
        }
    }

    // ================================================================ Hollow Purple

    /** Keyframes of the hollow_purple clip's right hand (tick, right, up, forward), tools/anim/clips.py. */
    private static final float[][] PURPLE_R = {
            {0, 0.40f, 0.86f, 0.00f}, {6, 0.16f, 1.05f, 0.32f}, {14, 0.93f, 1.43f, 0.16f}, {22, 0.92f, 1.46f, 0.18f},
            {28, 0.06f, 1.27f, 0.52f}, {32, 0.12f, 1.30f, 0.36f}, {34, 0.27f, 1.38f, 0.80f}};
    private static final int[] PURPLE_EASE = {3, 2, 3, 1, 3, 0}; // 0 snap/linear, 1 out, 2 out3, 3 in-out

    static Vec3 purpleHand(FxCanvas c, float t, boolean right) {
        float[][] k = PURPLE_R;
        int seg = k.length - 2;
        float u = 1;
        for (int i = 0; i + 1 < k.length; i++) {
            if (t <= k[i + 1][0]) {
                seg = i;
                u = (t - k[i][0]) / (k[i + 1][0] - k[i][0]);
                break;
            }
        }
        u = switch (PURPLE_EASE[seg]) {
            case 1 -> easeOut(u);
            case 2 -> easeOut3(u);
            case 3 -> smooth(u);
            default -> clamp01(u);
        };
        float[] a = k[seg], b = k[seg + 1];
        float rr = Mth.lerp(u, a[1], b[1]), up = Mth.lerp(u, a[2], b[2]), f = Mth.lerp(u, a[3], b[3]);
        if (!right) {
            // the left hand mirrors the right until the flick, then stays near the middle
            if (t > 28) { rr = 0.06f; up = 1.27f; f = 0.52f; }
            rr = -rr;
        }
        return body(c, rr, up, f);
    }

    /**
     * Hollow Purple wind-up, timed to the clip: Blue grows at the left hand as the arms spread (6-14), Red at the right
     * (10-16); they pulse held apart, the hands come together and the two orbit each other (24-28) and collide in a
     * spray of blue and red sparks; the fused imaginary mass swells between the hands until the flick (size = launch
     * tick). The mass stays small (under 0.3 blocks) so the close-up keeps the hands and face in view.
     */
    static void purpleCharge(SpellFx fx, FxCanvas c) {
        float t = c.age;
        float T = Math.max(30, c.size());
        int seed = fx.getId();
        Vec3 lh = purpleHand(c, t, false).add(body(c, -0.08, 0.04, 0.06));
        Vec3 rh = purpleHand(c, t, true).add(body(c, 0.08, 0.04, 0.06));
        float fuse = 28;
        if (t < fuse) {
            float bs = easeOut3((t - 6) / 8f), rs = easeOut3((t - 10) / 6f);
            Vec3 bp = lh, rp = rh;
            if (t > 23) {
                // the two circle each other as the hands close in
                Vec3 mid = lh.add(rh).scale(0.5);
                float k = (t - 23) / (fuse - 23);
                double ang = k * k * Math.PI * 2.2;
                double sep = lh.distanceTo(rh) * 0.5 * (1 - k * k);
                Vec3 ax = flatFwd(c).scale(-1).add(0, 0.6, 0).normalize();
                Vec3 arm = rotate(lh.subtract(mid).normalize(), ax, ang);
                bp = mid.add(arm.scale(sep));
                rp = mid.subtract(arm.scale(sep));
            }
            float pulse = 1 + 0.06f * Mth.sin(t * 0.8f);
            if (bs > 0) blueOrb(c, bp, 0.17f * bs * pulse, t, seed, bs, 1f);
            if (rs > 0) redOrb(c, rp, 0.15f * rs * pulse, t, seed + 5, rs);
            // a thin tension line between them once both are out
            if (bs > 0.5f && rs > 0.5f && t > 14) {
                Vec3[] arc = new Vec3[12];
                for (int i = 0; i < 12; i++) {
                    float u = i / 11f;
                    arc[i] = bp.lerp(rp, u).add(0, 0.05f * Mth.sin(u * Mth.PI * 3 + t * 0.9f), 0);
                }
                line(c, Layer.HOT, arc, 0.02f, 0.02f, BLUE_MID, RED, 0.35f, 0.35f);
            }
        }
        if (t >= fuse - 0.5f) {
            float k = t - fuse;
            Vec3 m = lh.add(rh).scale(0.5);
            float r = 0.1f + 0.17f * easeOut3(Math.max(0, k) / (T - fuse));
            // the collision: blue and red sparks thrown out along crossing lines, a bright pulse in the middle
            if (k < 6) {
                float kk = clamp01(k / 6f);
                for (int j = 0; j < 16; j++) {
                    Vec3 d = unit(seed * 9 + j);
                    float len = 0.25f + 1.1f * easeOut(kk);
                    spike(c, m.add(d.scale(len * 0.45f)), m.add(d.scale(len)), 0.05f * (1 - kk) + 0.01f, j % 2 == 1 ? RED_HOT : SIX, 0.9f * (1 - kk), 0f);
                }
                glint(c, m, 0.9f * (1 - kk) + 0.2f, 0.05f, LAVENDER, 0.8f * (1 - kk), 15 + t * 4);
            }
            purpleMass(c, m, r, t, seed, 1f);
        }
    }

    /**
     * The launched sphere, large and travelling with the shape (stops at len and fades): behind it a dark gash of erased
     * space with violet edges, and blue, red and lavender streaks sheared back off its rim.
     */
    static void purpleSphere(SpellFx fx, FxCanvas c) {
        float t = c.age, R = c.size(), L = c.len(), v = Math.max(0.1f, fx.speed());
        int seed = fx.getId();
        Vec3 f = c.fwd();
        float over = Math.max(0, t * v - L);
        Vec3 at = f.scale(-over);
        float endT = L / v;
        float fade = clamp01((endT + 3 - t) / 3f);
        float r = R * 1.05f * (0.4f + 0.6f * easeOut3(t / 2.5f)) * (0.6f + 0.4f * fade);
        Vec3[] b = basis(f);
        float tl = Math.min(Math.min(t * v, L), 14);
        Vec3[] tail = new Vec3[9];
        for (int k = 0; k <= 8; k++) tail[k] = at.subtract(f.scale(tl * k / 8f));
        line(c, Layer.GLOW, tail, r * 1.5f, r * 0.5f, PURPLE_DEEP, PURPLE_DEEP, 0.35f * fade, 0f);
        line(c, Layer.INK, tail, r * 1.0f, r * 0.3f, PURPLE_INK, PURPLE_INK, 0.75f * fade, 0f);
        for (int i = 0; i < 18; i++) {
            double ang = i * Math.PI * 2 / 18 + hash(seed, i) * 0.4 + t * 0.25;
            Vec3 q = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
            float len = Math.min(tl, (4 + 7 * hash(seed, i + 20)) * (0.7f + 0.3f * Mth.sin(t * 0.9f + i)));
            Vec3[] pts = new Vec3[6];
            for (int k = 0; k <= 5; k++) {
                float u = k / 5f;
                pts[k] = at.add(rotate(q, f, u * 0.6f).scale(r * (0.95f - 0.35f * u))).subtract(f.scale(len * u));
            }
            int col = i % 3 == 0 ? SIX : i % 3 == 1 ? RED_HOT : LAVENDER;
            line(c, Layer.HOT, pts, 0.12f + 0.05f * r, 0f, col, PURPLE, 0.6f * fade, 0f);
        }
        purpleMass(c, at, r, t, seed, fade);
        if (t < 3) globe(c, Layer.HOT, Vec3.ZERO, 1.6f * (0.5f + t / 3f), g(PURPLE, LAVENDER, 0f, 0.6f * (1 - t / 3f), 2f).grid(8, 14).noise(0.1f), t, seed + 3);
    }

    /**
     * What is left behind: the rims of the erased tunnel lit where the cut (radius size round the line) meets the ground
     * on each side, a violet haze down it, and motes drifting up out of the cut for a couple of seconds.
     */
    static void purpleWake(SpellFx fx, FxCanvas c) {
        float t = c.age, R = c.size(), L = c.len(), v = Math.max(0.1f, c.style() / 100f);
        int seed = fx.getId();
        float head = Math.min(L, t * v);
        float tail = clamp01((fx.life() - t) / 14f);
        Vec3 f = c.fwd();
        Vec3 rt = new Vec3(-f.z, 0, f.x);
        rt = rt.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : rt.normalize();
        float step = 2;
        for (float d = 0; d + step <= head; d += step) {
            float a0 = wakeGlow(t, d, v, tail) * 0.18f, a1 = wakeGlow(t, d + step, v, tail) * 0.18f;
            if (a0 + a1 < 0.01f) continue;
            c.ribbon(Layer.GLOW, f.scale(d), f.scale(d + step), R * 1.4f, R * 1.4f, argb(a0, PURPLE_DEEP), argb(a1, PURPLE_DEEP));
        }
        // lit edges, sampled once a block along the cut
        int nE = (int) head + 1;
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            Vec3[] e = new Vec3[nE + 1];
            float[] ea = new float[nE + 1];
            for (int i = 0; i <= nE; i++) {
                float d = Math.min(head, i);
                Vec3 fd = f.scale(d);
                double g = c.onGround(fd.add(rt.scale(sgn * R * 1.12f)), 0f).y;
                double gc = Mth.clamp(g - fd.y, -R * 0.95, R * 0.95);
                double lat = Math.sqrt(R * R - gc * gc);
                Vec3 q = fd.add(rt.scale(sgn * lat));
                e[i] = new Vec3(q.x, fd.y + gc + 0.04, q.z);
                ea[i] = wakeGlow(t, d, v, 1f) * tail * (0.4f + 0.6f * (float) Math.exp(-Math.max(0, t - d / v) / 6f));
            }
            for (int i = 0; i < nE; i++) c.ribbon(Layer.GLOW, e[i], e[i + 1], 0.55f, 0.55f, argb(ea[i] * 0.55f, PURPLE), argb(ea[i + 1] * 0.55f, PURPLE));
            for (int i = 0; i < nE; i++) c.ribbon(Layer.HOT, e[i], e[i + 1], 0.13f, 0.13f, argb(ea[i] * 0.9f, PURPLE_LIGHT), argb(ea[i + 1] * 0.9f, PURPLE_LIGHT));
        }
        // motes drifting up out of the cut
        Vec3[] b = basis(f);
        for (int i = 0; i < 90; i++) {
            float d = hash(seed, i) * L;
            if (d > head) continue;
            float since = t - d / v;
            float a = (float) Math.exp(-since / 22f) * tail * (0.55f + 0.45f * Mth.sin(t * 0.7f + i));
            if (a < 0.02f) continue;
            double ang = hash(seed, i + 70) * Math.PI * 2;
            float rr = (float) Math.sqrt(hash(seed, i + 140)) * R * 0.9f;
            Vec3 p = f.scale(d).add(b[0].scale(Math.cos(ang) * rr)).add(b[1].scale(Math.sin(ang) * rr))
                    .add(0, 0.035f * since, 0).add(rt.scale(0.25f * Mth.sin(since * 0.15f + i)));
            c.billboard(Layer.HOT, p, 0.05f + 0.05f * hash(seed, i + 200), i * 20 + t * 4, argb(0.75f * a, i % 4 == 0 ? LAVENDER : PURPLE_LIGHT));
        }
    }

    /** How lit the wake is at distance d along it: bright as the sphere passes, fading over about two seconds. */
    private static float wakeGlow(float t, float d, float v, float tail) {
        return (float) Math.exp(-Math.max(0, t - d / v) / 40f) * tail;
    }

    // ================================================================ debris

    /** The block itself is drawn by LimitlessClient; here only a faint streak along its path, in the move's colour. */
    static void debrisTrail(SpellFx fx, FxCanvas c) {
        int mode = DebrisPath.mode(fx);
        int col = switch (mode) {
            case DebrisPath.ORBIT, DebrisPath.COLUMN -> SIX;
            case DebrisPath.FLING -> RED;
            default -> PURPLE_LIGHT;
        };
        float t = c.age;
        Vec3 spawn = fx.getPosition(c.partial);
        Vec3 p0 = DebrisPath.offset(fx, spawn, Math.max(0, t - 3));
        Vec3 p1 = DebrisPath.offset(fx, spawn, t);
        float a = 0.35f * clamp01(t / 3f) * clamp01((fx.life() - t) / 6f);
        if (p0.distanceToSqr(p1) > 0.01) c.ribbon(Layer.GLOW, p0, p1, 0.0f, 0.08f, argb(0f, col), argb(a, col));
        if (mode >= DebrisPath.FLING) {
            // dissolving: specks peel off as it shrinks
            float life = Math.max(1, fx.life());
            float k = clamp01((t - life * 0.5f) / (life * 0.5f));
            for (int i = 0; i < 4 && k > 0; i++) {
                Vec3 d = unit(fx.getId() * 5 + i + (int) t);
                c.billboard(Layer.HOT, p1.add(d.scale(0.2f + 0.4f * k)), 0.04f, 0, argb(0.6f * (1 - k), mode == DebrisPath.FLING ? RED_HOT : LAVENDER));
            }
        }
    }
}
