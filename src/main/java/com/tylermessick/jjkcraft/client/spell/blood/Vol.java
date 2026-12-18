package com.tylermessick.jjkcraft.client.spell.blood;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.client.fx.FxRenderTypes;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Volume primitives for the M5 techniques (blood, fire, flesh): shaded spheres, tori, tubes, cones and soft
 * camera-facing blobs, built from quads so every shape has depth and light instead of reading as a flat disc. They draw
 * into a {@link Q}: an FxCanvas (SpellFx kinds) or a world painter (domain interiors). Shading is a fixed key light from
 * above and the side plus ambient; nothing is lit past the HOT cap, so fire and lava never wash to white.
 */
public final class Vol {
    private Vol() {}

    /** Where quads go, and the camera relative to the shape's origin. */
    public interface Q {
        void quad(Layer l, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb);

        Vec3 cam();
    }

    public static Q of(FxCanvas c) {
        return new Q() {
            @Override public void quad(Layer l, Vec3 a, Vec3 b, Vec3 cc, Vec3 d, int argb) { c.quad(l, a, b, cc, d, argb); }
            @Override public Vec3 cam() { return c.cam; }
        };
    }

    /** A painter in world space: positions are relative to {@code origin}; {@code m} is the view matrix moved there. */
    public static Q world(Matrix4f m, MultiBufferSource buf, Vec3 camRel) {
        return new Q() {
            @Override
            public void quad(Layer l, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb) {
                float al = ((argb >>> 24) & 255) / 255f, r = Pal.r(argb), g = Pal.g(argb), bl = Pal.b(argb);
                if (l == Layer.HOT) {
                    float mx = Math.max(r, Math.max(g, bl));
                    if (mx > FxCanvas.HOT_MAX) { float k = FxCanvas.HOT_MAX / mx; r *= k; g *= k; bl *= k; }
                    al = Math.min(al, FxCanvas.HOT_MAX_A);
                }
                if (al <= 0.003f) return;
                VertexConsumer vc = buf.getBuffer(switch (l) { case GLOW -> FxRenderTypes.GLOW; case INK -> FxRenderTypes.INK; case HOT -> FxRenderTypes.HOT; });
                for (Vec3 p : new Vec3[]{a, b, c, d}) vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, bl, al);
            }

            @Override public Vec3 cam() { return camRel; }
        };
    }

    // ---------------------------------------------------------------- colour

    static final Vec3 KEY = new Vec3(0.45, 0.8, 0.38).normalize();

    public static int argb(float a, int rgb) {
        return FxCanvas.argb(a, rgb);
    }

    /** Lambert from the key light with {@code amb} ambient, as a brightness factor. */
    public static float lit(Vec3 n, float amb) {
        return amb + (1 - amb) * (float) Math.max(0, n.dot(KEY));
    }

    public static int shade(int rgb, Vec3 n, float amb) {
        return Pal.shade(rgb, lit(n, amb));
    }

    /** Colour by surface normal. */
    public interface Paint {
        int argb(Vec3 n, double u, double v);
    }

    public static Paint flat(int rgb, float a, float amb) {
        return (n, u, v) -> argb(a, shade(rgb, n, amb));
    }

    /** Wet blood: a deep base, light falling off to the dark, a rim of the highlight where the surface turns away. */
    public static Paint wet(int dark, int mid, int light, float a, Vec3 cam, Vec3 center) {
        return (n, u, v) -> {
            float l = lit(n, 0.15f);
            int col = l < 0.5f ? Pal.lerp(dark, mid, l * 2) : Pal.lerp(mid, light, (l - 0.5f) * 1.2f);
            return argb(a, col);
        };
    }

    // ---------------------------------------------------------------- frames

    /** Two unit vectors perpendicular to {@code n} and to each other. */
    public static Vec3[] basis(Vec3 n) {
        Vec3 a = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 u = n.cross(a).normalize();
        Vec3 v = n.cross(u).normalize();
        return new Vec3[]{u, v};
    }

    /** Rotates {@code v} about unit axis {@code k} by {@code ang} radians. */
    public static Vec3 rot(Vec3 v, Vec3 k, double ang) {
        double c = Math.cos(ang), s = Math.sin(ang);
        return v.scale(c).add(k.cross(v).scale(s)).add(k.scale(k.dot(v) * (1 - c)));
    }

    /** Body yaw frame of a followed entity at the partial tick: {right, up, fwd} in world space. */
    public static Vec3[] body(LivingEntity e, float partial) {
        double y = Math.toRadians(Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
        return new Vec3[]{new Vec3(-Math.cos(y), 0, -Math.sin(y)), new Vec3(0, 1, 0), new Vec3(-Math.sin(y), 0, Math.cos(y))};
    }

    /** A point in a body frame: x right, y up (from the feet), z forward, scaled. */
    public static Vec3 at(Vec3[] f, double s, double x, double y, double z) {
        return f[0].scale(x * s).add(f[1].scale(y * s)).add(f[2].scale(z * s));
    }

    // ---------------------------------------------------------------- shapes

    /** A sphere (or ellipsoid with axes ax, ay, az scaled by r), {@code seg} around and seg/2 up. */
    public static void ellipsoid(Q q, Layer l, Vec3 c, Vec3 ax, Vec3 ay, Vec3 az, double r, int seg, Paint p) {
        int rings = Math.max(3, seg / 2);
        for (int j = 0; j < rings; j++) {
            double v0 = Math.PI * j / rings - Math.PI / 2, v1 = Math.PI * (j + 1) / rings - Math.PI / 2;
            for (int i = 0; i < seg; i++) {
                double u0 = Math.PI * 2 * i / seg, u1 = Math.PI * 2 * (i + 1) / seg;
                Vec3 n00 = dir(u0, v0), n10 = dir(u1, v0), n11 = dir(u1, v1), n01 = dir(u0, v1);
                Vec3 nm = dir((u0 + u1) / 2, (v0 + v1) / 2);
                q.quad(l, pt(c, ax, ay, az, r, n00), pt(c, ax, ay, az, r, n10), pt(c, ax, ay, az, r, n11), pt(c, ax, ay, az, r, n01),
                        p.argb(world(ax, ay, az, nm), (i + 0.5) / seg, (j + 0.5) / rings));
            }
        }
    }

    public static void sphere(Q q, Layer l, Vec3 c, double r, int seg, Paint p) {
        ellipsoid(q, l, c, new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1), r, seg, p);
    }

    private static Vec3 dir(double u, double v) {
        return new Vec3(Math.cos(v) * Math.cos(u), Math.sin(v), Math.cos(v) * Math.sin(u));
    }

    private static Vec3 pt(Vec3 c, Vec3 ax, Vec3 ay, Vec3 az, double r, Vec3 n) {
        return c.add(ax.scale(n.x * r)).add(ay.scale(n.y * r)).add(az.scale(n.z * r));
    }

    private static Vec3 world(Vec3 ax, Vec3 ay, Vec3 az, Vec3 n) {
        Vec3 w = ax.scale(n.x).add(ay.scale(n.y)).add(az.scale(n.z));
        return w.lengthSqr() < 1e-9 ? new Vec3(0, 1, 0) : w.normalize();
    }

    /**
     * A torus around {@code axis} through {@code c}: major radius R, tube radius r (thick, not a flat ring), turned by
     * {@code spin} radians. u runs around the ring (0..1), v around the tube.
     */
    public static void torus(Q q, Layer l, Vec3 c, Vec3 axis, double R, double r, int seg, int segr, double spin, Paint p) {
        Vec3 n = axis.normalize();
        Vec3[] b = basis(n);
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg + spin, a1 = Math.PI * 2 * (i + 1) / seg + spin;
            Vec3 d0 = b[0].scale(Math.cos(a0)).add(b[1].scale(Math.sin(a0))), d1 = b[0].scale(Math.cos(a1)).add(b[1].scale(Math.sin(a1)));
            for (int j = 0; j < segr; j++) {
                double t0 = Math.PI * 2 * j / segr, t1 = Math.PI * 2 * (j + 1) / segr;
                Vec3 p00 = tp(c, d0, n, R, r, t0), p10 = tp(c, d1, n, R, r, t0), p11 = tp(c, d1, n, R, r, t1), p01 = tp(c, d0, n, R, r, t1);
                double tm = (t0 + t1) / 2;
                Vec3 dm = d0.add(d1).normalize();
                Vec3 nm = dm.scale(Math.cos(tm)).add(n.scale(Math.sin(tm)));
                q.quad(l, p00, p10, p11, p01, p.argb(nm, (i + 0.5) / seg, (j + 0.5) / segr));
            }
        }
    }

    private static Vec3 tp(Vec3 c, Vec3 d, Vec3 n, double R, double r, double t) {
        return c.add(d.scale(R + r * Math.cos(t))).add(n.scale(r * Math.sin(t)));
    }

    /** A tube through {@code pts} with a radius per point (0 closes it to a point), {@code sides} around. */
    public static void tube(Q q, Layer l, Vec3[] pts, double[] radii, int sides, Paint p) {
        if (pts.length < 2) return;
        Vec3 prevU = null;
        Vec3[][] rings = new Vec3[pts.length][];
        Vec3[][] norms = new Vec3[pts.length][];
        for (int k = 0; k < pts.length; k++) {
            Vec3 t = (k == 0 ? pts[1].subtract(pts[0]) : k == pts.length - 1 ? pts[k].subtract(pts[k - 1]) : pts[k + 1].subtract(pts[k - 1]));
            if (t.lengthSqr() < 1e-10) t = new Vec3(0, 1, 0);
            t = t.normalize();
            Vec3 u = prevU == null ? basis(t)[0] : prevU.subtract(t.scale(prevU.dot(t)));
            if (u.lengthSqr() < 1e-8) u = basis(t)[0];
            u = u.normalize();
            Vec3 v = t.cross(u).normalize();
            prevU = u;
            rings[k] = new Vec3[sides];
            norms[k] = new Vec3[sides];
            for (int s = 0; s < sides; s++) {
                double a = Math.PI * 2 * s / sides;
                Vec3 nn = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
                norms[k][s] = nn;
                rings[k][s] = pts[k].add(nn.scale(radii[k]));
            }
        }
        for (int k = 0; k < pts.length - 1; k++) {
            for (int s = 0; s < sides; s++) {
                int s1 = (s + 1) % sides;
                Vec3 nm = norms[k][s].add(norms[k][s1]).normalize();
                q.quad(l, rings[k][s], rings[k][s1], rings[k + 1][s1], rings[k + 1][s], p.argb(nm, (s + 0.5) / sides, (k + 0.5) / (pts.length - 1)));
            }
        }
    }

    /** A straight tapering tube from a (radius ra) to b (radius rb). */
    public static void cone(Q q, Layer l, Vec3 a, Vec3 b, double ra, double rb, int sides, Paint p) {
        tube(q, l, new Vec3[]{a, b}, new double[]{ra, rb}, sides, p);
    }

    /**
     * A soft round camera-facing blob: an opaque-ish centre ({@code inner}) fading to {@code outer} at the rim, with
     * {@code seg} sides; {@code wob} roughens the rim (0 = round) on a fixed pattern per {@code seed}.
     */
    public static void blob(Q q, Layer l, Vec3 at, double r, int inner, int outer, int seg, float wob, int seed) {
        Vec3 toCam = q.cam().subtract(at);
        if (toCam.lengthSqr() < 1e-6) return;
        Vec3[] b = basis(toCam.normalize());
        double core = r * 0.45;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            double w0 = 1 + wob * noise(seed, i), w1 = 1 + wob * noise(seed, (i + 1) % seg);
            Vec3 d0 = b[0].scale(Math.cos(a0)).add(b[1].scale(Math.sin(a0))), d1 = b[0].scale(Math.cos(a1)).add(b[1].scale(Math.sin(a1)));
            q.quad(l, at, at, at.add(d1.scale(core * w1)), at.add(d0.scale(core * w0)), inner);
            ringQuad(q, l, at.add(d0.scale(core * w0)), at.add(d1.scale(core * w1)), at.add(d1.scale(r * w1)), at.add(d0.scale(r * w0)), inner, outer);
        }
    }

    private static double noise(int seed, int i) {
        long h = (seed * 0x9E3779B97F4A7C15L) ^ (i * 0xC2B2AE3D27D4EB4FL);
        h ^= (h >>> 29);
        h *= 0xBF58476D1CE4E5B9L;
        h ^= (h >>> 32);
        return ((h & 0xFFFF) / 65535.0) * 2 - 1;
    }

    /** A quad whose first two corners take colour {@code a} and last two {@code b} (split into two flat halves). */
    public static void ringQuad(Q q, Layer l, Vec3 i0, Vec3 i1, Vec3 o1, Vec3 o0, int a, int b) {
        int mid = lerpArgb(a, b, 0.5f);
        Vec3 m0 = i0.add(o0).scale(0.5), m1 = i1.add(o1).scale(0.5);
        q.quad(l, i0, i1, m1, m0, lerpArgb(a, mid, 0.5f));
        q.quad(l, m0, m1, o1, o0, lerpArgb(mid, b, 0.5f));
    }

    public static int lerpArgb(int a, int b, float t) {
        int aa = (a >>> 24) & 255, ba = (b >>> 24) & 255;
        int al = (int) Mth.lerp(t, aa, ba);
        return (al << 24) | Pal.lerp(a & 0xFFFFFF, b & 0xFFFFFF, t);
    }

    /** A camera-facing tapering strip, like FxCanvas.ribbon, for any Q. */
    public static void ribbon(Q q, Layer l, Vec3 a, Vec3 b, double wa, double wb, int argb) {
        Vec3 dir = b.subtract(a);
        Vec3 side = dir.cross(q.cam().subtract(a.add(b).scale(0.5)));
        if (side.lengthSqr() < 1e-10) return;
        side = side.normalize();
        q.quad(l, a.subtract(side.scale(wa / 2)), a.add(side.scale(wa / 2)), b.add(side.scale(wb / 2)), b.subtract(side.scale(wb / 2)), argb);
    }

    /** A polyline ribbon with a width per point. */
    public static void strip(Q q, Layer l, Vec3[] pts, double[] w, int[] argb) {
        for (int k = 0; k < pts.length - 1; k++) ribbon(q, l, pts[k], pts[k + 1], w[k], w[k + 1], argb[k]);
    }

    /** The wet specular dot of a blood mesh: a small hot highlight on the side facing both the light and the camera. */
    public static void wetDot(Q q, Vec3 center, double r, int rgb, float a) {
        Vec3 toCam = q.cam().subtract(center);
        if (toCam.lengthSqr() < 1e-6) return;
        Vec3 h = KEY.add(toCam.normalize()).normalize();
        Vec3 at = center.add(h.scale(r * 0.92));
        blob(q, Layer.HOT, at, r * 0.22, argb(a, rgb), argb(0, rgb), 8, 0, 0);
    }
}
