package com.tylermessick.jjkcraft.client.strawdoll;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.client.fx.FxRenderTypes;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.Pal;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Solid little meshes for the Straw Doll shapes: nails (steel prisms with a point and a head), spikes (four-sided
 * pyramids with an ink hull and a hot core), camera-facing ribbons and stars. Faces are culled against the camera
 * (the FX render types write no depth), so convex pieces read correctly from every side.
 *
 * <p>Coordinates are offsets from {@link #origin} in world axes. HOT colours are capped below white like
 * {@link FxCanvas} so bloom never washes out.
 */
public final class Painter {
    private final Matrix4f m;
    private final MultiBufferSource buffers;
    /** The camera, in this painter's coordinates. */
    public final Vec3 eye;
    private final Vec3 camLeft, camUp;
    /** 0.45..1: how much world light reaches steel and straw (cursed-energy glow ignores it). */
    public final float lit;

    /** True: GLOW and INK quads go to an opaque, depth-writing buffer (props that must read as solid objects). */
    private boolean solid;

    public Painter(Matrix4f m, MultiBufferSource buffers, Vec3 eye, int packedLight) {
        this(m, buffers, eye, packedLight, null, null);
    }

    /**
     * A painter with its own camera axes ({@code left}, {@code up} in this painter's coordinates), e.g. view space
     * in the first-person hand pass; null for the world camera's.
     */
    public Painter(Matrix4f m, MultiBufferSource buffers, Vec3 eye, int packedLight, Vec3 left, Vec3 up) {
        this.m = m;
        this.buffers = buffers;
        this.eye = eye;
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector();
        this.camLeft = left != null ? left : new Vec3(l.x(), l.y(), l.z());
        this.camUp = up != null ? up : new Vec3(u.x(), u.y(), u.z());
        this.lit = lightOf(packedLight);
    }

    /** Switches solid mode (see {@link #solid}); returns this. */
    public Painter solid(boolean on) {
        this.solid = on;
        return this;
    }

    /** A painter for a SpellFx draw: offsets from the shape, camera from the canvas. */
    public static Painter of(FxCanvas c) {
        Vec3 o = c.cam.scale(-1);
        Matrix4f mm = new Matrix4f().translation((float) o.x, (float) o.y, (float) o.z);
        return new Painter(mm, Minecraft.getInstance().renderBuffers().bufferSource(), c.cam, c.light);
    }

    static float lightOf(int packed) {
        Minecraft mc = Minecraft.getInstance();
        float block = LightTexture.block(packed) / 15f, sky = LightTexture.sky(packed) / 15f;
        float day = mc.level == null ? 1f : mc.level.getSkyDarken(1f);
        float b = Math.max(block, sky * day);
        return 0.45f + 0.55f * Mth.clamp(b, 0f, 1f);
    }

    // ---------------------------------------------------------------- raw

    private VertexConsumer vc(FxCanvas.Layer l) {
        if (solid && l != FxCanvas.Layer.HOT) return buffers.getBuffer(StrawDollRenderTypes.SOLID);
        RenderType t = switch (l) {
            case GLOW -> FxRenderTypes.GLOW;
            case INK -> FxRenderTypes.INK;
            case HOT -> FxRenderTypes.HOT;
        };
        return buffers.getBuffer(t);
    }

    private void v(VertexConsumer vc, Vec3 p, int argb, boolean hot) {
        float a = solid && !hot ? 1f : ((argb >>> 24) & 255) / 255f, r = Pal.r(argb), g = Pal.g(argb), b = Pal.b(argb);
        if (hot) {
            float mx = Math.max(r, Math.max(g, b));
            if (mx > FxCanvas.HOT_MAX) { float k = FxCanvas.HOT_MAX / mx; r *= k; g *= k; b *= k; }
            a = Math.min(a, FxCanvas.HOT_MAX_A);
        }
        vc.addVertex(m, (float) p.x, (float) p.y, (float) p.z).setColor(r, g, b, a);
    }

    /** One quad with a colour per corner. */
    public void quad(FxCanvas.Layer l, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int ca, int cb, int cc, int cd) {
        if (((ca | cb | cc | cd) >>> 24) == 0) return;
        VertexConsumer vc = vc(l);
        boolean hot = l == FxCanvas.Layer.HOT;
        v(vc, a, ca, hot);
        v(vc, b, cb, hot);
        v(vc, c, cc, hot);
        v(vc, d, cd, hot);
    }

    public void quad(FxCanvas.Layer l, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int col) {
        quad(l, a, b, c, d, col, col, col, col);
    }

    public void tri(FxCanvas.Layer l, Vec3 a, Vec3 b, Vec3 c, int ca, int cb, int cc) {
        quad(l, a, b, c, c, ca, cb, cc, cc);
    }

    private boolean facing(Vec3 center, Vec3 normal) {
        return normal.dot(eye.subtract(center)) > 0;
    }

    // ---------------------------------------------------------------- frames

    /** Two unit vectors perpendicular to {@code d} (and to each other), stable for a given d. */
    public static Vec3[] basis(Vec3 d) {
        Vec3 ref = Math.abs(d.y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 a = d.cross(ref).normalize();
        Vec3 b = d.cross(a).normalize();
        return new Vec3[]{a, b};
    }

    /** Turns unit vector {@code v} toward {@code toward} by {@code deg} degrees (in the plane they span). */
    public static Vec3 tilt(Vec3 v, Vec3 toward, double deg) {
        double r = Math.toRadians(deg);
        return v.scale(Math.cos(r)).add(toward.scale(Math.sin(r))).normalize();
    }

    // ---------------------------------------------------------------- solids

    /**
     * A four-sided pyramid from a square base at {@code base} (half-width {@code hw}, square turned {@code roll}
     * degrees about the axis) to the point {@code base + dir * len}. Only faces turned to the camera are drawn, or only
     * the far ones with {@code hull} (an ink outline drawn behind a smaller spike).
     */
    public void spike(FxCanvas.Layer l, Vec3 base, Vec3 dir, double len, double hw, double roll, int cBase, int cTip, boolean hull) {
        if (len <= 1e-3 || hw <= 1e-4) return;
        Vec3 d = dir.normalize();
        Vec3[] bs = basis(d);
        double r = Math.toRadians(roll);
        Vec3 a = bs[0].scale(Math.cos(r)).add(bs[1].scale(Math.sin(r))), b = d.cross(a);
        Vec3 tip = base.add(d.scale(len));
        Vec3[] c = {base.add(a.scale(hw)), base.add(b.scale(hw)), base.subtract(a.scale(hw)), base.subtract(b.scale(hw))};
        for (int i = 0; i < 4; i++) {
            Vec3 p = c[i], q = c[(i + 1) % 4];
            Vec3 n = q.subtract(p).cross(tip.subtract(p));
            Vec3 mid = p.add(q).add(tip).scale(1 / 3.0);
            if (facing(mid, n) == hull) continue;
            tri(l, p, q, tip, cBase, cBase, cTip);
        }
    }

    /** A spike with an ink outline and a hot core: the anime look for every cursed-energy thorn. */
    public void thorn(Vec3 base, Vec3 dir, double len, double hw, double roll, int glow, int hot, int ink, float a) {
        if (a <= 0.01f) return;
        spike(FxCanvas.Layer.INK, base.subtract(dir.normalize().scale(hw * 0.6)), dir, len + hw * 1.4, hw * 1.45, roll,
                FxCanvas.argb(0.85f * a, ink), FxCanvas.argb(0.6f * a, ink), true);
        spike(FxCanvas.Layer.GLOW, base, dir, len, hw, roll, FxCanvas.argb(0.9f * a, glow), FxCanvas.argb(0.7f * a, glow), false);
        spike(FxCanvas.Layer.HOT, base, dir, len * 0.86, hw * 0.45, roll, FxCanvas.argb(0.85f * a, hot), FxCanvas.argb(0.3f * a, hot), false);
    }

    /** Two pyramids base to base: an elongated diamond along {@code dir}, centred on {@code at}. */
    public void diamond(FxCanvas.Layer l, Vec3 at, Vec3 dir, double half, double hw, int col) {
        spike(l, at, dir, half, hw, 45, col, FxCanvas.argb(0f, col & 0xFFFFFF), false);
        spike(l, at, dir.scale(-1), half, hw, 45, col, FxCanvas.argb(0f, col & 0xFFFFFF), false);
    }

    /**
     * A square prism from {@code a} to {@code b}, half-width {@code hw}, shaded per face as lit steel from above.
     * {@code col} is the lit colour; faces darken with how far they turn from the light.
     */
    public void prism(FxCanvas.Layer l, Vec3 a, Vec3 b, double hw, int col, float alpha) {
        Vec3 d = b.subtract(a);
        if (d.lengthSqr() < 1e-8) return;
        Vec3 dn = d.normalize();
        Vec3[] bs = basis(dn);
        Vec3[] side = {bs[0], bs[1], bs[0].scale(-1), bs[1].scale(-1)};
        for (int i = 0; i < 4; i++) {
            Vec3 n = side[i], t = side[(i + 1) % 4];
            Vec3 o = n.scale(hw);
            Vec3 p0 = a.add(o).subtract(t.scale(hw)), p1 = a.add(o).add(t.scale(hw)), p2 = b.add(o).add(t.scale(hw)), p3 = b.add(o).subtract(t.scale(hw));
            Vec3 mid = a.add(b).scale(0.5).add(o);
            if (!facing(mid, n)) continue;
            int c = FxCanvas.argb(alpha, shadeFor(col, n));
            quad(l, p0, p1, p2, p3, c);
        }
        for (int s = -1; s <= 1; s += 2) {
            Vec3 at = s < 0 ? a : b, n = dn.scale(s);
            if (!facing(at, n)) continue;
            Vec3 x = bs[0].scale(hw), y = bs[1].scale(hw);
            quad(l, at.subtract(x).subtract(y), at.add(x).subtract(y), at.add(x).add(y), at.subtract(x).add(y),
                    FxCanvas.argb(alpha, shadeFor(col, n)));
        }
    }

    /** Steel-like face shading: lit from above and a little from the camera, scaled by world light. */
    public int shadeFor(int col, Vec3 n) {
        double up = n.y * 0.5 + 0.5;
        Vec3 toEye = eye.lengthSqr() > 1e-6 ? eye.normalize() : new Vec3(0, 0, 1);
        double k = (0.52 + 0.38 * up + 0.18 * Math.max(0, n.dot(toEye))) * lit;
        return Pal.shade(col, (float) k);
    }

    // ---------------------------------------------------------------- camera-facing

    /** A tapering camera-facing strip. */
    public void ribbon(FxCanvas.Layer l, Vec3 a, Vec3 b, double wa, double wb, int ca, int cb) {
        Vec3 dir = b.subtract(a);
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 side = dir.cross(eye.subtract(mid));
        if (side.lengthSqr() < 1e-10) return;
        side = side.normalize();
        Vec3 sa = side.scale(wa / 2), sb = side.scale(wb / 2);
        quad(l, a.subtract(sa), a.add(sa), b.add(sb), b.subtract(sb), ca, ca, cb, cb);
    }

    /** A four-point star facing the camera: thin long arms, turned {@code rollDeg}. */
    public void star(FxCanvas.Layer l, Vec3 at, double len, double thick, double rollDeg, int col) {
        double r = Math.toRadians(rollDeg);
        Vec3 x = camLeft.scale(Math.cos(r)).add(camUp.scale(Math.sin(r))), y = camUp.scale(Math.cos(r)).subtract(camLeft.scale(Math.sin(r)));
        int clear = FxCanvas.argb(0f, col & 0xFFFFFF);
        Vec3[][] arms = {{x, y}, {y, x}, {x.scale(-1), y}, {y.scale(-1), x}};
        for (Vec3[] a : arms) tri(l, at.add(a[1].scale(thick)), at.subtract(a[1].scale(thick)), at.add(a[0].scale(len)), col, col, clear);
    }

    /** A soft camera-facing glow: a disc fading from {@code col} at the centre to nothing at {@code radius}. */
    public void glow(Vec3 at, double radius, int col) {
        int clear = FxCanvas.argb(0f, col & 0xFFFFFF);
        int n = 12;
        Vec3 prev = null;
        for (int i = 0; i <= n; i++) {
            double a = i * Math.PI * 2 / n;
            Vec3 rim = at.add(camLeft.scale(Math.cos(a) * radius)).add(camUp.scale(Math.sin(a) * radius));
            if (prev != null) tri(FxCanvas.Layer.GLOW, at, prev, rim, col, clear, clear);
            prev = rim;
        }
    }

    // ---------------------------------------------------------------- the nail

    /**
     * A cursed nail, tip at {@code tip}, pointing along {@code d}: a tapered point, a square steel shaft and a flat
     * head. {@code len} is tip to head.
     */
    public void nail(Vec3 tip, Vec3 d, double len, double scale, int steel, int steelDark, float alpha) {
        Vec3 dn = d.normalize();
        double hw = 0.028 * scale, point = 0.13 * len, head = 0.035 * scale;
        Vec3 pointBase = tip.subtract(dn.scale(point));
        Vec3 headAt = tip.subtract(dn.scale(len - head));
        spike(FxCanvas.Layer.GLOW, pointBase, dn, point, hw, 45, FxCanvas.argb(alpha, Pal.shade(steel, lit)),
                FxCanvas.argb(alpha, Pal.shade(Pal.lerp(steel, 0xFFFFFF, 0.3f), lit)), false);
        prism(FxCanvas.Layer.GLOW, pointBase, headAt, hw, steel, alpha);
        prism(FxCanvas.Layer.GLOW, headAt, headAt.subtract(dn.scale(head)), 0.075 * scale, steelDark, alpha);
    }

    // ---------------------------------------------------------------- model boxes

    /**
     * A box given in model pixels (0..16 per block) through {@code frame}, shaded per face by world light, with
     * {@code strands} thin darker lines along its height (straw) on every side face, drawn just proud of the face.
     */
    public void box(Matrix4f frame, double x0, double y0, double z0, double x1, double y1, double z1, int col, int strands) {
        Vec3[] c = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            Vector3f v = frame.transformPosition(new Vector3f((float) ((i & 1) == 0 ? x0 : x1) / 16f, (float) ((i & 2) == 0 ? y0 : y1) / 16f,
                    (float) ((i & 4) == 0 ? z0 : z1) / 16f));
            c[i] = new Vec3(v.x(), v.y(), v.z());
        }
        int[][] faces = {{0, 2, 6, 4}, {1, 5, 7, 3}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 1, 3, 2}, {4, 6, 7, 5}};
        Vec3 center = c[0].add(c[7]).scale(0.5);
        for (int fi = 0; fi < 6; fi++) {
            int[] f = faces[fi];
            Vec3 a = c[f[0]], b = c[f[1]], cc = c[f[2]], d = c[f[3]];
            Vec3 mid = a.add(b).add(cc).add(d).scale(0.25);
            Vec3 n = mid.subtract(center).normalize();
            if (!facing(mid, n)) continue;
            double k = (0.55 + 0.4 * (n.y * 0.5 + 0.5)) * lit;
            int fc = FxCanvas.argb(1f, Pal.shade(col, (float) k));
            quad(FxCanvas.Layer.GLOW, a, b, cc, d, fc);
            if (strands <= 0 || Math.abs(n.y) > 0.7) continue;
            // straw runs along the bundle: strands follow the longer edge of each side face
            Vec3 lift = n.scale(solid ? 0.0035 : 0.002);
            int sc = FxCanvas.argb(0.55f, Pal.shade(col, (float) (k * (solid ? 0.74 : 0.62))));
            boolean alongAD = d.distanceToSqr(a) >= b.distanceToSqr(a);
            for (int s = 1; s <= strands; s++) {
                double u = s / (strands + 1.0), w = 0.05;
                Vec3 p0, p1, q0, q1;
                if (alongAD) {
                    p0 = lerpQ(a, b, cc, d, u - w, 0); p1 = lerpQ(a, b, cc, d, u + w, 0);
                    q0 = lerpQ(a, b, cc, d, u - w, 1); q1 = lerpQ(a, b, cc, d, u + w, 1);
                } else {
                    p0 = lerpQ(a, b, cc, d, 0, u - w); p1 = lerpQ(a, b, cc, d, 0, u + w);
                    q0 = lerpQ(a, b, cc, d, 1, u - w); q1 = lerpQ(a, b, cc, d, 1, u + w);
                }
                quad(FxCanvas.Layer.GLOW, p0.add(lift), p1.add(lift), q1.add(lift), q0.add(lift), sc);
            }
        }
    }

    /** Bilinear point on quad a b c d: u along a->b (and d->c), v along a->d (and b->c). */
    private static Vec3 lerpQ(Vec3 a, Vec3 b, Vec3 c, Vec3 d, double u, double v) {
        Vec3 ab = a.lerp(b, u), dc = d.lerp(c, u);
        return ab.lerp(dc, v);
    }
}
