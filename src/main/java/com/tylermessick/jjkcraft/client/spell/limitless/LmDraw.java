package com.tylermessick.jjkcraft.client.spell.limitless;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Drawing primitives shared by the Limitless shapes: shaded sphere meshes ({@link #globe}), great-circle orbit ribbons,
 * outlined spikes, tapered polylines, seeded hashes, easing, the caster's body frame for shapes that ride the hands, and
 * the body silhouette for outline effects. Orbs are built from these, never from flat camera-facing discs.
 * Palette (Design tab): Blue #2E6BFF, Red #FF2E3F, Purple #8A3BFF, Six Eyes #A8E6FF. HOT colours are capped by FxCanvas.
 */
final class LmDraw {
    private LmDraw() {}

    static final int BLUE_INK = 0x030716, BLUE_DEEP = 0x0B1E5C, BLUE = 0x2E6BFF, BLUE_MID = 0x5E8CFF, SIX = 0xA8E6FF;
    static final int RED_INK = 0x160004, RED_DARK = 0x7A0010, RED = 0xFF2E3F, RED_HOT = 0xFFB0B8;
    static final int PURPLE_INK = 0x0E0318, PURPLE_DEEP = 0x3A0F8F, PURPLE_MID = 0x6A22E0, PURPLE = 0x8A3BFF, PURPLE_LIGHT = 0xB98AFF, LAVENDER = 0xE6DAFF;
    static final int DUST = 0x2A2420;
    static final Vec3 UP = new Vec3(0, 1, 0);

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

    /** A tapering polyline: width and colour run from the first point to the last. */
    static void line(FxCanvas c, Layer l, Vec3[] pts, float w0, float w1, int rgb0, int rgb1, float a0, float a1) {
        int n = pts.length;
        if (n < 2) return;
        for (int i = 0; i + 1 < n; i++) {
            float t0 = i / (float) (n - 1), t1 = (i + 1) / (float) (n - 1);
            c.ribbon(l, pts[i], pts[i + 1], Mth.lerp(t0, w0, w1), Mth.lerp(t1, w0, w1),
                    argb(Mth.lerp(t0, a0, a1), Pal.lerp(rgb0, rgb1, t0)),
                    argb(Mth.lerp(t1, a0, a1), Pal.lerp(rgb0, rgb1, t1)));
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

    /** Unit vector from a point toward the camera. */
    static Vec3 toCam(FxCanvas c, Vec3 at) {
        Vec3 v = c.cam.subtract(at);
        return v.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : v.normalize();
    }

    /**
     * A point moved {@code d} toward the camera (negative: away). The game sorts each translucent batch by distance on
     * upload, so a dark outline drawn in the same layer as the body it outlines is nudged back to stay under it.
     */
    static Vec3 nudge(FxCanvas c, Vec3 p, float d) {
        return p.add(toCam(c, p).scale(d));
    }

    /** Smooth wobble in [-1, 1] over a direction: three seeded sine waves. */
    static float wob(Vec3 d, float t, Vec3 k1, Vec3 k2, Vec3 k3) {
        return (float) ((Math.sin(d.dot(k1) * 3.1 + t * 0.55) + Math.sin(d.dot(k2) * 5.3 - t * 0.8) * 0.6
                + Math.sin(d.dot(k3) * 8.7 + t * 1.3) * 0.35) / 1.95);
    }

    /** Shading for {@link #globe}: colour and alpha from the middle of the view (in) to the limb (out), bands, noise. */
    static final class G {
        int in, out, lat = 9, lon = 16;
        float aIn, aOut, pow = 2, bands, twist, bandAmt, bandSpeed, noise, spin;
        Vec3 axis = UP;

        G bands(float n, float tw, float amt, float speed) { bands = n; twist = tw; bandAmt = amt; bandSpeed = speed; return this; }
        G noise(float n) { noise = n; return this; }
        G axis(Vec3 a, float s) { axis = a; spin = s; return this; }
        G grid(int la, int lo) { lat = la; lon = lo; return this; }
    }

    static G g(int in, int out, float aIn, float aOut, float pow) {
        G o = new G();
        o.in = in;
        o.out = out;
        o.aIn = aIn;
        o.aOut = aOut;
        o.pow = pow;
        return o;
    }

    /**
     * A sphere mesh shaded per facet: colour and alpha run from where it faces the camera to its limb, latitude bands
     * about a spinning axis modulate it, and noise displaces the surface so the outline is never a clean circle. Only
     * facets facing the camera draw, so a translucent shell reads as a volume rather than a disc.
     */
    static void globe(FxCanvas c, Layer l, Vec3 at, float r, G o, float t, int seed) {
        if (r <= 0.004f) return;
        int lat = o.lat, lon = o.lon;
        Vec3[] b = basis(o.axis);
        Vec3 vc = toCam(c, at);
        Vec3 k1 = unit(seed * 7 + 1), k2 = unit(seed * 7 + 2), k3 = unit(seed * 7 + 3);
        Vec3[][] P = new Vec3[lat + 1][lon + 1], D = new Vec3[lat + 1][lon + 1];
        for (int i = 0; i <= lat; i++) {
            double th = -Math.PI / 2 + Math.PI * i / lat, ct = Math.cos(th), st = Math.sin(th);
            for (int j = 0; j <= lon; j++) {
                double ph = j * Math.PI * 2 / lon + o.spin;
                Vec3 d = b[0].scale(ct * Math.cos(ph)).add(b[1].scale(ct * Math.sin(ph))).add(o.axis.scale(st));
                float rr = r * (1 + (o.noise > 0 ? o.noise * wob(d, t, k1, k2, k3) : 0));
                D[i][j] = d;
                P[i][j] = at.add(d.scale(rr));
            }
        }
        for (int i = 0; i < lat; i++) {
            for (int j = 0; j < lon; j++) {
                Vec3 dc = D[i][j].add(D[i + 1][j]).add(D[i][j + 1]).add(D[i + 1][j + 1]).normalize();
                float f = (float) dc.dot(vc);
                if (f <= 0.02f) continue;
                float w = (float) Math.pow(1 - f, o.pow);
                float bv = 1;
                if (o.bandAmt > 0) {
                    double thc = -Math.PI / 2 + Math.PI * (i + 0.5) / lat, phc = (j + 0.5) * Math.PI * 2 / lon;
                    bv = 0.5f + 0.5f * (float) Math.sin(thc * o.bands + phc * o.twist + t * o.bandSpeed);
                }
                float a = Mth.lerp(w, o.aIn, o.aOut) * (1 - o.bandAmt * (1 - bv));
                if (a <= 0.004f) continue;
                c.quad(l, P[i][j], P[i][j + 1], P[i + 1][j + 1], P[i + 1][j], argb(a, Pal.lerp(o.in, o.out, w)));
            }
        }
    }

    /**
     * A great-circle ribbon round {@code at} in the plane normal to {@code n}: full strength on the near side, faint
     * behind (and fainter still where the body {@code occ} would hide it), with a brighter head running round it.
     */
    static void orbit(FxCanvas c, Layer l, Vec3 at, float r, Vec3 n, float head, float w, int rgbF, int rgbB, float aF, float aB, float occ) {
        Vec3[] b = basis(n);
        Vec3 vc = toCam(c, at);
        int seg = 28;
        Vec3 pp = null;
        float pa = 0, pw = 0;
        int pc = 0;
        for (int i = 0; i <= seg; i++) {
            double a = i * Math.PI * 2 / seg;
            Vec3 d = b[0].scale(Math.cos(a)).add(b[1].scale(Math.sin(a)));
            Vec3 p = at.add(d.scale(r));
            float depth = (float) d.dot(vc);
            float al = depth >= 0 ? aF : aB;
            if (depth < 0 && occ > 0 && d.subtract(vc.scale(depth)).length() * r < occ) al *= 0.15f;
            double da = ((head - a) % (Math.PI * 2) + Math.PI * 4) % (Math.PI * 2);
            float hk = (float) Math.max(0, 1 - da / 2.2);
            al *= 0.35f + 0.65f * hk * hk;
            int col = depth >= 0 ? Pal.lerp(rgbF, rgbB, 0.3f * (1 - hk)) : rgbB;
            float ww = w * (0.6f + 0.4f * hk);
            if (pp != null) c.ribbon(l, pp, p, pw, ww, argb(pa, pc), argb(al, col));
            pp = p;
            pa = al;
            pc = col;
            pw = ww;
        }
    }

    /** A spike: a dark outline (GLOW, so it sits under later glow) under a tapering hot core. */
    static void spike(FxCanvas c, Vec3 from, Vec3 to, float w, int rgb, float a, float outline) {
        if (outline > 0) c.ribbon(Layer.GLOW, from, to, w * 1.9f, 0f, argb(a * outline, RED_INK), argb(0f, RED_INK));
        c.ribbon(Layer.HOT, from, to, w, 0f, argb(a, rgb), argb(0f, rgb));
    }

    // ---------------------------------------------------------------- body silhouette (as ClientFx's aura measures it)

    /** Half-width of a standing body at height y (fraction of its height): legs, shoulders and arms, head. */
    static float bodyHalfWidth(float y) {
        if (y < 0.40f) return 0.24f;
        if (y < 0.48f) return Mth.lerp((y - 0.40f) / 0.08f, 0.24f, 0.40f);
        if (y < 0.72f) return 0.40f;
        if (y < 0.78f) return Mth.lerp((y - 0.72f) / 0.06f, 0.40f, 0.27f);
        return 0.27f;
    }

    /** Silhouette half-width seen across {@code side}, for a body turned to {@code bodyYawDeg} (Minecraft yaw). */
    static float silhouette(float y, Vec3 side, float bodyYawDeg) {
        double yaw = Math.toRadians(bodyYawDeg);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double across = Math.abs(side.x * rx + side.z * rz);
        float depth = y < 0.76f ? 0.14f : 0.27f;
        return (float) (bodyHalfWidth(y) * across + depth * Math.sqrt(Math.max(0, 1 - across * across)));
    }
}
