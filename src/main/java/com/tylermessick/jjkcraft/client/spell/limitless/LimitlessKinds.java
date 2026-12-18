package com.tylermessick.jjkcraft.client.spell.limitless;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;
import static com.tylermessick.jjkcraft.client.spell.limitless.LmDraw.*;

/**
 * Limitless technique: client-only drawing (SpellKinds.register calls), run in client setup.
 * Every shape is authored: it has one centre or one path (the hands, the beam, the well's axis), its own timing, and the
 * technique palette. Nothing is scattered at random: seeded streaks follow spirals, cones and great circles.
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

    /** On switch-on: the shell's grid of latitude and longitude lines shows in one band sweeping up, then is gone. */
    static void infinityOn(SpellFx fx, FxCanvas c) {
        float stop = c.size();
        float rh = 0.32f + stop, rv = 0.92f + stop;
        Vec3 ctr = new Vec3(0, 0.92, 0);
        Vec3 rel = c.cam.subtract(ctr);
        double inside = (rel.x * rel.x + rel.z * rel.z) / (rh * rh) + rel.y * rel.y / (rv * rv);
        if (inside < 1.3) return; // never draw it around the camera
        float p = clamp01(c.age / fx.life());
        float band = -95 + 190 * easeOut(p);
        float fade = clamp01((fx.life() - c.age) / 4f);
        int merid = 12, par = 9, seg = 18;
        for (int m = 0; m < merid; m++) {
            double lon = m * Math.PI * 2 / merid + c.age * 0.02;
            Vec3[] pts = new Vec3[seg + 1];
            float[] al = new float[seg + 1];
            for (int k = 0; k <= seg; k++) {
                double lat = -Math.PI / 2 + Math.PI * k / seg;
                pts[k] = ctr.add(Math.cos(lat) * Math.cos(lon) * rh, Math.sin(lat) * rv, Math.cos(lat) * Math.sin(lon) * rh);
                float dl = (float) Math.toDegrees(lat) - band;
                al[k] = 0.16f * fade * (float) Math.exp(-dl * dl / (2 * 18 * 18));
            }
            for (int k = 0; k < seg; k++) if (al[k] + al[k + 1] > 0.01f)
                c.ribbon(Layer.GLOW, pts[k], pts[k + 1], 0.02f, 0.02f, argb(al[k], SIX), argb(al[k + 1], SIX));
        }
        for (int q = 1; q < par; q++) {
            double lat = -Math.PI / 2 + Math.PI * q / par;
            float dl = (float) Math.toDegrees(lat) - band;
            float al = 0.18f * fade * (float) Math.exp(-dl * dl / (2 * 14 * 14));
            if (al < 0.01f) continue;
            Vec3 prev = null;
            for (int k = 0; k <= 32; k++) {
                double lon = k * Math.PI * 2 / 32;
                Vec3 pnt = ctr.add(Math.cos(lat) * Math.cos(lon) * rh, Math.sin(lat) * rv, Math.cos(lat) * Math.sin(lon) * rh);
                if (prev != null) c.ribbon(Layer.GLOW, prev, pnt, 0.02f, argb(al, k % 2 == 0 ? SIX : BLUE_MID));
                prev = pnt;
            }
        }
    }

    // ================================================================ Blue

    /** Blink: space pinches shut where the caster stood, a folded seam runs to where they reappear. */
    static void blueFold(SpellFx fx, FxCanvas c) {
        float t = c.age;
        Vec3 tgt = fx.target();
        Vec3 end = tgt == null ? c.fwd().scale(8) : tgt.subtract(c.world);
        Vec3 d = end.lengthSqr() < 1e-4 ? c.fwd() : end.normalize();
        Vec3[] b = basis(d);
        int seed = fx.getId();
        // pinch at the start: streaks wind inward on the plane across the path
        if (t < 8) {
            float k = clamp01(t / 6f);
            float fade = 1 - clamp01((t - 5) / 3f);
            float R = 1.5f * (1 - easeIn(k)) + 0.05f;
            for (int i = 0; i < 14; i++) {
                double th = i * Math.PI * 2 / 14 + t * 0.45 + hash(seed, i) * 0.3;
                Vec3[] pts = new Vec3[6];
                for (int j = 0; j < 6; j++) {
                    double a = th - j * 0.16;
                    double r = R * (1 + j * 0.14);
                    pts[j] = b[0].scale(Math.cos(a) * r).add(b[1].scale(Math.sin(a) * r)).add(d.scale(-j * 0.05));
                }
                line(c, Layer.GLOW, pts, 0.03f, 0.09f, SIX, BLUE, 0.8f * fade, 0f);
            }
            if (!camInside(c, Vec3.ZERO, 1.0))
                singularity(c, Vec3.ZERO, 0.32f * (1 - k) + 0.02f, BLUE_INK, BLUE, SIX, fade, t, seed);
        }
        // the seam: a thin compressed line with two strands wound round it, gone in half a second
        if (t < 11) {
            float a = 1 - clamp01(t / 10f);
            int n = 20;
            Vec3[] core = new Vec3[n + 1];
            for (int k = 0; k <= n; k++) core[k] = end.scale(k / (float) n);
            line(c, Layer.HOT, core, 0.06f * a, 0.03f * a, SIX, SIX, 0.6f * a, 0.35f * a);
            for (int s = 0; s < 2; s++) {
                Vec3[] h = new Vec3[n + 1];
                for (int k = 0; k <= n; k++) {
                    float u = k / (float) n;
                    double ph = u * 9 + s * Math.PI + t * 0.6;
                    float rad = 0.28f * Mth.sin(u * Mth.PI) * a;
                    h[k] = core[k].add(b[0].scale(Math.cos(ph) * rad)).add(b[1].scale(Math.sin(ph) * rad));
                }
                line(c, Layer.GLOW, h, 0.05f, 0.05f, BLUE, BLUE_MID, 0.55f * a, 0.55f * a);
            }
        }
        // the release where they reappear (skipped in their own first-person view)
        if (t > 1 && t < 11 && !camInside(c, end, 1.3)) {
            float k = (t - 1) / 10f;
            float r = 0.3f * Mth.sin(k * Mth.PI);
            singularity(c, end, r, BLUE_INK, BLUE, SIX, 1 - k * 0.5f, t, seed + 1);
            for (int i = 0; i < 10; i++) {
                double th = i * Math.PI * 2 / 10 - t * 0.3;
                float r0 = 0.25f + 1.2f * easeOut(k), r1 = r0 + 0.5f * (1 - k);
                Vec3 u = b[0].scale(Math.cos(th)).add(b[1].scale(Math.sin(th)));
                c.ribbon(Layer.GLOW, end.add(u.scale(r0)), end.add(u.scale(r1)), 0.06f * (1 - k), 0.0f, argb(0.7f * (1 - k), SIX), argb(0f, BLUE));
            }
        }
    }

    /**
     * Blue's core: a dense singularity with an accretion of streaks winding inward on a tilted disc (a few on their own
     * planes), dust drawn straight in, and faint bent-light arcs. Grows in over 6 ticks, implodes over the last 6.
     * size = scale, len = the field radius.
     */
    static void blueCore(SpellFx fx, FxCanvas c) {
        float t = c.age, life = Math.max(1, fx.life());
        float grow = easeOut3(t / 6f);
        float end = clamp01((life - t) / 6f);
        float s = c.size() * grow * (0.15f + 0.85f * end);
        float reach = c.len() / 5f;
        int seed = fx.getId();
        if (s <= 0.01f) return;
        blueSwirl(c, Vec3.ZERO, s, reach, t, seed, 22, end, 1f);
        singularity(c, Vec3.ZERO, 0.34f * s, BLUE_INK, BLUE, SIX, 1f, t, seed);
        if (t > life - 3) disk(c, Layer.HOT, Vec3.ZERO, 0.6f * (life - t) / 3f, argb(0.5f, SIX), 16);
    }

    /** Inward-winding accretion streaks, dust and bent-light arcs around a Blue centre. */
    static void blueSwirl(FxCanvas c, Vec3 at, float s, float reach, float t, int seed, int n, float alpha, float speed) {
        Vec3 fw = flatFwd(c);
        Vec3 tilt = new Vec3(0, 1, 0).scale(Math.cos(Math.toRadians(62))).add(fw.scale(-Math.sin(Math.toRadians(62))));
        Vec3 disc = rotate(tilt, new Vec3(0, 1, 0), t * 0.02);
        for (int i = 0; i < n; i++) {
            Vec3 nrm = hash(seed, i * 3) < 0.68f ? disc : unit(seed * 17 + i);
            Vec3[] b = basis(nrm);
            float h0 = hash(seed, i), h1 = hash(seed, i + 100);
            float p = frac(h0 + t * speed / 26f);
            int k = 7;
            Vec3[] pts = new Vec3[k];
            for (int j = 0; j < k; j++) {
                float pj = Math.max(0, p - j * 0.02f);
                float r = Mth.lerp(easeIn(pj), 2.6f, 0.36f) * s * reach;
                double th = h1 * Math.PI * 2 + 3.4 * pj + 1.6 * pj * pj;
                pts[j] = at.add(b[0].scale(Math.cos(th) * r)).add(b[1].scale(Math.sin(th) * r));
            }
            float a = (float) Math.pow(Mth.sin(p * Mth.PI), 0.7) * 0.85f * alpha;
            int head = Pal.lerp(BLUE, SIX, p);
            line(c, Layer.GLOW, pts, 0.03f + 0.07f * (1 - p) * s, 0.01f, head, BLUE_DEEP, a, 0f);
            if (p > 0.55f) line(c, Layer.HOT, new Vec3[]{pts[0], pts[1], pts[2]}, 0.025f * s, 0.005f, SIX, BLUE, a * 0.8f, 0f);
        }
        // dust drawn straight in
        for (int i = 0; i < 26; i++) {
            float p = frac(hash(seed, i + 300) + t * speed / 18f);
            Vec3 dir = unit(seed * 5 + i);
            float r = Mth.lerp(p * p, 3.2f, 0.3f) * s * reach;
            Vec3 q = at.add(dir.scale(r));
            Vec3 q2 = at.add(dir.scale(r + 0.12f * s + 0.25f * p * s));
            c.ribbon(Layer.HOT, q, q2, 0.03f, 0.0f, argb(0.55f * Mth.sin(p * Mth.PI) * alpha, SIX), argb(0f, BLUE));
        }
        // light bending round it: three short arcs in the view plane
        Vec3[] v = view(c, at);
        for (int i = 0; i < 3; i++) {
            double a0 = i * 2.1 + t * 0.05;
            float r = (0.62f + 0.12f * i) * s;
            Vec3[] arc = new Vec3[8];
            for (int j = 0; j < 8; j++) {
                double a = a0 + j * 0.16;
                arc[j] = at.add(v[0].scale(Math.cos(a) * r)).add(v[1].scale(Math.sin(a) * r));
            }
            line(c, Layer.GLOW, arc, 0.012f * s + 0.01f, 0.012f * s + 0.01f, BLUE_MID, SIX, 0f, 0.35f * alpha);
        }
    }

    // ================================================================ Maximum Blue

    /**
     * Maximum Blue, drawn from the well's ground point: the core rises to {@code len}; a funnel of streaks winds up from
     * the ground (each starts on the real surface) into it; dashed pull lines run inward along the terrain; a faint
     * twisting column shows the churn. The last 12 ticks speed everything up and crush it into the core.
     */
    static void maximumBlue(SpellFx fx, FxCanvas c) {
        float t = c.age, life = Math.max(1, fx.life());
        float R = c.size(), lift = c.len();
        int seed = fx.getId();
        float rise = easeOut3(t / 10f);
        float end = clamp01((life - t) / 12f);
        float speed = 1 + (1 - end) * 1.5f;
        Vec3 core = new Vec3(0, lift * rise, 0);
        float in = clamp01(t / 4f);

        // ground pull lines, dashed, flowing inward and hugging the terrain
        for (int i = 0; i < 18; i++) {
            double ang = i * Math.PI * 2 / 18 + hash(seed, i) * 0.2;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            for (int j = 0; j < 3; j++) {
                float q = frac(hash(seed, i * 7 + j) + j / 3f + t * speed / 22f);
                float d0 = Mth.lerp(q, R, 0.9f), d1 = d0 + 0.7f * (1 - q * 0.6f);
                Vec3 a = c.onGround(dir.scale(d0), 0.06f), b = c.onGround(dir.scale(d1), 0.06f);
                float al = 0.42f * Mth.sin(q * Mth.PI) * in * end;
                c.ribbon(Layer.GLOW, a, b, 0.07f, 0.03f, argb(al, SIX), argb(al * 0.3f, BLUE));
            }
        }
        // the funnel
        int n = 34;
        for (int i = 0; i < n; i++) {
            float h0 = hash(seed, i + 50), h1 = hash(seed, i + 90);
            float p = frac(h0 + t * speed / 30f);
            float r0 = R * (0.7f + 0.3f * hash(seed, i + 130));
            int k = 8;
            Vec3[] pts = new Vec3[k];
            for (int j = 0; j < k; j++) {
                float pj = Math.max(0, p - j * 0.022f);
                float r = Mth.lerp(easeIn(pj), r0, 0.5f + 0.3f * rise);
                double th = h1 * Math.PI * 2 + 5.0 * pj + t * 0.05;
                Vec3 flat = new Vec3(Math.cos(th) * r, 0, Math.sin(th) * r);
                float gy = c.groundDy(flat) + 0.1f;
                float y = Mth.lerp((float) Math.pow(pj, 1.3), gy, (float) core.y);
                pts[j] = new Vec3(flat.x, y, flat.z);
            }
            float a = Mth.sin(p * Mth.PI) * 0.8f * in;
            int head = Pal.lerp(BLUE_DEEP, SIX, p);
            line(c, Layer.GLOW, pts, 0.05f + 0.12f * (1 - p), 0.02f, head, BLUE_DEEP, a, 0f);
            if (p > 0.6f) line(c, Layer.HOT, new Vec3[]{pts[0], pts[1], pts[2]}, 0.04f, 0.01f, SIX, BLUE, a * 0.7f, 0f);
        }
        // the churning column
        for (int i = 0; i < 5; i++) {
            Vec3[] col = new Vec3[10];
            for (int j = 0; j < 10; j++) {
                float y = (float) (core.y + 1.4f) * j / 9f;
                double th = i * Math.PI * 2 / 5 + y * 0.7 - t * 0.14 * speed;
                float r = (1.7f + 0.3f * Mth.sin(y * 1.3f + t * 0.1f + i)) * (0.4f + 0.6f * end);
                col[j] = new Vec3(Math.cos(th) * r, y, Math.sin(th) * r);
            }
            line(c, Layer.GLOW, col, 0.45f, 0.25f, BLUE_DEEP, BLUE_MID, 0.10f * in, 0.03f * in);
        }
        // the core
        float cs = (0.9f + 0.15f * Mth.sin(t * 0.5f)) * (0.2f + 0.8f * end) * easeOut3(t / 6f);
        blueSwirl(c, core, cs, 1.1f, t, seed + 7, 18, end, speed);
        singularity(c, core, 0.6f * cs, BLUE_INK, BLUE, SIX, 1f, t, seed);
        if (t > life - 4) disk(c, Layer.HOT, core, 1.2f * (life - t) / 4f, argb(0.55f, SIX), 20);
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

    /** A crimson repulsion orb: hot core, shells, spikes pushing out, motes driven away. */
    static void redOrb(FxCanvas c, Vec3 at, float r, float t, int seed, float alpha) {
        if (r <= 0.005f) return;
        disk(c, Layer.GLOW, at, r * 3.4f, argb(0.14f * alpha, RED_DARK), 18);
        disk(c, Layer.GLOW, at, r * 2.0f, argb(0.32f * alpha, RED), 18);
        disk(c, Layer.GLOW, at, r * 1.3f, argb(0.6f * alpha, RED), 18);
        disk(c, Layer.HOT, at, r * 0.55f, argb(0.8f * alpha, 0xFF6A78), 16);
        Vec3 ax = unit(seed + 3);
        for (int i = 0; i < 12; i++) {
            Vec3 d = rotate(unit(seed * 11 + i), ax, t * 0.15);
            float len = r * (1.5f + hash(seed, i) * 1.1f) * (0.6f + 0.4f * Mth.sin(t * 0.9f + i * 1.7f));
            c.ribbon(Layer.HOT, at.add(d.scale(r * 0.85f)), at.add(d.scale(r * 0.85f + len)), 0.035f + r * 0.08f, 0f,
                    argb(0.75f * alpha, RED_HOT), argb(0f, RED));
        }
        for (int i = 0; i < 14; i++) {
            float p = frac(hash(seed, i + 40) + t / 10f);
            Vec3 d = unit(seed * 3 + i + 77);
            Vec3 q = at.add(d.scale(r + p * (0.5f + 3 * r)));
            c.ribbon(Layer.HOT, q, q.add(d.scale(0.08f + 0.1f * p)), 0.025f, 0f, argb(0.7f * (1 - p) * alpha, RED_HOT), argb(0f, RED));
        }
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
        float r = (0.05f + 0.2f * grow) * pulse;
        if (released && t > chargeT) r *= 1 - clamp01((t - chargeT) / 3f) * 0.5f;
        redOrb(c, hand, r, t, fx.getId(), clamp01(t / 2f));
        // the anticipation glint as the charge tops out
        float g = clamp01(1 - Math.abs(t - (chargeT - 1)) / 4f);
        glint(c, hand, 0.25f + 0.7f * g, 0.035f, RED_HOT, 0.8f * g, 20 + t * 3);
    }

    /**
     * Red fired: a crimson lance from the fingertips (len blocks along the aim), two dark strands twisting round it,
     * conical pressure waves flaring back along the path as the front passes, dust shoved outward, and a burst of
     * repulsion spikes where it stops. size = radius.
     */
    static void redBeam(SpellFx fx, FxCanvas c) {
        float t = c.age, L = Math.max(1, c.len()), r = c.size();
        int seed = fx.getId();
        Vec3 f = c.fwd(), ux = c.right(), uy = c.up();
        float vis = 1 - smooth((t - 4) / 9f);
        float w = (t < 1.5f ? Mth.lerp(t / 1.5f, 1.6f, 1f) : 1f) * (1 - 0.6f * smooth((t - 3) / 9f));
        float front = L * smooth(t / 4f) + 0.01f;
        float reach = Math.min(L, front * 1.3f + 1);
        if (vis > 0.01f) {
            int n = Math.max(2, (int) (reach / 1.5f));
            Vec3[] axis = new Vec3[n + 1];
            for (int i = 0; i <= n; i++) axis[i] = f.scale(reach * i / n);
            for (int i = 0; i < n; i++) {
                float d0 = reach * i / n, d1 = reach * (i + 1) / n;
                float k0 = Math.min(1, d0 / 1.2f + 0.15f), k1 = Math.min(1, d1 / 1.2f + 0.15f);
                c.ribbon(Layer.GLOW, axis[i], axis[i + 1], 1.5f * r * w * k0, 1.5f * r * w * k1, argb(0.30f * vis, RED_DARK), argb(0.30f * vis, RED_DARK));
                c.ribbon(Layer.GLOW, axis[i], axis[i + 1], 0.75f * r * w * k0, 0.75f * r * w * k1, argb(0.65f * vis, RED), argb(0.65f * vis, RED));
                c.ribbon(Layer.HOT, axis[i], axis[i + 1], 0.24f * r * w * k0, 0.24f * r * w * k1, argb(0.85f * vis, RED_HOT), argb(0.85f * vis, RED_HOT));
            }
            for (int s = 0; s < 2; s++) {
                int m = Math.max(4, (int) (reach * 2));
                Vec3[] h = new Vec3[m + 1];
                for (int i = 0; i <= m; i++) {
                    float d = reach * i / m;
                    double ph = d * 2.1 + t * 0.9 + s * Math.PI;
                    float rad = 0.55f * r * w * Math.min(1, d / 1.5f);
                    h[i] = f.scale(d).add(ux.scale(Math.cos(ph) * rad)).add(uy.scale(Math.sin(ph) * rad));
                }
                line(c, Layer.GLOW, h, 0.09f, 0.09f, RED_DARK, RED, 0.55f * vis, 0.55f * vis);
            }
        }
        // pressure cones, one every 3 blocks, flaring back toward the caster as the front passes
        for (float st = 2; st <= L; st += 3) {
            float la = t - 4 * smooth(st / L) * 0.9f;
            if (la < 0 || la > 7) continue;
            float e = la / 7f;
            Vec3 ctr = f.scale(st);
            int spokes = 10;
            float a = (float) Math.pow(1 - e, 1.5) * 0.7f;
            for (int j = 0; j < spokes; j++) {
                double ang = j * Math.PI * 2 / spokes + st * 0.3;
                Vec3 q = ux.scale(Math.cos(ang)).add(uy.scale(Math.sin(ang)));
                Vec3 p0 = ctr.add(q.scale(0.4f * r));
                Vec3 p1 = ctr.subtract(f.scale((0.8f + 1.6f * e) * r)).add(q.scale((0.7f + 1.9f * e) * r));
                c.ribbon(Layer.GLOW, p0, p1, 0.12f * (1 - e) + 0.03f, 0.01f, argb(a, RED), argb(0f, RED_DARK));
            }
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
        // muzzle flash and the burst where it stops
        if (t < 3) disk(c, Layer.HOT, Vec3.ZERO, r * 0.7f * (1 - t / 3f), argb(0.7f, RED_HOT), 14);
        float bt = t - 4 * 0.9f;
        if (bt >= 0 && bt < 9) {
            float e = bt / 9f;
            Vec3 E = f.scale(L);
            if (bt < 3) disk(c, Layer.HOT, E, 1.6f * r * (1 - bt / 3f), argb(0.7f, RED_HOT), 18);
            disk(c, Layer.GLOW, E, 2.6f * r * (0.6f + 0.4f * e), argb(0.3f * (1 - e), RED), 18);
            for (int j = 0; j < 18; j++) {
                Vec3 d = unit(seed * 7 + j);
                if (d.dot(f) > 0.2) d = d.subtract(f.scale(2 * d.dot(f)));
                float len = (1.0f + 2.6f * easeOut(e)) * r * (0.7f + 0.6f * hash(seed, j + 9));
                c.ribbon(Layer.HOT, E.add(d.scale(0.3f * r)), E.add(d.scale(len)), 0.14f * (1 - e) + 0.02f, 0f,
                        argb(0.8f * (1 - e), RED_HOT), argb(0f, RED));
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
     * (10-16); they pulse held apart, the hands come together and the two orbit each other (24-28) and collide; the
     * fused imaginary mass swells between the hands, crackling with both colours, until the flick (size = launch tick).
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
            if (bs > 0) {
                float r = 0.2f * bs * pulse;
                blueSwirl(c, bp, r * 1.6f, 0.5f, t, seed, 12, bs, 1.6f);
                singularity(c, bp, r, BLUE_INK, BLUE, SIX, bs, t, seed);
            }
            if (rs > 0) redOrb(c, rp, 0.17f * rs * pulse, t, seed + 5, rs);
            // a thin tension line between them once both are out
            if (bs > 0.5f && rs > 0.5f && t > 14) {
                Vec3[] arc = new Vec3[12];
                for (int i = 0; i < 12; i++) {
                    float u = i / 11f;
                    arc[i] = bp.lerp(rp, u).add(0, 0.05f * Mth.sin(u * Mth.PI * 3 + t * 0.9f), 0);
                }
                line(c, Layer.GLOW, arc, 0.02f, 0.02f, BLUE_MID, RED, 0.25f, 0.25f);
            }
        }
        // fusion: flash, then the purple mass between the hands
        if (t >= fuse - 0.5f) {
            float k = t - fuse;
            Vec3 m = lh.add(rh).scale(0.5);
            if (k < 4) {
                float kk = clamp01(k / 4f);
                disk(c, Layer.HOT, m, 0.9f * (1 - kk) + 0.05f, argb(0.75f * (1 - kk), LAVENDER), 20);
                for (int j = 0; j < 16; j++) {
                    Vec3 d = unit(seed * 9 + j);
                    float len = 0.2f + 1.3f * easeOut(kk);
                    c.ribbon(Layer.HOT, m.add(d.scale(len * 0.6f)), m.add(d.scale(len)), 0.05f * (1 - kk), 0f,
                            argb(0.8f * (1 - kk), j % 2 == 0 ? SIX : RED_HOT), argb(0f, PURPLE));
                }
            }
            float r = 0.18f + 0.55f * easeOut3(Math.max(0, k) / (T - fuse));
            purpleMass(c, m, r, t, seed, 1f);
        }
    }

    /**
     * The imaginary mass: violet body with a dark torn outline, a hot core, white noise churning inside, and arcs of
     * blue and red swirling over its surface.
     */
    static void purpleMass(FxCanvas c, Vec3 at, float r, float t, int seed, float alpha) {
        if (r <= 0.01f || alpha <= 0.01f) return;
        disk(c, Layer.GLOW, at, r * 1.28f, argb(0.22f * alpha, PURPLE_DEEP), 28);
        disk(c, Layer.GLOW, at, r, argb(0.58f * alpha, PURPLE), 28);
        disk(c, Layer.GLOW, at, r * 0.72f, argb(0.42f * alpha, PURPLE_LIGHT), 24);
        disk(c, Layer.HOT, at, r * 0.36f, argb(0.35f * alpha, 0xC9A8FF), 18);
        rim(c, Layer.INK, at, r * 0.97f, r * 1.06f, argb(0.55f * alpha, PURPLE_INK), 36, 0.05f, t * 1.5f, seed);
        rim(c, Layer.HOT, at, r * 0.9f, r * 0.97f, argb(0.4f * alpha, PURPLE_LIGHT), 36, 0.04f, t * 2f, seed + 3);
        // white noise inside: re-seeded every tick
        int tick = (int) t;
        int specks = Math.min(80, 20 + (int) (r * 22));
        for (int i = 0; i < specks; i++) {
            Vec3 d = unit(tick * 977 + i * 31 + seed);
            float rr = (float) Math.cbrt(hash(tick * 31 + i, seed)) * r * 0.88f;
            float sz = (0.015f + 0.03f * hash(i, tick)) * Math.max(0.6f, r);
            c.billboard(Layer.HOT, at.add(d.scale(rr)), sz, i * 37, argb(0.6f * hash(i + 7, tick) * alpha, 0xF2EEFF));
        }
        // blue and red arcs swirling over the surface
        for (int i = 0; i < 6; i++) {
            Vec3 n = unit(seed * 13 + i);
            Vec3[] b = basis(n);
            double a0 = t * (0.45f + 0.1f * i) * (i % 2 == 0 ? 1 : -1) + i;
            Vec3[] arc = new Vec3[9];
            for (int j = 0; j < 9; j++) {
                double a = a0 + j * 0.2;
                float rr = r * (1.04f + 0.04f * Mth.sin(j * 1.3f + t));
                arc[j] = at.add(b[0].scale(Math.cos(a) * rr)).add(b[1].scale(Math.sin(a) * rr));
            }
            int col = i % 2 == 0 ? BLUE_MID : RED;
            line(c, Layer.GLOW, arc, 0.03f + 0.05f * r, 0.01f, col, col, 0.6f * alpha, 0f);
        }
    }

    /** The launched sphere: travels with the shape, stops at len and fades; a short wake of streaks peels off its rim. */
    static void purpleSphere(SpellFx fx, FxCanvas c) {
        float t = c.age, R = c.size(), L = c.len(), v = Math.max(0.1f, fx.speed());
        int seed = fx.getId();
        float over = Math.max(0, t * v - L);
        Vec3 at = c.fwd().scale(-over);
        float endT = L / v;
        float fade = clamp01((endT + 3 - t) / 3f);
        float grow = 0.35f + 0.65f * easeOut3(t / 2.5f);
        float r = R * grow * (0.6f + 0.4f * fade);
        purpleMass(c, at, r, t, seed, fade);
        Vec3 f = c.fwd();
        Vec3[] b = basis(f);
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2 / 10 + t * 0.3;
            Vec3 q = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
            Vec3 p0 = at.add(q.scale(r * 0.95f));
            Vec3 p1 = p0.subtract(f.scale(2.5f + 2 * hash(seed, i))).add(q.scale(0.4f));
            c.ribbon(Layer.GLOW, p0, p1, 0.16f * fade, 0f, argb(0.45f * fade, PURPLE_LIGHT), argb(0f, PURPLE));
        }
        if (t < 3) disk(c, Layer.HOT, Vec3.ZERO, 1.4f * (1 - t / 3f), argb(0.6f, LAVENDER), 20);
    }

    /** What is left behind: a violet haze down the erased tunnel, fading from the start, with specks settling. */
    static void purpleWake(SpellFx fx, FxCanvas c) {
        float t = c.age, R = c.size(), L = c.len(), v = Math.max(0.1f, c.style() / 100f);
        int seed = fx.getId();
        float head = Math.min(L, t * v);
        float tail = clamp01((fx.life() - t) / 12f);
        Vec3 f = c.fwd();
        float step = 2;
        for (float d = 0; d + step <= head; d += step) {
            float a0 = (float) Math.exp(-(t - d / v) / 12f) * 0.22f * tail;
            float a1 = (float) Math.exp(-(t - (d + step) / v) / 12f) * 0.22f * tail;
            if (a0 + a1 < 0.01f) continue;
            c.ribbon(Layer.GLOW, f.scale(d), f.scale(d + step), R * 1.7f, R * 1.7f, argb(a0 * 0.6f, PURPLE_DEEP), argb(a1 * 0.6f, PURPLE_DEEP));
            c.ribbon(Layer.GLOW, f.scale(d), f.scale(d + step), R * 0.8f, R * 0.8f, argb(a0, PURPLE), argb(a1, PURPLE));
        }
        Vec3[] b = basis(f);
        for (int i = 0; i < 50; i++) {
            float d = hash(seed, i) * L;
            if (d > head) continue;
            float since = t - d / v;
            float a = (float) Math.exp(-since / 16f) * tail * (0.5f + 0.5f * Mth.sin(t * 0.7f + i));
            if (a < 0.02f) continue;
            double ang = hash(seed, i + 70) * Math.PI * 2;
            float rr = (float) Math.sqrt(hash(seed, i + 140)) * R * 0.85f;
            Vec3 p = f.scale(d).add(b[0].scale(Math.cos(ang) * rr)).add(b[1].scale(Math.sin(ang) * rr)).add(0, -0.03f * since, 0);
            c.billboard(Layer.HOT, p, 0.05f, i * 20, argb(0.6f * a, LAVENDER));
        }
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
