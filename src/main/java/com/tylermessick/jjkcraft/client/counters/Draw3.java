package com.tylermessick.jjkcraft.client.counters;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.client.fx.FxRenderTypes;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SequencedMap;

/**
 * World-space drawing for the counter effects: per-vertex coloured quads and camera-facing ribbons in the fx render
 * types (GLOW translucent, INK translucent dark, HOT additive with its colour capped below white so nothing blooms
 * out), plus a per-frame ground sampler that drapes ground shapes over slopes and steps.
 */
final class Draw3 {
    private Draw3() {}

    enum L { GLOW, INK, HOT }

    static final float HOT_MAX = 0.82f, HOT_MAX_A = 0.8f;

    private static MultiBufferSource.BufferSource own;
    static MultiBufferSource.BufferSource buf;
    static Matrix4f m;
    static Vec3 cam;

    static void begin(Matrix4f pose, Vec3 camPos) {
        if (own == null) {
            SequencedMap<RenderType, ByteBufferBuilder> fixed = new LinkedHashMap<>();
            fixed.put(FxRenderTypes.GLOW, new ByteBufferBuilder(1 << 18));
            fixed.put(FxRenderTypes.INK, new ByteBufferBuilder(1 << 17));
            fixed.put(FxRenderTypes.HOT, new ByteBufferBuilder(1 << 18));
            own = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(1 << 12));
        }
        buf = own;
        m = pose;
        cam = camPos;
        GROUND.clear();
    }

    static void end() {
        buf.endBatch(FxRenderTypes.GLOW);
        buf.endBatch(FxRenderTypes.INK);
        buf.endBatch(FxRenderTypes.HOT);
        buf.endBatch();
    }

    private static VertexConsumer vc(L l) {
        return buf.getBuffer(switch (l) {
            case GLOW -> FxRenderTypes.GLOW;
            case INK -> FxRenderTypes.INK;
            case HOT -> FxRenderTypes.HOT;
        });
    }

    static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    static int lerp(int a, int b, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int r = (int) Mth.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) Mth.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) Mth.lerp(t, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    private static void v(VertexConsumer vc, L l, Vec3 p, int c) {
        float a = ((c >>> 24) & 255) / 255f, r = ((c >> 16) & 255) / 255f, g = ((c >> 8) & 255) / 255f, b = (c & 255) / 255f;
        if (l == L.HOT) {
            float mx = Math.max(r, Math.max(g, b));
            if (mx > HOT_MAX) { float k = HOT_MAX / mx; r *= k; g *= k; b *= k; }
            a = Math.min(a, HOT_MAX_A);
        }
        vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setColor(r, g, b, a);
    }

    /** A quad with a colour per corner (argb). Skipped when every corner is invisible. */
    static void quad(L l, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int c0, int c1, int c2, int c3) {
        if (((c0 | c1 | c2 | c3) >>> 24) < 2) return;
        VertexConsumer vc = vc(l);
        v(vc, l, p0, c0);
        v(vc, l, p1, c1);
        v(vc, l, p2, c2);
        v(vc, l, p3, c3);
    }

    static void quad(L l, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, int c) {
        quad(l, p0, p1, p2, p3, c, c, c, c);
    }

    /** A camera-facing strip from a to b, width and colour blending from the a end to the b end. */
    static void ribbon(L l, Vec3 a, Vec3 b, float wa, float wb, int ca, int cb) {
        Vec3 dir = b.subtract(a);
        Vec3 side = dir.cross(a.add(b).scale(0.5).subtract(cam));
        if (side.lengthSqr() < 1e-10) return;
        side = side.normalize();
        Vec3 sa = side.scale(wa / 2), sb = side.scale(wb / 2);
        quad(l, a.subtract(sa), a.add(sa), b.add(sb), b.subtract(sb), ca, ca, cb, cb);
    }

    /**
     * A smooth camera-facing strip through {@code pts}: each point's side vector comes from the tangent there, so the
     * strip bends without gaps or overlaps at its joints. Width and colour per point.
     */
    static void strip(L l, java.util.List<Vec3> pts, float[] widths, int[] colors) {
        int n = pts.size();
        if (n < 2) return;
        Vec3[] lo = new Vec3[n], hi = new Vec3[n];
        for (int i = 0; i < n; i++) {
            Vec3 p = pts.get(i);
            Vec3 t = pts.get(Math.min(n - 1, i + 1)).subtract(pts.get(Math.max(0, i - 1)));
            Vec3 side = t.cross(p.subtract(cam));
            if (side.lengthSqr() < 1e-12) side = new Vec3(0, 1, 0);
            side = side.normalize().scale(widths[i] / 2);
            lo[i] = p.subtract(side);
            hi[i] = p.add(side);
        }
        for (int i = 0; i + 1 < n; i++) quad(l, lo[i], hi[i], hi[i + 1], lo[i + 1], colors[i], colors[i], colors[i + 1], colors[i + 1]);
    }

    /** A soft camera-facing diamond-ish blob (two crossed strips) of half size {@code half}. */
    static void blob(L l, Vec3 at, float half, int c) {
        Vec3 view = at.subtract(cam);
        Vec3 right = view.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-8) right = new Vec3(1, 0, 0);
        right = right.normalize();
        Vec3 up = right.cross(view).normalize();
        int edge = c & 0xFFFFFF;
        Vec3 r = right.scale(half), u = up.scale(half);
        // a centre-lit fan of four quads so the edge fades to nothing
        quad(l, at, at.add(r.scale(0.7)).add(u.scale(0.7)), at.add(u), at.subtract(r.scale(0.7)).add(u.scale(0.7)), c, edge, edge, edge);
        quad(l, at, at.subtract(r.scale(0.7)).add(u.scale(0.7)), at.subtract(r), at.subtract(r.scale(0.7)).subtract(u.scale(0.7)), c, edge, edge, edge);
        quad(l, at, at.subtract(r.scale(0.7)).subtract(u.scale(0.7)), at.subtract(u), at.add(r.scale(0.7)).subtract(u.scale(0.7)), c, edge, edge, edge);
        quad(l, at, at.add(r.scale(0.7)).subtract(u.scale(0.7)), at.add(r), at.add(r.scale(0.7)).add(u.scale(0.7)), c, edge, edge, edge);
    }

    // ---------------------------------------------------------------- ground

    private static final Map<Long, Float> GROUND = new HashMap<>();

    /** Top of the first block with a collision shape in the column, searching down from nearY + 1.25 (5 blocks). */
    static float column(Level level, int x, int z, double nearY) {
        long key = ((long) x << 32) ^ (z & 0xFFFFFFFFL) ^ ((long) Math.floor(nearY) << 52);
        Float c = GROUND.get(key);
        if (c != null) return c;
        float y = (float) nearY;
        if (level != null) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, (int) Math.floor(nearY + 1.25), z);
            for (int i = 0; i < 6; i++) {
                BlockPos below = p.below();
                var shape = level.getBlockState(below).getCollisionShape(level, below);
                if (!shape.isEmpty()) {
                    y = (float) (below.getY() + shape.max(Direction.Axis.Y));
                    break;
                }
                p.move(0, -1, 0);
            }
        }
        GROUND.put(key, y);
        return y;
    }

    /**
     * Ground height at (x, z) near {@code nearY}, blended between neighbouring columns where they differ by a step or
     * less (stairs, slabs, a hillside) so a shape drapes smoothly; across a wall or a drop it keeps its own column.
     */
    static float ground(Level level, double x, double z, double nearY) {
        int ox = Mth.floor(x), oz = Mth.floor(z);
        float own = column(level, ox, oz, nearY);
        double gx = x - 0.5, gz = z - 0.5;
        int x0 = Mth.floor(gx), z0 = Mth.floor(gz);
        float fx = (float) (gx - x0), fz = (float) (gz - z0);
        float h00 = near(column(level, x0, z0, nearY), own), h10 = near(column(level, x0 + 1, z0, nearY), own);
        float h01 = near(column(level, x0, z0 + 1, nearY), own), h11 = near(column(level, x0 + 1, z0 + 1, nearY), own);
        return Mth.lerp(fz, Mth.lerp(fx, h00, h10), Mth.lerp(fx, h01, h11));
    }

    private static float near(float h, float own) {
        return Math.abs(h - own) > 1.01f ? own : h;
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1 - (1 - t) * (1 - t);
    }

    static float smooth(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3 - 2 * t);
    }

    static float frac(float x) {
        return x - Mth.floor(x);
    }
}
