package com.tylermessick.jjkcraft.client.spell.shrine;

import com.tylermessick.jjkcraft.move.shrine.Sr;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Where a cut plane meets the terrain: for every solid block in the cut's region, each face that is open to the air is
 * intersected with the plane, and the piece of that line inside the region is kept. The result is a list of world-space
 * segments lying exactly on block faces, so a groove follows the surface (over steps, up walls, along slopes) instead of
 * floating. Computed once per (shape, key) and cached for a few seconds.
 *
 * <p>Segment layout: x0 y0 z0 x1 y1 z1 nx ny nz (n = the face's outward normal), 9 floats each.
 */
public final class Grooves {
    private Grooves() {}

    private record Entry(float[] segs, long made) {}

    private static final Map<Long, Entry> CACHE = new HashMap<>();
    static final float[] NONE = new float[0];

    public static float[] of(long key, Sr.Cut cut, int maxBlocks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return NONE;
        long now = mc.level.getGameTime();
        Entry e = CACHE.get(key);
        if (e != null) return e.segs;
        if (CACHE.size() > 400) prune(now);
        float[] s = compute(mc.level, cut, maxBlocks);
        CACHE.put(key, new Entry(s, now));
        return s;
    }

    public static void forget(long key) {
        CACHE.remove(key);
    }

    private static void prune(long now) {
        for (Iterator<Entry> it = CACHE.values().iterator(); it.hasNext(); ) if (now - it.next().made > 400) it.remove();
    }

    public static void clear() {
        CACHE.clear();
    }

    static boolean solid(Level level, BlockPos p, BlockState s) {
        return !s.isAir() && s.isCollisionShapeFullBlock(level, p);
    }

    static float[] compute(Level level, Sr.Cut c, int maxBlocks) {
        Vec3 n = c.n();
        // the region's corners -> block box
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            Vec3 p = c.at((i & 1) == 0 ? -c.halfW() : c.halfW(), (i & 2) == 0 ? c.t0() : c.t1());
            minX = Math.min(minX, p.x); minY = Math.min(minY, p.y); minZ = Math.min(minZ, p.z);
            maxX = Math.max(maxX, p.x); maxY = Math.max(maxY, p.y); maxZ = Math.max(maxZ, p.z);
        }
        int x0 = (int) Math.floor(minX) - 1, y0 = (int) Math.floor(minY) - 1, z0 = (int) Math.floor(minZ) - 1;
        int x1 = (int) Math.floor(maxX) + 1, y1 = (int) Math.floor(maxY) + 1, z1 = (int) Math.floor(maxZ) + 1;
        y0 = Math.max(y0, level.getMinBuildHeight());
        y1 = Math.min(y1, level.getMaxBuildHeight() - 1);
        float[] out = new float[256 * 9];
        int k = 0, visited = 0;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(), nb = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) for (int y = y0; y <= y1; y++) {
            // cheap reject: the block's centre must be within ~0.87 of the plane
            double d = (x + 0.5 - c.o().x) * n.x + (y + 0.5 - c.o().y) * n.y + (z + 0.5 - c.o().z) * n.z;
            if (Math.abs(d) > 0.87) continue;
            if (++visited > maxBlocks) return trim(out, k);
            m.set(x, y, z);
            BlockState s = level.getBlockState(m);
            if (!solid(level, m, s)) continue;
            for (Direction f : Direction.values()) {
                nb.setWithOffset(m, f);
                if (solid(level, nb, level.getBlockState(nb))) continue;
                float[] seg = faceCut(c, n, x, y, z, f);
                if (seg == null) continue;
                if (k + 9 > out.length) out = java.util.Arrays.copyOf(out, out.length * 2);
                System.arraycopy(seg, 0, out, k, 6);
                out[k + 6] = f.getStepX(); out[k + 7] = f.getStepY(); out[k + 8] = f.getStepZ();
                k += 9;
            }
        }
        return trim(out, k);
    }

    private static float[] trim(float[] a, int k) {
        return k == 0 ? NONE : java.util.Arrays.copyOf(a, k);
    }

    /** The plane's line across one face of block (x, y, z), clipped to the cut region; null if it misses. */
    static float[] faceCut(Sr.Cut c, Vec3 n, int x, int y, int z, Direction f) {
        // the face's 4 corners in order
        double[][] q = new double[4][3];
        int ax = f.getAxis().ordinal(); // 0 x, 1 y, 2 z
        double fixed = (f.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0);
        int u = (ax + 1) % 3, v = (ax + 2) % 3;
        double[] base = {x, y, z};
        double[][] uv = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        for (int i = 0; i < 4; i++) {
            q[i][ax] = base[ax] + fixed;
            q[i][u] = base[u] + uv[i][0];
            q[i][v] = base[v] + uv[i][1];
        }
        double[] dist = new double[4];
        for (int i = 0; i < 4; i++) dist[i] = (q[i][0] - c.o().x) * n.x + (q[i][1] - c.o().y) * n.y + (q[i][2] - c.o().z) * n.z;
        double[][] pts = new double[2][];
        int found = 0;
        for (int i = 0; i < 4 && found < 2; i++) {
            int j = (i + 1) % 4;
            if ((dist[i] > 0) == (dist[j] > 0)) continue;
            double t = dist[i] / (dist[i] - dist[j]);
            pts[found++] = new double[]{q[i][0] + (q[j][0] - q[i][0]) * t, q[i][1] + (q[j][1] - q[i][1]) * t, q[i][2] + (q[j][2] - q[i][2]) * t};
        }
        if (found < 2) return null;
        // clip to the region in (s, t)
        double[] sa = st(c, pts[0]), sb = st(c, pts[1]);
        double t0 = 0, t1 = 1;
        // constraints: s >= -halfW, s <= halfW, t >= t0, t <= t1  written as a.s*S + a.t*T <= b with sign
        double[][] cons = {{-1, 0, c.halfW()}, {1, 0, c.halfW()}, {0, -1, -c.t0()}, {0, 1, c.t1()}};
        for (double[] k : cons) {
            double pa = k[0] * sa[0] + k[1] * sa[1], pb = k[0] * sb[0] + k[1] * sb[1];
            double da = pa - k[2], db = pb - k[2];
            if (da > 0 && db > 0) return null;
            if (da > 0) t0 = Math.max(t0, da / (da - db));
            else if (db > 0) t1 = Math.min(t1, da / (da - db));
        }
        if (t1 - t0 < 1e-3) return null;
        double[] a = pts[0], b = pts[1];
        return new float[]{(float) (a[0] + (b[0] - a[0]) * t0), (float) (a[1] + (b[1] - a[1]) * t0), (float) (a[2] + (b[2] - a[2]) * t0),
                (float) (a[0] + (b[0] - a[0]) * t1), (float) (a[1] + (b[1] - a[1]) * t1), (float) (a[2] + (b[2] - a[2]) * t1)};
    }

    private static double[] st(Sr.Cut c, double[] p) {
        double rx = p[0] - c.o().x, ry = p[1] - c.o().y, rz = p[2] - c.o().z;
        return new double[]{rx * c.u().x + ry * c.u().y + rz * c.u().z, rx * c.f().x + ry * c.f().y + rz * c.f().z};
    }
}
