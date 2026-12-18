package com.tylermessick.jjkcraft.client.spell.tenshadows;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.Nue;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Ten Shadows shapes. Every function here has a twin in tools/preview/m2-ten-shadows.html with the same constants and
 * the same order of layers (the preview is where the shapes were designed). Shapes are deliberate: pools follow an
 * outline with lobes and creeping fingers, ink climbs and drips along the shikigami's own body, lightning crawls over
 * the Nue and forks along the ground in its dive direction, the flood is a wall of water rolling along the ground path.
 */
final class TsDraw {
    private TsDraw() {}

    static final int INK_CORE = 0x050409, INK_MID = 0x06050B, INK_DEEP = 0x07060B;
    // Max Elephant's water (plain water, not the technique palette) and the Toad's tongue
    static final int WATER_DEEP = 0x1D4F92, WATER_MID = 0x3B7FD0, WATER_FOAM = 0xE4F1FF, WATER_SPRAY = 0xBFDCFF;
    static final int TONGUE_FLESH = 0xA4426F, TONGUE_DARK = 0x5C1F42, TONGUE_WET = 0xF2B3D0;
    static final int BOLT_CORE = 0xEDE8FF;

    // ---------------------------------------------------------------- maths shared with the preview

    /** Deterministic 0..1 from two ints (the preview's hash()). */
    static double hash(int a, int b) {
        int n = a * 374761393 + b * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xFFFFFFFFL) / 4294967296.0;
    }

    static float smooth(double x) {
        float t = (float) Mth.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }

    static float clamp(double v, double a, double b) { return (float) Mth.clamp(v, a, b); }

    static Vec3 v(double x, double y, double z) { return new Vec3(x, y, z); }

    /** Pool outline radius multiplier at angle th: lobes, slow liquid wobble, creeping fingers, stretch along an angle. */
    static double blob(double th, int seed, float age, double grow, double stretchAng, double stretch) {
        double p1 = hash(seed, 1) * 6.283, p2 = hash(seed, 2) * 6.283, p3 = hash(seed, 3) * 6.283, p4 = hash(seed, 4) * 6.283;
        double m = 1 + 0.15 * Math.sin(3 * th + p1 + age * 0.035) + 0.09 * Math.sin(5 * th + p2 - age * 0.05) + 0.045 * Math.sin(9 * th + p3 + age * 0.08);
        for (int k = 0; k < 5; k++) {
            double a = p4 + k * 1.2566 + 0.5 * (hash(seed, 10 + k) - 0.5);
            double d = Math.abs(((th - a) % 6.2832 + 9.4248) % 6.2832 - 3.1416);
            double w = 0.15 + 0.09 * hash(seed, 20 + k), len = (0.12 + 0.22 * hash(seed, 30 + k)) * grow;
            m += len * Math.exp(-(d / w) * (d / w));
        }
        double c = Math.cos(th - stretchAng);
        return m * (1 + stretch * c * c);
    }

    enum Pass { RIM, INK }

    /** One irregular ink blob, rim glow pass or ink pass, every vertex on the ground. */
    /** Set while a shape that follows a moving body (Shadow Travel's pool) is drawn: see {@link #ground}. */
    private static boolean follow;

    /**
     * A point snapped onto the ground. Fixed shapes use the canvas's per-column cache. A shape that follows a body up and
     * down steps samples per block level of the body instead (the shared cache keeps the height a column was first
     * sampled from, which can be a level below), searches from 2.5 above so a pool reaching two steps up finds the upper
     * tread, and takes the highest ground within 0.15, so where it crosses a riser it pours over the edge just in front
     * of the riser instead of cutting into the step.
     */
    static Vec3 ground(FxCanvas c, Vec3 off, float lift) {
        if (!follow) return c.onGround(off, lift);
        int key = (1 << 23) | ((Mth.floor(c.world.y + off.y) & 0x7F) << 16) | (c.fx.getId() & 0xFFFF);
        double wx = c.world.x + off.x, wz = c.world.z + off.z, ny = c.world.y + off.y + 1.0;
        float g = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++)
            g = Math.max(g, com.tylermessick.jjkcraft.client.spell.Terrain.groundY(key, wx + (i < 2 ? -0.15 : 0.15), wz + ((i & 1) == 0 ? -0.15 : 0.15), ny));
        return new Vec3(off.x, g - c.world.y + lift, off.z);
    }

    static void blobShape(FxCanvas c, Vec3 ctr, double r, int seed, double grow, double stretchAng, double stretch, Pass pass, float alpha, int segs) {
        Pal pal = c.pal;
        double[][] rings;
        int[] cols;
        if (pass == Pass.RIM) {
            rings = new double[][]{{0.97, 1.1}, {1.1, 1.22}};
            cols = new int[]{argb(0.42f * alpha, pal.accent()), argb(0.1f * alpha, pal.accent())};
        } else {
            rings = new double[][]{{0, 0.55}, {0.55, 0.86}, {0.86, 1.0}, {1.0, 1.06}};
            cols = new int[]{argb(0.97f * alpha, INK_CORE), argb(0.96f * alpha, INK_MID), argb(0.92f * alpha, pal.dark()), argb(0.45f * alpha, pal.dark())};
        }
        float lift = pass == Pass.RIM ? 0.018f : 0.028f;
        Layer l = pass == Pass.RIM ? Layer.GLOW : Layer.INK;
        Vec3[][] pts = new Vec3[rings.length + 1][segs + 1];
        double[] fr = new double[rings.length + 1];
        for (int k = 0; k < rings.length; k++) fr[k] = rings[k][0];
        fr[rings.length] = rings[rings.length - 1][1];
        for (int i = 0; i <= segs; i++) {
            double th = i / (double) segs * 6.2832, m = blob(th, seed, c.age, grow, stretchAng, stretch) * r;
            double cx = Math.cos(th) * m, cz = Math.sin(th) * m;
            for (int k = 0; k < fr.length; k++) pts[k][i] = ground(c, ctr.add(cx * fr[k], 0, cz * fr[k]), lift);
        }
        for (int k = 0; k < rings.length; k++) {
            for (int i = 0; i < segs; i++) c.quad(l, pts[k][i], pts[k][i + 1], pts[k + 1][i + 1], pts[k + 1][i], cols[k]);
        }
    }

    private static double aimAngle(FxCanvas c) {
        return Math.atan2(c.fwd().z, c.fwd().x);
    }

    // ---------------------------------------------------------------- ts_pool

    /** ts_pool: liquid shadow that runs out of the caster's shadow (target) and spreads at the shape. */
    static void pool(SpellFx fx, FxCanvas c) {
        float R = c.size(), a = c.age;
        int seed = c.style(), life = fx.life();
        float open = smooth((a - 2) / 8.0) * (1 + 0.05f * Mth.sin(clamp((a - 2) / 8.0, 0, 1) * Mth.PI));
        float close = life <= 0 ? 1 : smooth((life - a) / 12.0);
        double r = R * open * (0.35 + 0.65 * close);
        float alpha = clamp(a / 2, 0, 1) * (life <= 0 ? 1 : clamp((life - a) / 6, 0, 1)) * (0.55f + 0.45f * close);
        double dirAng = aimAngle(c);
        double grow = smooth((a - 4) / 10.0);
        record B(Vec3 p, double r, int seed, double stretch, boolean main) {}
        List<B> blobs = new ArrayList<>();
        Vec3 tw = fx.target();
        if (tw != null) {
            Vec3 tgt = tw.subtract(c.world);
            Vec3 flat = v(-tgt.x, 0, -tgt.z);
            double D = flat.length();
            float flow = clamp(a / 5, 0, 1), retract = life <= 0 ? 0 : clamp((a - life * 0.5) / (life * 0.35), 0, 1);
            blobs.add(new B(tgt, 0.62 * (1 - retract) * smooth(a / 3), seed + 7, 0.5, false));
            int n = Math.max(1, (int) Math.ceil(D / 0.42));
            Vec3 side = D < 1e-4 ? Vec3.ZERO : v(-flat.z, 0, flat.x).normalize();
            for (int i = 1; i < n; i++) {
                double s = i / (double) n;
                if (s * D > D - r * 0.6) break;
                if (flow < s || retract > s) continue;
                double wob = 0.82 + 0.3 * hash(seed, 50 + i);
                Vec3 p = tgt.add(flat.scale(s)).add(side.scale(0.12 * Math.sin(i * 1.7 + seed)));
                blobs.add(new B(p, Mth.lerp(s, 0.38, 0.62) * wob * smooth((flow - s) * 6), seed + 100 + i, 0, false));
            }
        }
        blobs.add(new B(Vec3.ZERO, r, seed, 0.14, true));
        for (Pass pass : Pass.values()) {
            for (B b : blobs) if (b.r > 0.02) blobShape(c, b.p, b.r, b.seed, b.main ? grow : 0.4, dirAng, b.stretch, pass, alpha, b.main ? 56 : 16);
        }
        if (r > 0.2) sheen(c, r, seed, grow, dirAng, 0.14, alpha, true);
    }

    /** Liquid sheen: short highlight strokes drifting on the surface, and (once) a ripple that follows the outline. */
    static void sheen(FxCanvas c, double r, int seed, double grow, double dirAng, double stretch, float alpha, boolean ripple) {
        int light = c.pal.light();
        float a = c.age;
        for (int k = 0; k < 3; k++) {
            double a0 = hash(seed, 60 + k) * 6.283 + a * 0.02 * (k % 2 == 1 ? 1 : -1), span = 0.5 + 0.5 * hash(seed, 70 + k), f = 0.45 + 0.3 * hash(seed, 80 + k);
            Vec3 prev = null;
            for (int j = 0; j <= 6; j++) {
                double th = a0 + span * j / 6, m = blob(th, seed, a, grow, dirAng, stretch) * r * f;
                Vec3 q = ground(c, v(Math.cos(th) * m, 0, Math.sin(th) * m), 0.04f);
                int col = argb((float) (0.18 * alpha * Math.sin(j / 6.0 * Math.PI + 0.3)), light);
                if (prev != null) c.ribbon(Layer.HOT, prev, q, 0.05f, 0.05f, col, col);
                prev = q;
            }
        }
        if (!ripple) return;
        float rp = clamp((a - 5) / 10, 0, 1);
        if (rp > 0 && rp < 1) {
            double f = 0.25 + 0.75 * rp;
            int col = argb((1 - rp) * 0.45f * alpha, light);
            Vec3 prev = null;
            for (int j = 0; j <= 40; j++) {
                double th = j / 40.0 * 6.2832, m = blob(th, seed, a, grow, dirAng, stretch) * r * f;
                Vec3 q = ground(c, v(Math.cos(th) * m, 0, Math.sin(th) * m), 0.045f);
                if (prev != null) c.ribbon(Layer.HOT, prev, q, 0.04f, 0.04f, col, col);
                prev = q;
            }
        }
    }

    // ---------------------------------------------------------------- ts_emerge

    /** ts_emerge: ink pulled up the body as the shikigami rises (len = rise ticks), then sliding off in drips. */
    static void emerge(SpellFx fx, FxCanvas c) {
        Entity e = fx.follow();
        float R = c.size(), rise = Math.max(4, c.len()), a = c.age;
        int seed = c.style();
        double H = e != null ? e.getBbHeight() : 1.8, W = e != null ? e.getBbWidth() : 1;
        int N = 9;
        int accent = c.pal.accent(), dark = c.pal.dark();
        for (int i = 0; i < N; i++) {
            double ang = (i + 0.35 * hash(seed, i)) / N * 6.2832;
            double ex = W * 0.55, ez = Math.max(W * 0.55, R * 0.62);
            Vec3 base = c.local(Math.cos(ang) * ex, 0, Math.sin(ang) * ez);
            double hf = 0.45 + 0.55 * hash(seed, 40 + i);
            float up = smooth(a / (rise * 0.8));
            float fall = clamp((a - rise) / 10, 0, 1);
            double h = H * hf * up * (1 - fall * fall) * (0.75 + 0.25 * Math.sin(a * 0.4 + i));
            if (h < 0.05) continue;
            Vec3 g = c.onGround(base, 0.02f);
            Vec3 inward = v(-base.x, 0, -base.z).scale(0.35);
            Vec3[] pts = {g, g.add(0, h * 0.4, 0).add(inward.scale(0.4)), g.add(0, h * 0.75, 0).add(inward.scale(0.8)), g.add(0, h, 0).add(inward)};
            float w0 = 0.32f * Math.min(1.4f, R / 1.5f);
            for (int k = 0; k < 3; k++) c.ribbon(Layer.GLOW, pts[k], pts[k + 1], w0 * (1.5f - k * 0.45f), w0 * (1.5f - (k + 1) * 0.45f), argb(0.22f, accent), argb(0.12f, accent));
            for (int k = 0; k < 3; k++) c.ribbon(Layer.INK, pts[k], pts[k + 1], w0 * (1 - k * 0.3f), w0 * Math.max(0.04f, 1 - (k + 1) * 0.3f), argb(0.92f, INK_DEEP), argb(0.9f, dark));
            for (int d = 0; d < 2; d++) {
                double t0 = rise * 0.7 + d * 4 + hash(seed, 90 + i * 2 + d) * 4, dt = a - t0;
                if (dt < 0 || dt > 9) continue;
                double y = h * 0.9 + (H * hf * 0.6) * (1 - fall) - 0.1 * dt * dt;
                Vec3 p = v(pts[3].x, Math.max(g.y + 0.05, pts[0].y + y), pts[3].z);
                c.billboard(Layer.INK, p, (float) (0.05 + 0.03 * hash(seed, i + d)), 45, argb((float) (0.9 * (1 - dt / 9)), INK_DEEP));
            }
        }
    }

    // ---------------------------------------------------------------- dog_bite

    /**
     * dog_bite (follows the bitten target; aim = the dog's lunge direction, so fwd points into the target): two fang
     * crescents, upper and lower, wrapped round the body either side of the bite, slash shut (2.5 t), then stay as a
     * bright bite mark that fades over the shape's life (18 t); their ends show past the dog's head from any side. At the
     * contact a sharp white burst flashes (7 t) and ink is thrown off.
     */
    static void bite(SpellFx fx, FxCanvas c) {
        float s = c.size(), a = c.age;
        int life = Math.max(8, fx.life());
        Entity e = fx.follow();
        double H = e != null ? e.getBbHeight() : 1.9, tw = e != null ? e.getBbWidth() : 0.6;
        double R = tw * 0.5 + 0.2;
        Vec3 mid = new Vec3(0, Math.min(H * 0.72, 1.5 * s), 0), hit = mid.add(c.local(0, 0, -R));
        boolean pale = c.style() == 0;
        int edge = pale ? 0xF4F0FF : c.pal.light(), accent = c.pal.accent();
        float shut = smooth(a / 2.5), hold = clamp((life - a) / 9.0, 0, 1) * clamp(a / 1.0, 0, 1);
        float thin = 1 - 0.45f * smooth((a - 3) / (life - 3.0));
        for (int sgn : new int[]{1, -1}) {
            double gap = Mth.lerp(shut, 0.7, 0.08) * s;
            Vec3 prev = null;
            double wPrev = 0;
            for (int j = 0; j <= 12; j++) {
                // the jaws wrap round the bitten body (+-100 degrees from the bite), tilted a little like a slash
                double u = j / 6.0 - 1, taper = 1 - u * u, ph = u * 1.75;
                Vec3 out = c.local(Math.sin(ph), 0, -Math.cos(ph));
                Vec3 p = mid.add(out.scale(R + 0.06 * s * taper)).add(0, sgn * gap * (1 - 0.5 * u * u) + 0.14 * s * u, 0);
                double w = (0.025 + 0.16 * taper) * s * thin;
                if (prev != null) {
                    c.ribbon(Layer.GLOW, prev, p, (float) (wPrev * 2.4), (float) (w * 2.4), argb(0.5f * hold, accent), argb(0.5f * hold, accent));
                    c.ribbon(Layer.INK, prev, p, (float) (wPrev * 1.25), (float) (w * 1.25), argb(0.92f * hold, INK_DEEP), argb(0.92f * hold, INK_DEEP));
                    c.ribbon(Layer.HOT, prev, p, (float) (wPrev * 0.55), (float) (w * 0.55), argb(0.95f * hold, edge), argb(0.95f * hold, edge));
                }
                if (j % 3 == 2 && j < 12) {
                    Vec3 tip = p.add(0, -sgn * 0.24 * s * (1 - 0.45 * Math.abs(u)), 0).subtract(out.scale(0.04 * s));
                    c.ribbon(Layer.INK, p, tip, (float) (0.11 * s * thin), 0f, argb(0.9f * hold, INK_DEEP), argb(0.6f * hold, INK_DEEP));
                    c.ribbon(Layer.HOT, p, tip, (float) (0.06 * s * thin), 0f, argb(0.95f * hold, edge), argb(0.35f * hold, edge));
                }
                prev = p;
                wPrev = w;
            }
        }
        if (a < 7) {
            float k = a / 7f, on = (1 - k) * (1 - k);
            for (int i = 0; i < 9; i++) {
                double ang = i / 9.0 * 6.2832 + (hash(c.style() + 17, i) - 0.5) * 0.5;
                double len = (0.45 + 0.6 * hash(c.style() + 19, i)) * s * (0.35 + 0.65 * smooth(a / 1.5));
                Vec3 d = c.local(Math.cos(ang), Math.sin(ang), -0.25).normalize();
                Vec3 p0 = hit.add(d.scale(0.1 * s)), p1 = hit.add(d.scale(len));
                c.ribbon(Layer.GLOW, p0, p1, 0.22f * s, 0.02f, argb(0.5f * on, accent), argb(0.1f * on, accent));
                c.ribbon(Layer.HOT, p0, p1, 0.08f * s, 0f, argb(0.95f * on, edge), argb(0.4f * on, edge));
            }
            if (a < 3) c.billboard(Layer.HOT, hit, 0.3f * s * (1 - a / 3), 45, argb(0.9f * (1 - a / 3), edge));
        }
        if (a > 1.5f) {
            float k = clamp((a - 1.5) / 8, 0, 1);
            for (int i = 0; i < 7; i++) {
                double ang = (i / 7.0 - 0.5) * 2.6 + 0.3 * (hash(c.style() + 3, i) - 0.5);
                Vec3 dir = c.local(Math.sin(ang) * 0.9, Math.cos(ang * 1.7) * 0.6 * (i % 2 == 1 ? 1 : -1), -0.5).normalize();
                double len = (0.35 + 0.5 * hash(c.style() + 5, i)) * s;
                Vec3 p0 = hit.add(dir.scale(0.2 * s + len * k * 0.6)), p1 = hit.add(dir.scale(0.2 * s + len * k)).add(0, -0.4 * k * k, 0);
                c.ribbon(Layer.INK, p0, p1, 0.1f * s * (1 - k), 0.02f, argb(0.9f * (1 - k), INK_DEEP), argb(0.6f * (1 - k), c.pal.dark()));
            }
        }
    }

    // ---------------------------------------------------------------- lightning

    /** A jagged bolt from a to b (midpoint displacement), glow sheath + hot core. With ground, inner points hug the ground. */
    static void bolt(FxCanvas c, Vec3 a, Vec3 b, int seed, double rough, float wGlow, float wCore, float alpha, int depth, boolean ground) {
        List<Vec3> pts = new ArrayList<>(List.of(a, b));
        for (int d = 0; d < depth; d++) {
            List<Vec3> nx = new ArrayList<>(pts.size() * 2);
            for (int i = 0; i < pts.size() - 1; i++) {
                Vec3 p = pts.get(i), q = pts.get(i + 1), m = p.add(q).scale(0.5);
                double l2 = q.subtract(p).length();
                Vec3 off = v(hash(seed, d * 97 + i * 3) - 0.5, (hash(seed, d * 97 + i * 3 + 1) - 0.5) * (ground ? 0 : 1), hash(seed, d * 97 + i * 3 + 2) - 0.5).scale(l2 * rough);
                nx.add(p);
                nx.add(ground ? c.onGround(m.add(off), 0.06f) : m.add(off));
            }
            nx.add(pts.get(pts.size() - 1));
            pts = nx;
        }
        int glow = argb(0.42f * alpha, c.pal.accent()), core = argb(0.95f * alpha, BOLT_CORE);
        for (int i = 0; i < pts.size() - 1; i++) c.ribbon(Layer.GLOW, pts.get(i), pts.get(i + 1), wGlow, wGlow, glow, glow);
        for (int i = 0; i < pts.size() - 1; i++) c.ribbon(Layer.HOT, pts.get(i), pts.get(i + 1), wCore, wCore, core, core);
    }

    /** nue_arc: lightning crawling over the Nue's body and wings; a storm of it while it dives. */
    static void nueArc(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof Nue e)) return;
        float a = c.age;
        int seed = c.style();
        boolean dive = e.diving();
        int n = dive ? 5 : (((int) (a / 3)) % 3 == 0 ? 1 : 0);
        int fl = (int) (a / 2);
        double h = e.getBbHeight(), span = e.getBbWidth() * 0.9;
        Vec3 ctr = v(0, h * 0.5, 0);
        double yaw = Math.toRadians(Mth.lerp(c.partial, e.yBodyRotO, e.yBodyRot));
        Vec3 f = v(-Math.sin(yaw), 0, Math.cos(yaw)), rt = v(-f.z, 0, f.x);
        for (int i = 0; i < n; i++) {
            bolt(c, bodyPoint(ctr, rt, f, h, span, seed + fl, i * 2), bodyPoint(ctr, rt, f, h, span, seed + fl, i * 2 + 1), seed * 31 + fl * 7 + i, 0.45, 0.22f, 0.05f, 0.9f, 3, false);
        }
        if (dive) {
            Vec3 vel = e.position().subtract(e.xo, e.yo, e.zo);
            Vec3 back = vel.lengthSqr() < 1e-4 ? f.scale(-1) : vel.normalize().scale(-1);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 tip = ctr.add(rt.scale(s * span));
                bolt(c, tip, tip.add(back.scale(2.4 + hash(seed + fl, s + 5))).add(rt.scale(s * 0.3)), seed * 13 + fl + s, 0.35, 0.26f, 0.06f, 0.85f, 3, false);
            }
        }
    }

    private static Vec3 bodyPoint(Vec3 ctr, Vec3 rt, Vec3 f, double h, double span, int seed, int k) {
        double u = hash(seed, k) * 2 - 1, v = hash(seed, k + 50) * 2 - 1, w = hash(seed, k + 90) * 2 - 1;
        return ctr.add(rt.scale(u * span)).add(0, v * h * 0.35, 0).add(f.scale(w * 0.6));
    }

    /** nue_strike: the bolt from the Nue down to the target, forks running out along the ground, a scorch of ink. */
    static void nueStrike(SpellFx fx, FxCanvas c) {
        float a = c.age, s = c.size();
        int seed = c.style();
        int fl = (int) (a / 2);
        float on = a < 6 ? 1 : clamp((12 - a) / 6, 0, 1) * (fl % 2 == 1 ? 0.4f : 0.8f);
        float sc = smooth(a / 2) * clamp((fx.life() - a) / 6, 0, 1);
        blobShape(c, Vec3.ZERO, 0.55 * s * smooth(a / 2), seed, 0.6, 0, 0.1, Pass.INK, sc * 0.85f, 24);
        Vec3 t = fx.target();
        if (t != null && a < 7) bolt(c, t.subtract(c.world), v(0, 0.05, 0), seed * 3 + fl, 0.3, 0.5f, 0.11f, on, 4, false);
        double fan = aimAngle(c);
        for (int i = 0; i < 6; i++) {
            double ang = fan + (i - 2.5) * 0.42 + (hash(seed, i) - 0.5) * 0.3 + (i == 5 ? Math.PI : 0);
            double len = (1.2 + 1.8 * hash(seed, 10 + i)) * s * 0.75 * smooth(a / 2.5);
            if (len <= 0.1) continue;
            Vec3 end = c.onGround(v(Math.cos(ang) * len, 0, Math.sin(ang) * len), 0.06f);
            bolt(c, v(0, 0.06, 0), end, seed * 7 + i * 11 + fl, 0.3, 0.3f, 0.06f, on, 3, true);
        }
        float h = c.len();
        if (a < 8) for (int i = 0; i < 3; i++) {
            double y0 = h * (0.2 + 0.3 * i), ang = hash(seed + fl, i) * 6.283;
            Vec3 p = v(Math.cos(ang) * 0.45, y0, Math.sin(ang) * 0.45), q = v(Math.cos(ang + 2.2) * 0.45, y0 + 0.4, Math.sin(ang + 2.2) * 0.45);
            bolt(c, p, q, seed + fl * 5 + i, 0.5, 0.18f, 0.04f, on, 2, false);
        }
    }

    // ---------------------------------------------------------------- toad_bind

    /** toad_bind: the tongue wound round the body (size = width, len = height) in a tightening spiral. */
    static void bind(SpellFx fx, FxCanvas c) {
        Entity e = fx.follow();
        float w = e != null ? e.getBbWidth() : c.size(), h = e != null ? e.getBbHeight() : c.len(), a = c.age;
        double tight = Mth.lerp(smooth(a / 4), 1.6, 1.0);
        float fadeA = clamp((fx.life() - a) / 5, 0, 1) * clamp(a / 2, 0, 1);
        double turns = 2.4, rad = Math.max(0.32, w * 0.62) * tight;
        int N = 44;
        Vec3 camFlat = v(c.cam.x, 0, c.cam.z);
        camFlat = camFlat.lengthSqr() < 1e-6 ? v(0, 0, 1) : camFlat.normalize();
        Vec3 prev = null;
        for (int i = 0; i <= N; i++) {
            double u = i / (double) N, th = u * turns * 6.2832 + a * 0.05;
            double r = rad * (1 + 0.08 * Math.sin(th * 2.0)) * (1 - 0.12 * Math.abs(u - 0.5));
            Vec3 p = v(Math.cos(th) * r, h * (0.18 + 0.66 * u), Math.sin(th) * r);
            if (prev != null) {
                double facing = v(p.x, 0, p.z).normalize().dot(camFlat);
                int col = Pal.lerp(TONGUE_DARK, TONGUE_FLESH, (float) (0.5 + 0.5 * facing));
                c.ribbon(Layer.GLOW, prev, p, 0.2f, 0.2f, argb(0.97f * fadeA, col), argb(0.97f * fadeA, col));
                if (facing > 0.2) {
                    int wet = argb((float) (0.3 * fadeA * facing), TONGUE_WET);
                    c.ribbon(Layer.HOT, prev.add(0, 0.05, 0), p.add(0, 0.05, 0), 0.04f, 0.04f, wet, wet);
                }
            }
            prev = p;
        }
    }

    // ---------------------------------------------------------------- flood_wave

    /** Front of the flood along its path at age a (matches MaxElephant.front). */
    static double floodFront(double len, int travelT, double a) {
        double p = Mth.clamp(a / travelT, 0, 1);
        return len * (1 - (1 - p) * (1 - p));
    }

    /** flood_wave: the torrent from the trunk (target) and a wall of water rolling forward over the ground, then draining. */
    static void flood(SpellFx fx, FxCanvas c) {
        float W = c.size(), Ltot = c.len(), a = c.age;
        int tt = c.style() > 0 ? c.style() : 22, life = fx.life();
        double s = floodFront(Ltot, tt, a);
        float drain = clamp((a - tt) / (double) Math.max(1, life - tt), 0, 1), depthK = 1 - smooth(drain);
        double hw = W / 2.0 * (1 + 0.15 * drain);
        Vec3 F = c.fwd(), Rt = c.right();
        Flood fl = new Flood(c, F, Rt, hw, s, depthK, a, bed(fx, c, F, Rt, Ltot + 3, W / 2.0 * 1.15));
        int NV = 12;
        double du = 0.25;
        if (s > 0.1) for (int i = 0; i < NV; i++) {
            double v0 = -hw + 2 * hw * i / NV, v1 = -hw + 2 * hw * (i + 1) / NV;
            double se = s - fl.bend((v0 + v1) / 2);
            for (double u = 0; u < se; u += du) {
                double u1 = Math.min(se, u + du);
                double near = Math.exp(-(s - u) / 2.5);
                int col = Pal.lerp(WATER_DEEP, WATER_MID, (float) (0.35 + 0.65 * near));
                c.quad(Layer.GLOW, fl.surf(u, v0), fl.surf(u1, v0), fl.surf(u1, v1), fl.surf(u, v1), argb((float) ((0.66 + 0.16 * near) * (1 - drain * 0.85)), col));
            }
        }
        float wallK = 1 - clamp((a - tt) / 8.0, 0, 1);
        if (wallK > 0 && s > 0.2) {
            double Hc = (2.0 - 0.7 * clamp(a / tt, 0, 1)) * wallK;
            // the wall's profile, foot to curl tip, in 8 bands: deep water up the face, paling to aqua at the crest, then
            // the curl thins into foam that fades out toward a ragged tip (no solid white lip)
            int aqua = Pal.lerp(WATER_MID, WATER_FOAM, 0.45f), froth = Pal.lerp(WATER_MID, WATER_FOAM, 0.78f);
            int[] cols = {argb(0.78f, Pal.lerp(WATER_DEEP, WATER_MID, 0.6f)), argb(0.75f, Pal.lerp(WATER_MID, WATER_FOAM, 0.2f)),
                    argb(0.72f, aqua), argb(0.66f, aqua), argb(0.56f, froth), argb(0.46f, froth), argb(0.3f, WATER_FOAM), argb(0.12f, WATER_FOAM)};
            for (int i = 0; i < NV; i++) {
                Vec3[][] prof = new Vec3[2][];
                for (int j = 0; j < 2; j++) {
                    double vv = -hw + 2 * hw * (i + j) / NV;
                    prof[j] = wallProfile(fl, vv, Hc, a);
                }
                for (int k = 0; k < cols.length; k++) c.quad(Layer.GLOW, prof[0][k], prof[1][k], prof[1][k + 1], prof[0][k + 1], cols[k]);
            }
            // foam clumps tumbling along the crest and lace running down the face
            for (int i = 0; i < 44; i++) {
                double vv = (hash(i, 31) * 2 - 1) * hw * 0.95, e = fl.edge(vv), f = s - fl.bend(vv), ph = Math.sin(vv * 1.3 + a * 0.5) * 0.1;
                double u = f + 0.02 + 0.5 * hash(i, 32) + ph, h = Hc * e * (0.8 + 0.22 * hash(i, 33)) + 0.1 + 0.05 * Math.sin(a * 0.7 + i);
                float al = (float) ((0.45 + 0.35 * hash(i, 35)) * wallK * e);
                c.billboard(Layer.GLOW, fl.at(u, vv, h), (float) (0.07 + 0.1 * hash(i, 34)), (float) (i * 37 + a * 6),
                        argb(al, Pal.lerp(froth, WATER_FOAM, (float) hash(i, 36))));
            }
            for (int i = 0; i < 12; i++) {
                double vv = (hash(i, 41) * 2 - 1) * hw * 0.9, e = fl.edge(vv), f = s - fl.bend(vv), ph = Math.sin(vv * 1.3 + a * 0.5) * 0.1;
                double hh = Hc * e + 0.1;
                Vec3 top = fl.at(f - 0.03 + ph, vv, hh * 0.93), low = fl.at(f + 0.08, vv, hh * (0.35 + 0.25 * hash(i, 42)));
                c.ribbon(Layer.GLOW, top, low, 0.07f, 0.03f, argb(0.3f * wallK, WATER_FOAM), argb(0f, WATER_FOAM));
            }
            for (int i = 0; i < 26; i++) {
                double vv = (hash(i, 7) * 2 - 1) * hw * 0.95, ph = (a * 0.9 + hash(i, 9) * 8) % 8, e = fl.edge(vv);
                double up = Hc * e + 0.2 + ph * 0.32 - ph * ph * 0.045, fw = s - fl.bend(vv) + 0.5 + ph * 0.18;
                c.billboard(Layer.GLOW, fl.at(fw, vv, up), (float) (0.06 + 0.05 * hash(i, 3)), i * 40, argb((float) (0.7 * (1 - ph / 8) * wallK), WATER_SPRAY));
            }
        }
        for (int i = 0; i < 14; i++) {
            double vv = (hash(i, 21) * 2 - 1) * hw * 0.85, len = 0.6 + 0.9 * hash(i, 22);
            double u0 = (a * 0.25 + hash(i, 23) * 6) % Math.max(1, s), u1 = Math.min(s, u0 + len);
            if (u1 - u0 < 0.1) continue;
            c.ribbon(Layer.GLOW, fl.at(u0, vv, fl.depth(u0, vv) + 0.03), fl.at(u1, vv, fl.depth(u1, vv) + 0.03), 0.09f, 0.03f,
                    argb(0.38f * depthK, WATER_FOAM), argb(0.1f * depthK, WATER_FOAM));
        }
        Vec3 tw = fx.target();
        if (tw != null && a < tt + 6) {
            Vec3 t0 = tw.subtract(c.world), end = v(0, 0.1, 0);
            float k = clamp((tt + 6 - a) / 6, 0, 1);
            Vec3 prev = null;
            for (int j = 0; j <= 10; j++) {
                double u = j / 10.0;
                Vec3 p = t0.scale(1 - u).add(end.scale(u)).add(0, 0.6 * Math.sin(u * Math.PI), 0).add(F.scale(0.8 * Math.sin(u * Math.PI)));
                if (prev != null) {
                    c.ribbon(Layer.GLOW, prev, p, (float) (0.7 + 0.8 * u), (float) (0.7 + 0.8 * (u + 0.1)), argb(0.72f * k, WATER_MID), argb(0.72f * k, WATER_MID));
                    int core = Pal.lerp(WATER_MID, WATER_FOAM, 0.7f);
                    c.ribbon(Layer.GLOW, prev, p, (float) (0.3 + 0.3 * u), (float) (0.3 + 0.3 * u), argb(0.6f * k, core), argb(0.6f * k, core));
                }
                prev = p;
            }
        }
    }

    /** One column of the flood's wall at {@code vv} across it: 9 points from the foot up the face to the crest and out
     *  along the curl, whose tip length and crest height vary smoothly across the wall so the lip is ragged. */
    private static Vec3[] wallProfile(Flood fl, double vv, double Hc, float a) {
        double e = fl.edge(vv), hh = Hc * e + 0.1, ph = Math.sin(vv * 1.3 + a * 0.5) * 0.1, f = fl.s() - fl.bend(vv);
        double crest = hh * (0.94 + 0.06 * Math.sin(vv * 5.1 + a * 0.5));
        double tip = 0.45 + 0.55 * (0.5 + 0.25 * Math.sin(vv * 3.1 + a * 0.35) + 0.25 * Math.sin(vv * 7.3 - a * 0.6));
        Vec3 p0 = fl.at(f - 0.6, vv, fl.depth(f - 0.6, vv)), p1 = fl.at(f + 0.1, vv, hh * 0.5), p2 = fl.at(f - 0.05 + ph, vv, crest);
        Vec3 p3 = fl.at(f + 0.45 + ph, vv, crest * 0.95), p4 = fl.at(f + 0.45 + 0.25 * tip + ph, vv, crest * (0.95 - 0.35 * tip));
        return new Vec3[]{p0, p1, p1.lerp(p2, 0.5), p2, p2.lerp(p3, 1 / 3.0), p2.lerp(p3, 2 / 3.0), p3, p3.lerp(p4, 0.5), p4};
    }

    /** The flood's bed: ground height (relative to the shape) on a grid along the path (u, every BED_DU) and across it
     *  (BED_NV + 1 lines). Each line climbs step by step, since the terrain lookup searches down from 1.5 above the
     *  height it is given, so the water goes up any stair it meets. Then the heights are lifted to the highest ground
     *  within 0.75 block and smoothed, so the water is one continuous surface that pours over every step and riser
     *  (shared vertices, no sheet per tread hidden behind the next riser). Built once per shape. */
    static final double BED_DU = 0.25;
    static final int BED_NV = 12;

    record Bed(double[][] h, double hw) {
        double at(double u, double v) {
            int nu = h.length;
            double ku = Mth.clamp(u / BED_DU, 0, nu - 1), kv = Mth.clamp((v + hw) / (2 * hw) * BED_NV, 0, BED_NV);
            int i = Math.min(nu - 2, (int) Math.floor(ku)), j = Math.min(BED_NV - 1, (int) Math.floor(kv));
            if (i < 0) return h[0][j];
            double fu = ku - i, fv = kv - j;
            return Mth.lerp(fu, Mth.lerp(fv, h[i][j], h[i][j + 1]), Mth.lerp(fv, h[i + 1][j], h[i + 1][j + 1]));
        }
    }

    private static final Map<Integer, Bed> BEDS = new HashMap<>();

    static Bed bed(SpellFx fx, FxCanvas c, Vec3 f, Vec3 r, double len, double hw) {
        Bed b = BEDS.get(fx.getId());
        if (b != null && fx.tickCount > 2) return b;
        if (BEDS.size() > 16) BEDS.clear();
        int nu = (int) Math.ceil(Math.max(1, len) / BED_DU) + 1, nv = BED_NV + 1;
        double[][] g = new double[nu][nv];
        for (int j = 0; j < nv; j++) {
            double v = -hw + 2 * hw * j / BED_NV, y = 0;
            for (int k = 0; k < nu; k++) {
                y += c.groundDy(f.scale(k * BED_DU).add(r.scale(v)).add(0, y, 0));
                g[k][j] = y;
            }
        }
        double[][] d = new double[nu][nv];
        int ru = 3;
        for (int k = 0; k < nu; k++) for (int j = 0; j < nv; j++) {
            double m = -1e9;
            for (int q = Math.max(0, k - ru); q <= Math.min(nu - 1, k + ru); q++)
                for (int p = Math.max(0, j - 1); p <= Math.min(nv - 1, j + 1); p++) m = Math.max(m, g[q][p]);
            d[k][j] = m;
        }
        for (int pass = 0; pass < 3; pass++) {
            double[][] e = new double[nu][nv];
            for (int k = 0; k < nu; k++) for (int j = 0; j < nv; j++)
                e[k][j] = (d[Math.max(0, k - 1)][j] + 2 * d[k][j] + d[Math.min(nu - 1, k + 1)][j]) / 4;
            d = e;
        }
        double[][] e = new double[nu][nv];
        for (int k = 0; k < nu; k++) for (int j = 0; j < nv; j++)
            e[k][j] = Math.max(g[k][j], (d[k][Math.max(0, j - 1)] + 2 * d[k][j] + d[k][Math.min(nv - 1, j + 1)]) / 4);
        b = new Bed(e, hw);
        BEDS.put(fx.getId(), b);
        return b;
    }

    /** The flood's frame: along the path (u), across it (v), the water's depth over the bed. Every point is placed on the
     *  smoothed bed (never snapped to the block under it), so neighbouring quads share their vertices. */
    private record Flood(FxCanvas c, Vec3 f, Vec3 r, double hw, double s, float depthK, float age, Bed bed) {
        double edge(double v) { return Math.sqrt(Mth.clamp((hw - Math.abs(v)) / 0.9, 0, 1)); }
        double bend(double v) { return 0.6 * (v / hw) * (v / hw) * Math.min(1, s / 3); }
        double depth(double u, double v) { return (0.16 + 0.62 * Math.exp(-Math.max(0, s - bend(v) - u) / 1.4)) * edge(v) * depthK + 0.03; }
        Vec3 at(double u, double v, double lift) { return f.scale(u).add(r.scale(v)).add(0, bed.at(u, v) + lift, 0); }
        Vec3 surf(double u, double v) { return at(u, v, depth(u, v) + 0.05 * Math.sin(u * 2.3 - age * 0.6 + v * 1.7) * depthK); }
    }

    // ---------------------------------------------------------------- elephant_stomp

    /** elephant_stomp: a crown of water thrown up at each front foot, and ink cracks under them. */
    static void stomp(SpellFx fx, FxCanvas c) {
        float a = c.age, s = c.size();
        int seed = c.style(), life = Math.max(1, fx.life());
        float k = clamp(a / life, 0, 1);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 foot = c.local(side * 0.6, 0, 0);
            Vec3 fg = c.onGround(foot, 0);
            for (int i = 0; i < 11; i++) {
                double ang = (i / 11.0) * 6.2832 + hash(seed + side, i) * 0.4;
                Vec3 out = v(Math.cos(ang), 0, Math.sin(ang));
                double sp = 1.4 + 1.6 * hash(seed + side, 20 + i), up = 1.2 + 1.0 * hash(seed + side, 40 + i);
                double t1 = Math.min(1, a / life * 1.3), t0 = Math.max(0, t1 - 0.18);
                if (t1 <= 0.02) continue;
                Vec3 p0 = fg.add(out.scale(sp * t0 * 0.6 * s * 1.6)).add(0, (up * t0 - 2.2 * t0 * t0) * s * 1.6, 0);
                Vec3 p1 = fg.add(out.scale(sp * t1 * 0.6 * s * 1.6)).add(0, (up * t1 - 2.2 * t1 * t1) * s * 1.6, 0);
                c.ribbon(Layer.GLOW, p0, p1, 0.13f * s, 0.05f * s, argb(0.7f * (1 - k), WATER_FOAM), argb(0.5f * (1 - k), WATER_MID));
            }
            for (int i = 0; i < 6; i++) {
                double ang = hash(seed + side, 60 + i) * 6.2832, ln = (0.6 + 0.8 * hash(seed + side, 70 + i)) * smooth(a / 3);
                Vec3 prev = c.onGround(foot, 0.03f);
                for (int j = 1; j <= 3; j++) {
                    double aj = ang + 0.3 * (hash(i, j) - 0.5);
                    Vec3 q = c.onGround(foot.add(Math.cos(aj) * ln * j / 3, 0, Math.sin(aj) * ln * j / 3), 0.03f);
                    int col = argb(0.85f * (1 - k * 0.7f), INK_DEEP);
                    c.ribbon(Layer.INK, prev, q, 0.1f * (1 - j / 4f), 0.1f * (1 - (j + 1) / 4f), col, col);
                    prev = q;
                }
            }
        }
    }

    // ---------------------------------------------------------------- shadow travel

    private static final Map<Integer, ArrayDeque<Vec3>> HIST = new HashMap<>();
    private static final Map<Integer, Integer> HIST_T = new HashMap<>();

    /** Where a shape has been, one entry per tick (newest first), for wakes. */
    private static ArrayDeque<Vec3> history(SpellFx fx, Vec3 world, int keep) {
        if (HIST.size() > 64) { HIST.clear(); HIST_T.clear(); }
        ArrayDeque<Vec3> h = HIST.computeIfAbsent(fx.getId(), k -> new ArrayDeque<>());
        int t = fx.tickCount;
        Integer last = HIST_T.get(fx.getId());
        if (last == null || last != t) {
            HIST_T.put(fx.getId(), t);
            h.addFirst(world);
            while (h.size() > keep) h.removeLast();
        }
        return h;
    }

    static void forget(int id) {
        HIST.remove(id);
        HIST_T.remove(id);
    }

    /** st_pool: the shadow the caster travels in, with a wake of ink behind it; ink climbs the body while sinking. */
    static void stPool(SpellFx fx, FxCanvas c) {
        follow = true;
        try {
            stPoolDraw(fx, c);
        } finally {
            follow = false;
        }
    }

    private static void stPoolDraw(SpellFx fx, FxCanvas c) {
        float a = c.age, R = c.size();
        int seed = c.style();
        Entity e = fx.follow();
        ArrayDeque<Vec3> hist = history(fx, c.world, 14);
        float alpha = clamp(a / 3, 0, 1);
        List<Vec3> hp = new ArrayList<>(hist);
        record W(Vec3 p, double r, int seed) {}
        List<W> wake = new ArrayList<>();
        for (int i = 1; i < hp.size(); i++) {
            Vec3 p = hp.get(i).subtract(c.world);
            double k = i / (double) hp.size();
            wake.add(new W(p, R * 0.7 * (1 - k * 0.85), seed + i)); // keeps the height it was left at (steps)
        }
        Vec3 vel = hp.size() > 2 ? c.world.subtract(hp.get(2)) : Vec3.ZERO;
        double ang = Math.atan2(vel.z, vel.x), st = Math.min(0.45, vel.length() * 0.6);
        double r = R * smooth(a / 6);
        for (W w : wake) blobShape(c, w.p, w.r, w.seed, 0.2, ang, 0, Pass.RIM, alpha * 0.7f, 14);
        blobShape(c, Vec3.ZERO, r, seed, 0.3, ang, st, Pass.RIM, alpha, 40);
        for (W w : wake) blobShape(c, w.p, w.r, w.seed, 0.2, ang, 0, Pass.INK, alpha * 0.85f, 14);
        blobShape(c, Vec3.ZERO, r, seed, 0.3, ang, st, Pass.INK, alpha, 40);
        if (r > 0.2) sheen(c, r * 0.9, seed, 0.3, ang, st, alpha, false);
        if (a < 14 && e != null) {
            float up = smooth(a / 5) * (1 - smooth((a - 7) / 7));
            for (int i = 0; i < 7; i++) {
                double th = i / 7.0 * 6.2832 + 0.4 * hash(seed, i);
                Vec3 b = ground(c, v(Math.cos(th) * 0.36, 0, Math.sin(th) * 0.3), 0.02f);
                double h = e.getBbHeight() * (0.5 + 0.4 * hash(seed, 9 + i)) * up;
                if (h > 0.05) c.ribbon(Layer.INK, b, b.add(-Math.cos(th) * 0.12, h, -Math.sin(th) * 0.1), 0.2f, 0.02f, argb(0.92f, INK_DEEP), argb(0.85f, c.pal.dark()));
            }
        }
    }

    /** st_rise: coming back up: the ink pours off the body into a pool that closes. */
    static void stRise(SpellFx fx, FxCanvas c) {
        follow = true;
        try {
            stRiseDraw(fx, c);
        } finally {
            follow = false;
        }
    }

    private static void stRiseDraw(SpellFx fx, FxCanvas c) {
        float a = c.age, R = c.size();
        int seed = c.style(), life = Math.max(8, fx.life());
        Entity e = fx.follow();
        double r = R * (1 - smooth((a - 6) / (life - 6.0)));
        if (r > 0.05) {
            blobShape(c, Vec3.ZERO, r, seed, 0.3, 0, 0.1, Pass.RIM, 1, 36);
            blobShape(c, Vec3.ZERO, r, seed, 0.3, 0, 0.1, Pass.INK, 1, 36);
        }
        if (e == null) return;
        float down = smooth(a / 9);
        for (int i = 0; i < 9; i++) {
            double th = i / 9.0 * 6.2832 + 0.4 * hash(seed, i), top = e.getBbHeight() * (0.95 - 0.15 * hash(seed, 20 + i)) * (1 - down);
            Vec3 b = ground(c, v(Math.cos(th) * 0.38, 0, Math.sin(th) * 0.3), 0.02f);
            if (top > 0.05) c.ribbon(Layer.INK, b.add(0, top, 0), b, 0.05f, 0.22f, argb(0.85f, c.pal.dark()), argb(0.92f, INK_DEEP));
            double dt = a - 3 - hash(seed, 40 + i) * 4;
            if (dt > 0 && dt < 8) c.billboard(Layer.INK, b.add(0.1 * Math.cos(th), Math.max(0.05, e.getBbHeight() * 0.6 - 0.04 * dt * dt), 0.1 * Math.sin(th)), 0.05f, 45, argb(0.9f, INK_DEEP));
        }
    }
}
