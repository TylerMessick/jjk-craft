package com.tylermessick.jjkcraft.client.spell.limitless;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Drawing primitives shared by the Limitless shapes: camera-facing discs and rims (round, unlike a billboard square),
 * tapered polylines, seeded hashes, easing, and the caster's body frame for shapes that ride the hands.
 * Palette (Design tab): Blue #2E6BFF, Red #FF2E3F, Purple #8A3BFF, Six Eyes #A8E6FF. HOT colours are capped by FxCanvas.
 */
final class LmDraw {
    private LmDraw() {}

    static final int BLUE_INK = 0x030716, BLUE_DEEP = 0x0B1E5C, BLUE = 0x2E6BFF, BLUE_MID = 0x5E8CFF, SIX = 0xA8E6FF;
    static final int RED_INK = 0x160004, RED_DARK = 0x7A0010, RED = 0xFF2E3F, RED_HOT = 0xFFB0B8;
    static final int PURPLE_INK = 0x0E0318, PURPLE_DEEP = 0x3A0F8F, PURPLE = 0x8A3BFF, PURPLE_LIGHT = 0xB98AFF, LAVENDER = 0xE6DAFF;

    // ---------------------------------------------------------------- numbers

    /** Seeded hash in [0, 1). */
    static float hash(int n) {
        n = (n << 13) ^ n;
        n = n * (n * n * 15731 + 789221) + 1376312589;
        return (n & 0x7fffffff) / (float) 0x80000000L;
    }

    static float hash(int a, int b) {
        return hash(a * 73856093 ^ b * 19349663);
    }

    static float clamp01(float t) { return Mth.clamp(t, 0f, 1f); }
    static float smooth(float t) { t = clamp01(t); return t * t * (3 - 2 * t); }
    static float easeOut(float t) { t = clamp01(t); return 1 - (1 - t) * (1 - t); }
    static float easeOut3(float t) { t = clamp01(t); float u = 1 - t; return 1 - u * u * u; }
    static float easeIn(float t) { t = clamp01(t); return t * t; }
    static float frac(float x) { return x - Mth.floor(x); }

    /** A seeded unit vector. */
    static Vec3 unit(int seed) {
        float z = hash(seed, 1) * 2 - 1, a = hash(seed, 2) * Mth.TWO_PI;
        float r = Mth.sqrt(Math.max(0, 1 - z * z));
        return new Vec3(r * Mth.cos(a), z, r * Mth.sin(a));
    }

    /** Two unit vectors spanning the plane normal to {@code n}. */
    static Vec3[] basis(Vec3 n) {
        Vec3 a = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = a.cross(n).normalize();
        Vec3 v = n.cross(u).normalize();
        return new Vec3[]{u, v};
    }

    /** Rotates v about unit axis k by angle a (Rodrigues). */
    static Vec3 rotate(Vec3 v, Vec3 k, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        return v.scale(c).add(k.cross(v).scale(s)).add(k.scale(k.dot(v) * (1 - c)));
    }

    // ---------------------------------------------------------------- frames

    /** Flat forward of the shape's yaw (a caster's facing for shapes that follow it). */
    static Vec3 flatFwd(FxCanvas c) {
        double y = Math.toRadians(c.fx.aimYaw());
        return new Vec3(Math.sin(y), 0, Math.cos(y));
    }

    /** The caster's body frame: {@code r} to the character's right, {@code up} above the feet, {@code f} forward. */
    static Vec3 body(FxCanvas c, double r, double up, double f) {
        Vec3 fw = flatFwd(c);
        Vec3 rt = new Vec3(-fw.z, 0, fw.x);
        return rt.scale(r).add(0, up, 0).add(fw.scale(f));
    }

    /** Camera-facing basis at a point: {left, up, toward camera}. */
    static Vec3[] view(FxCanvas c, Vec3 at) {
        Vec3 v = c.cam.subtract(at);
        if (v.lengthSqr() < 1e-6) v = new Vec3(0, 0, 1);
        v = v.normalize();
        Vec3 up = Math.abs(v.y) > 0.98 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 l = up.cross(v).normalize();
        Vec3 u = v.cross(l).normalize();
        return new Vec3[]{l, u, v};
    }

    /** True when the camera is within {@code r} of a point (skip shapes that would fill a first-person view). */
    static boolean camInside(FxCanvas c, Vec3 at, double r) {
        return c.cam.distanceToSqr(at) < r * r;
    }

