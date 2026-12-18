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
        // a dark inky rim so the orb reads against bright sky as well as ground
        globe(c, Layer.GLOW, at, r * 1.05f, g(BLUE_INK, BLUE_INK, 0f, 0.92f * alpha, 4.5f).noise(0.03f).axis(ax, t * 0.2f), t, seed + 1);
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
        globe(c, Layer.GLOW, at, r * 1.07f, g(PURPLE_INK, PURPLE_INK, 0f, 0.9f * alpha, 4.5f).noise(0.07f).grid(16, 30).axis(ax, t * 0.15f), t * 1.4f, seed);
        globe(c, Layer.GLOW, at, r, g(PURPLE, PURPLE_DEEP, 0.9f * alpha, 0.95f * alpha, 1.4f).bands(3, 5, 0.4f, 1.1f).noise(0.06f).grid(16, 30).axis(ax, t * 0.3f), t * 1.4f, seed + 1);
        globe(c, Layer.HOT, at, r * 0.96f, g(PURPLE_MID, PURPLE_LIGHT, 0f, 0.45f * alpha, 2.5f).bands(4, -3, 0.6f, -1.3f).noise(0.06f).grid(16, 30).axis(ax, -t * 0.2f), t * 1.4f, seed + 1);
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
            line(c, Layer.HOT, pts, 0.012f + 0.04f * r, 0.012f + 0.04f * r, red ? RED : BLUE_MID, red ? RED_HOT : SIX, 0f, 0.7f * alpha);
        }
        // white noise inside: fine short hairline flecks (not squares), re-seeded every tick, drifting with the churn
        int tick = (int) t;
        int specks = Math.min(90, 24 + (int) (r * 22));
        float sk = Math.max(0.6f, r);
        for (int i = 0; i < specks; i++) {
            Vec3 d = unit(tick * 977 + i * 31 + seed);
            float rr = (float) Math.cbrt(hash(tick * 31 + i, seed)) * r * 0.85f;
            Vec3 p = at.add(d.scale(rr));
            Vec3 tan = ax.cross(d);
            if (tan.lengthSqr() < 1e-4) tan = unit(i + 5);
            tan = tan.normalize().scale((0.02f + 0.04f * hash(i, tick)) * sk);
            c.ribbon(Layer.HOT, p.subtract(tan), p.add(tan), (0.004f + 0.005f * hash(i + 3, tick)) * sk, 0f,
                    argb(0.7f * hash(i + 7, tick) * alpha, 0xF2EEFF), argb(0f, LAVENDER));
        }
        // crackling arcs on the near surface: thin, many-jointed, re-seeded every 2 ticks
        int slot = (int) (t / 2);
        Vec3 vc = toCam(c, at);
        for (int i = 0; i < 6; i++) {
            Vec3 d = unit(slot * 131 + i * 7 + seed);
            if (d.dot(vc) < 0.1) d = d.subtract(vc.scale(2 * d.dot(vc) - 0.2)).normalize();
            Vec3[] bd = basis(d);
            Vec3 tan = bd[hash(slot, i) < 0.5f ? 0 : 1];
            Vec3[] pts = new Vec3[10];
            for (int j = 0; j < 10; j++) {
                Vec3 q = d.add(tan.scale((j - 4.5) * 0.09)).add(bd[1].scale((hash(slot * 7 + i, j) - 0.5) * 0.08)).normalize();
                pts[j] = at.add(q.scale(r * (1.02f + 0.05f * hash(slot + i, j))));
            }
            float al = (0.5f + 0.5f * hash(slot, i + 3)) * alpha;
            line(c, Layer.GLOW, pts, 0.025f + 0.03f * r, 0.025f + 0.03f * r, PURPLE_INK, PURPLE_INK, 0.55f * al, 0.55f * al);
            line(c, Layer.HOT, pts, 0.008f + 0.012f * r, 0.004f, i % 2 == 1 ? SIX : LAVENDER, LAVENDER, 0.9f * al, 0.5f * al);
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

    /**
     * Blue's pull at range: a lens of bent space round the core (only its dark rim and winding bands show) and five spiral
     * arms streaming inward, each in its own tilted plane (a 3D funnel, not a disc); widths grow with the camera's
     * distance ({@code far} 0..1) so the pull still reads from 15 blocks without crowding a close view.
     */
    static void blueVortex(FxCanvas c, Vec3 at, float s, float t, int seed, float far, float alpha) {
        if (alpha <= 0.01f) return;
        Vec3 ax = rotate(unit(seed * 3 + 1).add(0, 1.6, 0).normalize(), UP, t * 0.03);
        float wk = 1 + 2.4f * far;
        globe(c, Layer.GLOW, at, 2.1f * s, g(BLUE_INK, BLUE_DEEP, 0f, 0.45f * alpha, 3.2f).bands(4, 6, 0.55f, -1.2f).noise(0.06f).grid(12, 22).axis(ax, t * 0.3f), t, seed + 20);
        int arms = 5, m = 18;
        for (int i = 0; i < arms; i++) {
            Vec3 n = rotate(ax, unit(seed * 5 + i + 70), (hash(seed, i + 90) - 0.5f) * 1.3f);
            Vec3[] b = basis(n);
            Vec3[] pts = new Vec3[m + 1];
            float[] al = new float[m + 1];
            for (int j = 0; j <= m; j++) {
                float u = j / (float) m, rad = Mth.lerp((float) Math.pow(u, 1.3), 3.6f * s, 0.55f * s);
                double th = i * Math.PI * 2 / arms + u * 4.6 + t * 0.35;
                pts[j] = at.add(b[0].scale(Math.cos(th) * rad)).add(b[1].scale(Math.sin(th) * rad));
                al[j] = alpha * Mth.sin(Mth.PI * Math.min(1, u * 1.15f)) * (0.55f + 0.45f * Mth.sin(u * 9 - t * 0.9f + i));
            }
            for (int j = 0; j < m; j++) {
                float w0 = Mth.lerp(j / (float) m, 0.11f, 0.04f) * wk, w1 = Mth.lerp((j + 1) / (float) m, 0.11f, 0.04f) * wk;
                c.ribbon(Layer.GLOW, pts[j], pts[j + 1], w0, w1, argb(0.5f * al[j], BLUE_INK), argb(0.5f * al[j + 1], BLUE_INK));
            }
            for (int j = 0; j < m; j++) {
                float w0 = Mth.lerp(j / (float) m, 0.05f, 0.015f) * wk, w1 = Mth.lerp((j + 1) / (float) m, 0.05f, 0.015f) * wk;
                c.ribbon(Layer.HOT, pts[j], pts[j + 1], w0, w1, argb(0.75f * al[j], Pal.lerp(BLUE, SIX, j / (float) m)),
                        argb(0.75f * al[j + 1], Pal.lerp(BLUE, SIX, (j + 1) / (float) m)));
            }
        }
    }

    /**
     * Blue's pull point: the lens and spiral arms, a soft glow that carries at range, and a Blue orb with its inward
     * swirl (bigger the further the camera is); grows in over 6 ticks, implodes over the last 6. size = scale.
     */
    static void blueCore(SpellFx fx, FxCanvas c) {
        float t = c.age, life = Math.max(1, fx.life());
        float grow = easeOut3(t / 6f), end = clamp01((life - t) / 6f);
        float s = c.size() * grow * (0.15f + 0.85f * end);
        if (s <= 0.01f) return;
        float far = clamp01(((float) c.cam.length() - 5) / 10f);
        blueVortex(c, Vec3.ZERO, c.size() * grow * (0.4f + 0.6f * end), t, fx.getId(), far, grow * end);
        float ro = 0.65f * s * (1 + 0.8f * far);
        if (far > 0) globe(c, Layer.HOT, Vec3.ZERO, ro * 1.9f, g(BLUE, BLUE_DEEP, 0.3f * far, 0f, 0.8f).grid(8, 14), t, fx.getId() + 30);
        blueOrb(c, Vec3.ZERO, ro, t, fx.getId(), 1f, 1f);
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

    /** The compressed crimson core: a dark torn outline, an opaque crimson body with turbulent bands, a hot heart, a bright pinpoint. */
    static void redCore(FxCanvas c, Vec3 at, float r, float t, int seed, float alpha) {
        if (r <= 0.01f || alpha <= 0.01f) return;
        Vec3 ax = rotate(unit(seed + 5), UP, t * 0.3);
        globe(c, Layer.GLOW, at, r * 1.18f, g(RED_INK, RED_INK, 0f, 0.95f * alpha, 4f).noise(0.12f).grid(10, 18).axis(ax, t * 0.4f), t * 2, seed);
        globe(c, Layer.INK, at, r, g(RED, RED_DARK, 0.97f * alpha, 0.95f * alpha, 1.2f).bands(4, 5, 0.35f, 2.2f).noise(0.1f).grid(10, 18).axis(ax, t * 0.6f), t * 2, seed + 1);
        globe(c, Layer.HOT, at, r * 0.72f, g(RED_HOT, RED, 0.85f * alpha, 0f, 0.9f).grid(7, 12), t, seed + 2);
        globe(c, Layer.HOT, at, r * 0.3f, g(0xFFE6EA, RED_HOT, 0.8f * alpha, 0.2f * alpha, 1f).grid(6, 10), t, seed + 3);
    }

    /**
     * Bold tapered tongues of blast on a cone round {@code f} (radius at s: rad(s)), wide and hot at {@code s0},
     * tapering to a dark tip toward {@code s1}; a dark outline under each so they read against sky and ground; a slight
     * twist and flutter, evenly spaced round the axis (never scattered).
     */
    static void blastTongues(FxCanvas c, Vec3 base, Vec3 f, int n, float s0, float s1, java.util.function.DoubleUnaryOperator rad,
                             float t, int seed, float alpha, float w, boolean hot) {
        Vec3[] b = basis(f);
        for (int i = 0; i < n; i++) {
            double a0 = (i + 0.5) / n * Math.PI * 2 + (hash(seed, i) - 0.5) * 0.5;
            float q = 0.62f + 0.38f * hash(seed, i + 40), lenK = 0.6f + 0.4f * hash(seed, i + 80);
            float e1 = Mth.lerp(lenK, s0, s1);
            int m = 7;
            Vec3[] pts = new Vec3[m + 1];
            for (int j = 0; j <= m; j++) {
                float u = j / (float) m, s = Mth.lerp(u, s0, e1);
                double tw = a0 + s * 0.22 * (i % 2 == 1 ? 1 : -1) + Math.sin(s * 2.3 + t * 1.7 + i) * 0.08;
                double rr = rad.applyAsDouble(s) * q * (1 + 0.1 * Math.sin(s * 3.3 - t * 2.3 + i * 1.3));
                pts[j] = base.add(f.scale(s)).add(b[0].scale(Math.cos(tw) * rr)).add(b[1].scale(Math.sin(tw) * rr));
            }
            float a = alpha * (0.7f + 0.3f * hash(seed, i + 120)), ww = w * (0.7f + 0.6f * hash(seed, i + 160));
            line(c, Layer.GLOW, pts, ww * 1.9f, 0f, RED_INK, RED_INK, 0.7f * a, 0.1f * a);
            line(c, Layer.INK, pts, ww * 1.2f, 0f, RED, RED_DARK, 0.9f * a, 0.2f * a);
            line(c, Layer.HOT, pts, ww * 0.5f, 0f, hot ? RED_HOT : RED, RED, 0.9f * a, 0f);
        }
    }

    /**
     * Red fired: a repulsive blast, not a solid beam. A short thick cone of crimson tongues and pressure shells bursts out
     * of the fingertips; a compressed crimson core tears down the line under a bow shock with tongues peeling off it;
     * pressure shells flare back along the wake; and where it first hits ({@code target}: the first body or solid block,
     * so the burst reads from outside any hole it blasts) a white-hot flash, a crimson fireball with a dark torn rim, a
     * shock sphere racing out, outlined streaks and embers thrown back and sideways, and smoke rolling off, about 1.5 s.
     * size = radius, len = how far it blasted.
     */
    static void redBeam(SpellFx fx, FxCanvas c) {
        float t = c.age, L = Math.max(1, c.len()), r = c.size();
        int seed = fx.getId();
        Vec3 f = c.fwd(), ux = c.right(), uy = c.up();
        Vec3 tg = fx.target();
        float H = tg == null ? L : Mth.clamp((float) tg.subtract(c.world).dot(f), 0.8f, L);
        float tHit = 1 + 2.4f * H / 30f, front = H * easeOut(t / tHit);
        // 1. the blast out of the fingertips, gone in 7 ticks
        float mz = 1 - smooth((t - 2) / 5f);
        if (mz > 0.01f) {
            float e = easeOut(t / 4f), cl = (1.2f + 2.4f * e) * r, cr = (0.35f + 0.9f * e) * r;
            Vec3 back = f.scale(-1);
            coneShell(c, Vec3.ZERO, back, cl, cr, 0.7f * mz, t, seed);
            coneShell(c, Vec3.ZERO, back, cl * 0.7f, cr * 0.75f, 0.5f * mz, t, seed + 2);
            blastTongues(c, Vec3.ZERO, f, 9, 0.15f, cl * 1.05f, s -> cr * Math.pow(Math.min(1, s / cl), 0.7), t, seed, mz, 0.3f, true);
            if (t < 3) redCore(c, Vec3.ZERO, 0.5f * r * (1 - t / 3f) + 0.05f, t, seed + 2, 1f);
        }
        // 2. the compressed core tearing down the line, a bow shock flaring back off it, tongues peeling off the shock
        if (t < tHit + 0.5f) {
            Vec3 at = f.scale(front);
            float rc = 0.42f * r;
            coneShell(c, at.add(f.scale(rc * 0.5f)), f, 2.8f * r, 1.05f * r, 0.75f, t, seed + 4);
            blastTongues(c, at.add(f.scale(rc * 0.2f)), f.scale(-1), 8, 0f, Math.min(front, 3.2f * r), s -> rc * 0.95 + s * 0.3, t, seed + 7, 1f, 0.22f, true);
            redCore(c, at, rc, t, seed + 4, 1f);
            glint(c, at, 1.2f * r, 0.08f, RED_HOT, 0.7f, 30 + t * 20);
        }
        // 3. the wake: pressure shells flaring back as the core passes, dark strands, dust shoved out
        for (float st = 1.6f; st < H - 0.5f; st += 2.4f) {
            float la = t - tHit * Mth.sqrt(st / H);
            if (la < 0 || la > 8) continue;
            float e = la / 8f;
            coneShell(c, f.scale(st + 0.4f), f, (1.0f + 1.8f * easeOut(e)) * r, (0.6f + 1.7f * easeOut(e)) * r, 0.5f * (float) Math.pow(1 - e, 1.4), t, st);
        }
        float wk = 1 - smooth((t - tHit) / 8f);
        if (wk > 0.01f) {
            float reach = Math.min(front, H);
            for (int s = 0; s < 3; s++) {
                int m = Math.max(4, (int) (reach * 2.5f));
                Vec3[] h = new Vec3[m + 1];
                for (int i = 0; i <= m; i++) {
                    float d = reach * i / m;
                    double ph = d * 1.7 + t * 1.3 + s * 2.1;
                    float rad = (0.25f + 0.35f * Math.min(1, d / 2)) * r * (1 + 0.4f * (1 - wk));
                    h[i] = f.scale(d).add(ux.scale(Math.cos(ph) * rad)).add(uy.scale(Math.sin(ph) * rad));
                }
                line(c, Layer.GLOW, h, 0.05f, 0.16f, RED_DARK, RED_INK, 0f, 0.55f * wk);
                line(c, Layer.HOT, h, 0.02f, 0.05f, RED, RED_HOT, 0f, 0.5f * wk);
            }
        }
        for (int i = 0; i < 18; i++) {
            float st = hash(seed, i) * H, la = t - tHit * Mth.sqrt(st / H);
            if (la < 0 || la > 9) continue;
            float e = la / 9f;
            double ang = hash(seed, i + 50) * Math.PI * 2;
            Vec3 q = ux.scale(Math.cos(ang)).add(uy.scale(Math.sin(ang)));
            Vec3 base = f.scale(st);
            c.ribbon(Layer.GLOW, base.add(q.scale(r * (0.6f + 2.0f * easeOut(e)))), base.add(q.scale(r * (1.0f + 2.6f * easeOut(e)))),
                    0.07f, 0f, argb(0.5f * (1 - e), 0xF0C8CC), argb(0f, RED));
        }
        // 4. the impact where it first hits, drawn short of the surface so it is never hidden in the hole it blasts
        float tb = t - tHit;
        if (tb >= 0 && tb < 40) redImpact(c, f.scale(Math.max(0.3f, H - 0.45f)), f, r, H, tb, seed, c.style() == 1);
    }

    /** Directions spread evenly (a golden-angle spiral) over the cap round {@code f} out to polar angle acos(cmin). */
    static Vec3 capDir(Vec3[] b, Vec3 f, int i, int n, float cmin, double spin) {
        double ct = 1 - (1 - cmin) * (i + 0.5) / n, st = Math.sqrt(Math.max(0, 1 - ct * ct)), ph = i * 2.39996 + spin;
        return f.scale(ct).add(b[0].scale(Math.cos(ph) * st)).add(b[1].scale(Math.sin(ph) * st));
    }

    /**
     * The shock front: a torn shell opening round {@code n} out to polar angle {@code thMax}, fading toward the lip, lit
     * at its limb, with cracks left open, bright ribs radiating over its outer part (never converging on the pole, so it
     * never reads as a cage or a ball), and a broken hot lip. {@code w} thickens the strokes for far viewers.
     */
    static void shockShell(FxCanvas c, Vec3 E, Vec3 n, float R, float alpha, float tb, int seed, float thMax, float w) {
        if (R <= 0.05f || alpha <= 0.01f) return;
        Vec3[] b = basis(n);
        Vec3 vc = toCam(c, E);
        int rings = 9, seg = 30;
        Vec3[][] P = new Vec3[rings + 1][seg + 1], D = new Vec3[rings + 1][seg + 1];
        for (int i = 0; i <= rings; i++) {
            double th = thMax * i / (double) rings;
            for (int j = 0; j <= seg; j++) {
                double ph = j * Math.PI * 2 / seg + seed * 0.37;
                Vec3 d = n.scale(Math.cos(th)).add(b[0].scale(Math.cos(ph) * Math.sin(th))).add(b[1].scale(Math.sin(ph) * Math.sin(th)));
                double rr = R * (1 + 0.1 * Math.sin(ph * 5 + th * 3 + seed) + 0.05 * Math.sin(ph * 11 - tb * 0.9));
                D[i][j] = d;
                P[i][j] = E.add(d.scale(rr));
            }
        }
        for (int i = 0; i < rings; i++) {
            for (int j = 0; j < seg; j++) {
                if (hash(seed + 7, i * 31 + j) < 0.24f) continue; // torn open
                Vec3 dc = D[i][j].add(D[i + 1][j]).add(D[i][j + 1]).add(D[i + 1][j + 1]).normalize();
                float rim = 1 - (float) Math.abs(dc.dot(vc)), u = (i + 0.5f) / rings, lip = 1 - smooth((u - 0.55f) / 0.45f);
                float a = alpha * (0.03f + 0.72f * (float) Math.pow(rim, 3)) * lip;
                if (a > 0.004f) c.quad(Layer.GLOW, P[i][j], P[i][j + 1], P[i + 1][j + 1], P[i + 1][j], argb(a, Pal.lerp(RED, RED_DARK, u * 0.8f)));
            }
        }
        for (int j = 0; j < seg; j++) { // ribs: streaks over the outer shell, alternate ones shorter
            if (hash(seed, j + 11) < 0.35f) continue;
            int i0 = j % 2 == 1 ? 4 : 3, i1 = rings - (j % 3 == 0 ? 2 : 1);
            Vec3[] pts = new Vec3[i1 - i0 + 1];
            for (int i = i0; i <= i1; i++) pts[i - i0] = P[i][j];
            line(c, Layer.HOT, pts, 0f, 0.06f * w, RED, RED_HOT, 0f, 0.7f * alpha);
        }
        for (int j = 0; j < seg; j++) { // the lip: broken hot arcs
            if (hash(seed, j + 60) < 0.4f) continue;
            c.ribbon(Layer.HOT, P[rings - 2][j], P[rings - 2][j + 1], 0.05f * w, argb(0.55f * alpha, RED));
        }
    }

    /** How far the ground wave reaches toward unit {@code u}: short back toward the caster ({@code -ff}), long ahead. */
    private static float reachAt(Vec3 u, Vec3 ff, float k) {
        float tc = (float) u.dot(ff);
        return k * (tc < 0 ? Math.max(0.18f, 1 + tc * 0.85f) : 1 + 0.3f * tc);
    }

    /**
     * Red's impact: a violent outward blast, not a ball. A compact crimson core flashes and collapses in four ticks with
     * a star of thin flare rays; the shock front (a torn ribbed shell, two trailing shells inside it) races out away from
     * the caster; outlined streaks radiate out; a dust wave rolls out along the terrain (short toward the caster) with
     * grit skimming ahead of it (the flung clods are lm_debris SKID) and a scorched patch left; embers drift and a little
     * dark smoke rises. Against a body the blast carries on forward; against a block face ({@code wall}) it splashes back
     * off the face and out along it. Nothing comes back further than about 0.45 of the way to the caster, so it never
     * covers the caster's view; in the caster's own first-person view it is thinner still. Seen from far away the strokes
     * thicken so it still reads at 20 blocks. tools/preview/m2-limitless.html draws the same shape.
     */
    static void redImpact(FxCanvas c, Vec3 E, Vec3 f, float r, float H, float tb, int seed, boolean wall) {
        float cap = Math.max(0.7f, 0.45f * H);
        Vec3[] b = basis(f);
        float kd = Mth.clamp((float) c.cam.distanceTo(E) / 9f, 1f, 2.4f);
        float self = c.cam.length() < 1.6 ? 0.55f : 1f;
        Vec3 ff = new Vec3(f.x, 0, f.z);
        ff = ff.lengthSqr() < 1e-4 ? c.right() : ff.normalize();
        Vec3 G = c.onGround(E, 0);
        float hE = (float) (E.y - G.y);
        boolean grounded = hE > 0.02f && hE < 3.6f;
        // A. the core flash: compact, intensely bright, gone in four ticks; a dark rim so it reads against the sky
        if (tb < 5) {
            float k = tb < 1 ? easeOut(tb) : 1 - smooth((tb - 1) / 3.5f), rc = Math.min(cap * 0.45f, r * (0.15f + 0.3f * k));
            globe(c, Layer.INK, E, rc * 1.3f, g(RED_INK, RED_INK, 0f, 0.85f * k, 4f).noise(0.2f).grid(8, 14), tb, seed + 21);
            globe(c, Layer.HOT, E, rc * 1.15f, g(RED, RED_DARK, 0.7f * k, 0.2f * k, 1f).noise(0.15f).grid(8, 14), tb, seed + 22);
            globe(c, Layer.HOT, E, rc * 0.55f, g(0xFFE6EA, RED_HOT, 0.85f * k, 0.4f * k, 1f).grid(6, 10), tb, seed + 23);
            Vec3[] vb = view(c, E);
            for (int i = 0; i < 6; i++) { // the flare: a star of thin rays, unequal lengths, fixed angles
                double ang = (i / 6.0 + 0.04 * hash(seed, i + 300)) * Math.PI * 2 + 0.3;
                Vec3 d = vb[0].scale(Math.cos(ang)).add(vb[1].scale(Math.sin(ang)));
                float len = Math.min(cap * 1.3f, r * (0.8f + 1.6f * k) * (i % 2 == 1 ? 0.55f : 1f)) * Mth.sqrt(kd);
                c.ribbon(Layer.HOT, E, E.add(d.scale(len)), (0.07f * k + 0.01f) * kd, 0f, argb(0.8f * k, RED_HOT), argb(0f, RED));
            }
        }
        // B. the shock front and two trailing shells inside it (the internal structure); against a body it is pushed
        // out ahead of the hit, against a face it is a shallower splash cup back off it
        if (tb < 12) {
            Vec3 n = wall ? f.scale(-1) : f;
            float thMax = wall ? 1.45f : 2.06f, grow = easeOut3(tb / 7f);
            float R = wall ? Math.min(cap, r * (0.35f + 2.0f * grow)) : r * (0.35f + 2.6f * grow);
            Vec3 C = wall ? E : E.add(f.scale(R * 0.3f));
            float al = (1 - smooth((tb - 3) / 8f)) * clamp01(tb / 0.6f) * self;
            if (!camInside(c, C, R * 1.3f)) {
                shockShell(c, C, n, R, 0.85f * al, tb, seed + 31, thMax, kd);
                shockShell(c, C, n, R * 0.78f, 0.4f * al, tb, seed + 32, thMax, kd);
                shockShell(c, C, n, R * 0.56f, 0.22f * al * (1 - smooth(tb / 6f)), tb, seed + 33, thMax, kd);
            }
        }
        // C. streaks: outlined spikes radiating out (forward and to the sides, or out along the struck face), never back
        // at the caster; against the ground they turn and skim it
        if (tb < 13) {
            int n = 30;
            float e = clamp01(tb / 13f), go = easeOut3(tb / 7f), fa = 0.9f * (1 - smooth((tb - 4) / 9f));
            for (int i = 0; i < n; i++) {
                Vec3 d = wall ? capDir(b, f.scale(-1), i, n, -0.3f, seed * 0.13) : capDir(b, f, i, n, -0.2f, seed * 0.13);
                if (wall && d.dot(f) < -0.35) d = d.add(f.scale(-d.dot(f) - 0.35)).normalize(); // splash flattened onto the face
                if (grounded && d.y < -0.25) d = new Vec3(d.x, -0.04, d.z).normalize();
                float sp = 0.65f + 0.7f * hash(seed, i + 500), len0 = (1.6f + 2.2f * hash(seed, i + 540)) * r;
                Vec3 head = E.add(d.scale(r * 0.25f + len0 * go * sp)), tail = E.add(d.scale(r * 0.2f + len0 * go * sp * 0.4f));
                spike(c, head, tail, (0.13f * (1 - e) + 0.025f) * (0.7f + 0.5f * hash(seed, i + 560)) * kd, i % 4 != 0 ? RED_HOT : 0xFFD8DC, fa, 1f);
            }
        }
        // D. the ground: a dust wave rolls out along the terrain, lit crimson at its foot early on, grit skims out ahead
        // of it, a scorched patch is left
        if (grounded) {
            float g0 = smooth(tb / 1.5f);
            float Rg = r * (0.5f + 3.4f * easeOut3(tb / 14f)) * Math.max(0.5f, 1 - hE * 0.12f);
            int N = 40;
            Vec3[] front = new Vec3[N + 1], foot = new Vec3[N + 1];
            for (int i = 0; i <= N; i++) {
                double a = i * Math.PI * 2 / N;
                Vec3 u = new Vec3(Math.cos(a), 0, Math.sin(a));
                float rr = Math.min(reachAt(u, ff, Rg), u.dot(ff) < 0 ? cap : 99f) * (1 + 0.07f * Mth.sin((float) a * 7 + seed));
                front[i] = c.onGround(G.add(u.scale(rr)).add(0, 2, 0), 0.04f);
                foot[i] = c.onGround(G.add(u.scale(rr * 0.8f)).add(0, 2, 0), 0.04f);
            }
            float wa = g0 * (1 - smooth((tb - 6) / 16f)) * self, hgt = (0.3f + 0.25f * wa) * r;
            int warmDust = Pal.lerp(0x8A3030, 0x5A443C, clamp01(tb / 8f));
            for (int i = 0; i < N; i++) { // the wave front: a curling wall of dust, warm and low in front, grey and higher behind
                Vec3 lo0 = front[i].add(0, hgt * 0.45f, 0), lo1 = front[i + 1].add(0, hgt * 0.45f, 0);
                Vec3 hi0 = foot[i].add(0, hgt, 0), hi1 = foot[i + 1].add(0, hgt, 0);
                c.quad(Layer.GLOW, front[i], front[i + 1], lo1, lo0, argb(0.34f * wa, warmDust));
                c.quad(Layer.GLOW, lo0, lo1, hi1, hi0, argb(0.2f * wa, 0x4A3E38));
            }
            for (int row = 0; row < 2; row++) { // dust puffs rolling out on the wave, evenly round it, a second row curling behind
                int M = row == 0 ? 18 : 12;
                for (int i = 0; i < M; i++) {
                    double a = (i + 0.5 * row + 0.3 * hash(seed, i + row * 50)) * Math.PI * 2 / M;
                    Vec3 u = new Vec3(Math.cos(a), 0, Math.sin(a));
                    float k = row == 0 ? 0.92f : 0.62f, lateT = tb - 1 - row * 2;
                    if (lateT < 0) continue;
                    float rr = Math.min(reachAt(u, ff, Rg * k), u.dot(ff) < 0 ? cap : 99f);
                    float pr = r * (0.2f + 0.32f * easeOut(lateT / 12f)) * (0.75f + 0.5f * hash(seed, i + 90 + row * 40)) * (0.6f + 0.4f * reachAt(u, ff, 1f) / 1.3f);
                    float pa = 0.5f * self * clamp01(lateT / 2f) * (1 - smooth((lateT - 8) / 18f)) * (row == 0 ? 1f : 0.8f);
                    Vec3 p = c.onGround(G.add(u.scale(rr)).add(0, 2, 0), pr * (0.55f + 0.25f * row));
                    float warm = clamp01(1 - lateT / 10f);
                    globe(c, Layer.GLOW, p, pr, g(Pal.lerp(0x4A3C36, 0x8A3A3A, warm * 0.6f), Pal.lerp(0x2A2220, 0x5A1A1C, warm * 0.5f), pa, pa * 0.7f, 1.4f)
                            .noise(0.25f).grid(5, 9).axis(unit(seed + i), tb * 0.06f), tb * 0.5f, seed + 60 + i + row * 30);
                }
            }
            for (int i = 0; i < 16; i++) { // grit skimming out along the ground: dark specks with short hot tails, hopping
                double a = (i + 0.4 * hash(seed, i + 700)) * Math.PI * 2 / 16;
                Vec3 u = new Vec3(Math.cos(a), 0, Math.sin(a));
                float k = clamp01((tb - 0.5f) / 16f);
                if (k <= 0) continue;
                float rr = Math.min(reachAt(u, ff, Rg * (0.6f + 0.7f * hash(seed, i + 720))), u.dot(ff) < 0 ? cap : 99f) * (0.4f + 0.8f * easeOut(k));
                float hop = Math.abs(Mth.sin(k * Mth.PI * 2.2f + i)) * 0.35f * (1 - k);
                Vec3 p = c.onGround(G.add(u.scale(rr)).add(0, 2, 0), 0.08f + hop), tl = p.subtract(u.scale(0.35f + 0.4f * (1 - k)));
                c.ribbon(Layer.INK, tl, p, 0f, 0.09f * kd, argb(0f, 0x1A1210), argb(0.85f * (1 - k * k), 0x1A1210));
                c.ribbon(Layer.HOT, tl, p, 0f, 0.04f * kd, argb(0f, RED), argb(0.6f * (1 - k), RED_HOT));
            }
            float sc = smooth(tb / 3f) * (1 - smooth((tb - 24) / 14f)); // the scorched patch, darker toward the middle
            for (int q = 0; q < 4; q++) c.ring(Layer.INK, G, (0.2f + q * 0.22f) * r * 1.2f, 0.26f * r, 24, argb(0.42f * sc * (1 - q * 0.2f), RED_INK), true);
        }
        // E. embers drifting out and up, flickering, and a little dark smoke rising off the blast
        for (int i = 0; i < 18; i++) {
            float t0 = 2 + 4 * hash(seed, i + 800), k = clamp01((tb - t0) / 26f);
            if (k <= 0 || k >= 1) continue;
            Vec3 d = capDir(b, f, i, 18, -0.1f, seed * 0.29 + 1);
            Vec3 p = E.add(d.scale(r * (0.5f + 2.0f * easeOut(k)) * (0.7f + 0.5f * hash(seed, i + 820)))).add(0, 0.9f * r * k, 0);
            float fl = 0.6f + 0.4f * Mth.sin(tb * 1.7f + i * 2.3f);
            c.ribbon(Layer.HOT, p, p.subtract(d.scale(0.12)).add(0, -0.08, 0), 0.05f, 0f, argb(0.85f * (1 - k) * fl, RED_HOT), argb(0f, RED));
        }
        if (tb > 4) for (int k = 0; k < 4; k++) {
            Vec3 d = capDir(b, f, k, 4, 0.2f, seed);
            float ks = smooth((tb - 4) / 14f), sr = r * (0.3f + 0.35f * ks) * (0.8f + 0.4f * hash(seed, k + 3));
            float sa = 0.26f * ks * (1 - smooth((tb - 14) / 18f));
            globe(c, Layer.GLOW, E.add(d.scale(cap * 0.5f * (0.5f + 0.5f * ks))).add(0, 1.2f * r * ks, 0), sr,
                    g(0x2A1214, 0x120809, sa, sa * 0.7f, 1.5f).noise(0.22f).grid(6, 10).axis(unit(seed + k), tb * 0.05f), tb * 0.6f, seed + 40 + k);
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
            // the mass settles into the cupped palms, below the fingertips and a little ahead, so the close-up keeps the face
            float cup = smooth(k / 4f);
            Vec3 m = lh.add(rh).scale(0.5).add(body(c, 0, -0.16f * cup, 0.16f * cup));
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
            case DebrisPath.SKID -> 0x5A3A34;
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
                c.billboard(Layer.HOT, p1.add(d.scale(0.2f + 0.4f * k)), 0.04f, 0, argb(0.6f * (1 - k), mode == DebrisPath.FLING || mode == DebrisPath.SKID ? RED_HOT : LAVENDER));
            }
        }
    }
}