    // ---------------------------------------------------------------- primitives

    /** A filled camera-facing disc (a real circle, as a fan of quads). */
    static void disk(FxCanvas c, Layer l, Vec3 at, float r, int argb, int seg) {
        if (r <= 0.002f) return;
        Vec3[] b = view(c, at);
        Vec3 prev = null;
        for (int i = 0; i <= seg; i++) {
            double a = i * Math.PI * 2 / seg;
            Vec3 p = at.add(b[0].scale(Math.cos(a) * r)).add(b[1].scale(Math.sin(a) * r));
            if (prev != null) c.quad(l, at, prev, p, at, argb);
            prev = p;
        }
    }

    /** A camera-facing rim from r0 to r1 whose outer edge wobbles with {@code noise} (0 = round). */
    static void rim(FxCanvas c, Layer l, Vec3 at, float r0, float r1, int argb, int seg, float noise, float time, int seed) {
        if (r1 <= 0.002f) return;
        Vec3[] b = view(c, at);
        Vec3 pi = null, po = null;
        for (int i = 0; i <= seg; i++) {
            double a = i * Math.PI * 2 / seg;
            int k = i % seg;
            float n = noise <= 0 ? 0 : (Mth.sin(k * 1.7f + time * 0.9f + seed) * 0.5f + Mth.sin(k * 3.3f - time * 1.3f + seed * 2) * 0.5f) * noise;
            Vec3 dir = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
            Vec3 in = at.add(dir.scale(r0)), out = at.add(dir.scale(r1 * (1 + n)));
            if (pi != null) c.quad(l, pi, po, out, in, argb);
            pi = in;
            po = out;
        }
    }

    /** A tapering polyline: width and colour run from the first point to the last. */
    static void line(FxCanvas c, Layer l, Vec3[] pts, float w0, float w1, int rgb0, int rgb1, float a0, float a1) {
        int n = pts.length;
        if (n < 2) return;
        for (int i = 0; i + 1 < n; i++) {
            float t0 = i / (float) (n - 1), t1 = (i + 1) / (float) (n - 1);
            c.ribbon(l, pts[i], pts[i + 1], Mth.lerp(t0, w0, w1), Mth.lerp(t1, w0, w1),
                    argb(Mth.lerp(t0, a0, a1), com.tylermessick.jjkcraft.client.spell.Pal.lerp(rgb0, rgb1, t0)),
                    argb(Mth.lerp(t1, a0, a1), com.tylermessick.jjkcraft.client.spell.Pal.lerp(rgb0, rgb1, t1)));
        }
    }

    /** A four-point glint (two crossed tapered strokes). */
    static void glint(FxCanvas c, Vec3 at, float len, float width, int rgb, float alpha, float rollDeg) {
        if (alpha <= 0.01f || len <= 0.01f) return;
        Vec3[] b = view(c, at);
        for (int k = 0; k < 2; k++) {
            double a = Math.toRadians(rollDeg + k * 90);
            Vec3 d = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
            float l = k == 0 ? len : len * 0.6f;
            c.ribbon(Layer.HOT, at, at.add(d.scale(l)), width, 0f, argb(alpha, rgb), argb(0f, rgb));
            c.ribbon(Layer.HOT, at, at.subtract(d.scale(l)), width, 0f, argb(alpha, rgb), argb(0f, rgb));
        }
    }

    /**
     * A singularity: soft palette glow, an ink-dark core and a thin hot rim that flickers (the edge of an event
     * horizon). {@code r} is the core radius.
     */
    static void singularity(FxCanvas c, Vec3 at, float r, int ink, int glow, int rim, float alpha, float time, int seed) {
        if (r <= 0.005f || alpha <= 0.01f) return;
        disk(c, Layer.GLOW, at, r * 3.0f, argb(alpha * 0.10f, glow), 20);
        disk(c, Layer.GLOW, at, r * 1.9f, argb(alpha * 0.22f, glow), 20);
        disk(c, Layer.GLOW, at, r * 1.32f, argb(alpha * 0.42f, glow), 20);
        rim(c, Layer.HOT, at, r * 0.96f, r * 1.13f, argb(alpha * 0.75f, rim), 28, 0.07f, time, seed);
        disk(c, Layer.INK, at, r, argb(alpha * 0.95f, ink), 20);
    }
}
