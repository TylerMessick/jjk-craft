package com.tylermessick.jjkcraft.client.spell.blood;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.blood.BmFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Random;

import static com.tylermessick.jjkcraft.client.spell.blood.Vol.argb;

/**
 * Blood Manipulation's shapes. Palette (Design tab): blood #7A0010 with the highlight #FF2A3D, deep #3A0008, and a wet
 * specular dot on every blood mesh. Blood is drawn as shaded volume on the alpha layer (it is liquid, not light); only
 * pressure shine, the muzzle ring's edge and the specular dots go on the additive layer, kept well off white.
 */
public final class BloodKinds {
    private BloodKinds() {}

    static final int DEEP = 0x3A0008, BLOOD = 0x7A0010, HI = 0xFF2A3D, PINK = 0xFF6A7A, SPEC = 0xFFC8CE;

    public static void register() {
        SpellKinds.register(BmFx.BALL, BloodKinds::ball);
        SpellKinds.register(BmFx.BEAM, BloodKinds::beam);
        SpellKinds.register(BmFx.MUZZLE, BloodKinds::muzzle);
        SpellKinds.register(BmFx.SPLASH, BloodKinds::splash);
        SpellKinds.register(BmFx.DISC, BloodKinds::disc);
        SpellKinds.register(BmFx.SCALE, BloodKinds::scale);
        SpellKinds.register(BmFx.ORB, BloodKinds::orb);
        SpellKinds.register(BmFx.SHRAPNEL, BloodKinds::shrapnel);
    }

    static Vol.Paint wet(FxCanvas c, float a) {
        return Vol.wet(DEEP, BLOOD, HI, a, c.cam, Vec3.ZERO);
    }

    // ---------------------------------------------------------------- Piercing Blood

    /**
     * The blood between the palms. At a low charge it is a loose, wobbling mass fed by streams curling in from both
     * palms; as the charge rises it shrinks and darkens into a hard, dense sphere with a pressure shine and a thin
     * crimson shell that shivers. On the thrust (style 1) it rides forward with the hands.
     */
    static void ball(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        Vol.Q q = Vol.of(c);
        float k = Mth.clamp(fx.size(), 0, 1);
        Vec3[] f = Vol.body(e, c.partial);
        double s = e.getScale();
        double fwd = fx.style() == 1 ? 0.62 : 0.46;
        Vec3 at = Vol.at(f, s, 0, 1.28, fwd);
        float t = c.age;
        double r = (0.2 - 0.09 * k) * s;
        // the loose mass: an ellipsoid that wobbles on three axes, tighter as it compresses
        double wob = 0.22 * (1 - k) + 0.03;
        Vec3 ax = new Vec3(1 + wob * Math.sin(t * 0.9), 0, 0), ay = new Vec3(0, 1 + wob * Math.sin(t * 1.3 + 1), 0), az = new Vec3(0, 0, 1 + wob * Math.sin(t * 0.7 + 2));
        Vol.ellipsoid(q, Layer.GLOW, at, ax, ay, az, r, 14, wet(c, 0.95f));
        // the dense core shows through once it is compressed
        if (k > 0.35f) Vol.sphere(q, Layer.GLOW, at, r * 0.7, 10, Vol.flat(DEEP, 0.9f * (k - 0.35f) / 0.65f, 0.4f));
        // a shivering crimson shell around the hard ball
        if (k > 0.5f) {
            float sh = (k - 0.5f) * 2;
            Vol.sphere(q, Layer.GLOW, at, r * (1.25 + 0.04 * Math.sin(t * 5)), 12, (n, u, v) -> argb(0.22f * sh * Vol.lit(n, 0.3f), HI));
            Vol.blob(q, Layer.HOT, at, r * 0.55, argb(0.45f * sh, HI), argb(0, BLOOD), 10, 0, 0);
        }
        Vol.wetDot(q, at, r, SPEC, 0.7f);
        // streams of blood curling in from each palm, fewer and tighter as it compresses
        for (int side = -1; side <= 1; side += 2) {
            Vec3 palm = Vol.at(f, s, side * 0.32, 1.22, fwd - 0.05);
            int n = 7;
            Vec3[] pts = new Vec3[n];
            double[] w = new double[n];
            int[] col = new int[n];
            for (int i = 0; i < n; i++) {
                double u = i / (n - 1.0);
                double sw = Math.sin(u * Math.PI) * (0.08 + 0.06 * (1 - k));
                double ph = t * 0.6 + side;
                Vec3 p = palm.lerp(at, u).add(f[1].scale(sw * Math.cos(ph + u * 6))).add(f[2].scale(sw * Math.sin(ph + u * 6)));
                pts[i] = p;
                w[i] = (0.05 - 0.03 * u) * s * (1 - 0.5 * k);
                col[i] = argb(0.9f, Pal.lerp(BLOOD, HI, (float) u * 0.4f));
            }
            Vol.strip(q, Layer.GLOW, pts, w, col);
        }
        // full charge: a pulse ring around the ball every few ticks
        if (k >= 0.999f) {
            float ph = (t % 6) / 6f;
            Vol.torus(q, Layer.GLOW, at, c.cam.subtract(at), r * (1.3 + ph * 1.2), r * 0.08, 18, 4, 0, (n, u, v) -> argb(0.5f * (1 - ph), HI));
        }
    }

    /**
     * The beam: a dense, nearly opaque core of compressed blood (a shaded tube) inside a translucent crimson sheath, a
     * thin pressure shine running down the middle, and a spiral of spray peeling off near the muzzle. It reaches its full
     * length in two ticks, holds, then thins and drips away.
     */
    static void beam(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float len = c.len(), r = c.size(), t = c.age;
        float head = len * Mth.clamp(t / 2f, 0.05f, 1f);
        float thin = 1f - (float) Math.pow(Mth.clamp((t - 3) / Math.max(1f, fx.life() - 3), 0, 1), 1.4);
        if (thin <= 0.01f) return;
        Vec3 dir = c.fwd(), end = dir.scale(head);
        int segs = Math.max(4, (int) (head / 1.5f));
        Vec3[] pts = new Vec3[segs + 1];
        double[] core = new double[segs + 1], sheath = new double[segs + 1];
        for (int i = 0; i <= segs; i++) {
            double u = i / (double) segs;
            pts[i] = dir.scale(head * u);
            double taper = (u < 0.03 ? 0.6 + u / 0.03 * 0.4 : 1) * (u > 0.97 ? 1 - (u - 0.97) / 0.03 * 0.6 : 1);
            core[i] = r * 0.42 * thin * taper;
            sheath[i] = r * thin * taper * (1 + 0.12 * Math.sin(u * 40 - t * 3));
        }
        Vol.tube(q, Layer.GLOW, pts, core, 7, (n, u, v) -> argb(0.97f, Pal.shade(Pal.lerp(DEEP, BLOOD, Vol.lit(n, 0.2f)), 1.0f)));
        Vol.tube(q, Layer.GLOW, pts, sheath, 8, (n, u, v) -> argb(0.32f * thin, Pal.lerp(BLOOD, HI, Vol.lit(n, 0.3f))));
        c.ribbon(Layer.HOT, Vec3.ZERO.add(dir.scale(0.2)), end, r * 0.22f * thin, r * 0.12f * thin, argb(0.55f * thin, HI), argb(0.3f * thin, PINK));
        // a spiral of spray peeling off the first few blocks
        Vec3[] b = Vol.basis(dir);
        for (int i = 0; i < 18; i++) {
            double u = i / 18.0 * Math.min(6, head);
            double a = u * 2.4 + t * 0.8;
            double rr = r * (1.1 + u * 0.25) * thin;
            Vec3 p = dir.scale(u).add(b[0].scale(Math.cos(a) * rr)).add(b[1].scale(Math.sin(a) * rr));
            Vec3 p2 = p.add(dir.scale(0.35));
            c.ribbon(Layer.GLOW, p, p2, 0.05f * thin, 0.01f, argb(0.85f * thin, BLOOD), argb(0, HI));
        }
        // after the shot, drops fall from the line
        if (t > 3) {
            Random rnd = new Random(fx.getId() * 31L);
            float dt = t - 3;
            for (int i = 0; i < 16; i++) {
                double u = rnd.nextDouble() * head;
                Vec3 p = dir.scale(u).add(0, -0.04 * dt * dt * (0.6 + rnd.nextDouble()), 0);
                Vol.sphere(q, Layer.GLOW, p, 0.04 + 0.03 * rnd.nextDouble(), 6, wet(c, 0.9f * thin));
            }
        }
    }

    /** Sonic ring at the muzzle: two thick crimson rings racing out along the beam with a pale edge, and a mist cone. */
    static void muzzle(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float p = c.progress(), s = c.size();
        Vec3 d = c.fwd();
        for (int k = 0; k < 2; k++) {
            float pk = Mth.clamp(p * 1.3f - k * 0.25f, 0, 1);
            if (pk <= 0 || pk >= 1) continue;
            float e = 1 - (1 - pk) * (1 - pk);
            double R = s * (0.25 + 1.2 * e), rr = s * 0.09 * (1 - pk * 0.6);
            Vec3 at = d.scale(0.2 + 1.6 * e + k * 0.5);
            float a = 1 - pk;
            Vol.torus(q, Layer.GLOW, at, d, R, rr, 22, 5, 0, (n, u, v) -> argb(0.75f * a, Pal.lerp(BLOOD, HI, Vol.lit(n, 0.4f))));
            Vol.torus(q, Layer.HOT, at, d, R, rr * 0.35, 22, 3, 0, (n, u, v) -> argb(0.4f * a, PINK));
        }
        Vec3[] b = Vol.basis(d);
        Random rnd = new Random(fx.getId());
        for (int i = 0; i < 12; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, rr = s * (0.4 + rnd.nextDouble() * 0.6) * p;
            Vec3 at = d.scale(0.3 + p * 1.2 * rnd.nextDouble()).add(b[0].scale(Math.cos(a) * rr)).add(b[1].scale(Math.sin(a) * rr));
            Vol.blob(q, Layer.GLOW, at, 0.14 * s * (0.5 + p), argb(0.35f * (1 - p), BLOOD), argb(0, BLOOD), 8, 0.2f, i);
        }
    }

    /** A spray of blood: drops thrown in a cone along dir that fall, streaks behind them, and a wet splat at the root. */
    static void splash(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        Random rnd = new Random(fx.getId() * 7919L);
        float p = c.progress(), s = c.size(), t = c.age;
        Vec3 d = c.fwd();
        Vec3[] b = Vol.basis(d);
        float a = 1 - p * p;
        for (int i = 0; i < 22; i++) {
            Vec3 v = d.scale(0.5 + rnd.nextDouble()).add(b[0].scale(rnd.nextGaussian() * 0.45)).add(b[1].scale(rnd.nextGaussian() * 0.45)).normalize();
            double sp = s * (0.12 + rnd.nextDouble() * 0.16);
            Vec3 pos = v.scale(sp * t).add(0, -0.025 * t * t, 0);
            Vec3 prev = v.scale(sp * Math.max(0, t - 1.5)).add(0, -0.025 * Math.max(0, t - 1.5) * Math.max(0, t - 1.5), 0);
            double r = 0.035 + rnd.nextDouble() * 0.05;
            Vol.sphere(q, Layer.GLOW, pos, r, 6, wet(c, 0.95f * a));
            c.ribbon(Layer.GLOW, prev, pos, (float) r * 1.4f, (float) r * 1.8f, argb(0, BLOOD), argb(0.8f * a, BLOOD));
        }
        // the splat: a wobbling crimson crown at the root
        double cr = s * 0.35 * Math.min(1, t / 3);
        Vol.torus(q, Layer.GLOW, Vec3.ZERO, d, cr, cr * 0.25, 14, 4, 0, (n, u, v) -> argb(0.8f * (1 - p), Pal.lerp(DEEP, HI, Vol.lit(n, 0.25f))));
    }

    // ---------------------------------------------------------------- Slicing Exorcism

    /**
     * A thick blood disk spinning flat-ish along its flight: a heavy outer rim (a torus), a second rim inside it, a
     * translucent membrane between, serrated teeth riding the edge, and spray thrown off the trailing side. Tilted
     * opposite ways for the two hands.
     */
    static void disc(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), t = c.age;
        Vec3 d = c.fwd(), right = c.right();
        double tilt = (fx.style() == 0 ? 1 : -1) * Math.toRadians(22);
        Vec3 axis = Vol.rot(c.up(), d, tilt);
        double spin = t * 0.9 * (fx.style() == 0 ? 1 : -1);
        float in = Mth.clamp(t / 3f, 0, 1);
        double RR = R * (0.6 + 0.4 * in);
        Vol.torus(q, Layer.GLOW, Vec3.ZERO, axis, RR, RR * 0.17, 28, 6, spin, wet(c, 0.97f));
        Vol.torus(q, Layer.GLOW, Vec3.ZERO, axis, RR * 0.62, RR * 0.09, 20, 5, -spin * 1.3, wet(c, 0.92f));
        // membrane: a ring of translucent quads between the rims, slightly cupped
        Vec3[] b = Vol.basis(axis);
        int seg = 24;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg + spin, a1 = Math.PI * 2 * (i + 1) / seg + spin;
            Vec3 d0 = b[0].scale(Math.cos(a0)).add(b[1].scale(Math.sin(a0))), d1 = b[0].scale(Math.cos(a1)).add(b[1].scale(Math.sin(a1)));
            float shade = 0.5f + 0.5f * (float) Math.max(0, Math.cos(a0 * 3));
            c.quad(Layer.GLOW, d0.scale(RR * 0.2).add(axis.scale(RR * 0.06)), d1.scale(RR * 0.2).add(axis.scale(RR * 0.06)), d1.scale(RR * 0.86), d0.scale(RR * 0.86),
                    argb(0.42f, Pal.lerp(DEEP, BLOOD, shade)));
            // serrated teeth on the edge, swept back against the spin
            if (i % 2 == 0) {
                Vec3 root0 = d0.scale(RR * 1.1), root1 = d1.scale(RR * 1.1);
                Vec3 tip = d0.lerp(d1, 0.1).normalize().scale(RR * 1.38).subtract(d1.subtract(d0).normalize().scale(RR * 0.12 * (fx.style() == 0 ? 1 : -1)));
                c.quad(Layer.GLOW, root0, root1, tip, tip, argb(0.95f, Pal.lerp(BLOOD, HI, shade)));
            }
        }
        // a spinning highlight and the wet dot on the near rim
        Vec3 hl = Vol.rot(b[0], axis, spin * 1.0).scale(RR);
        Vol.wetDot(q, hl, RR * 0.17, SPEC, 0.6f);
        // spray off the trailing edge, back along the path
        Random rnd = new Random(fx.getId());
        for (int i = 0; i < 10; i++) {
            double a = rnd.nextDouble() * Math.PI * 2 + spin;
            Vec3 edge = b[0].scale(Math.cos(a) * RR).add(b[1].scale(Math.sin(a) * RR));
            double back = 0.3 + rnd.nextDouble() * 1.4;
            Vec3 tail = edge.subtract(d.scale(back)).add(0, -0.05 * back * back, 0);
            c.ribbon(Layer.GLOW, edge, tail, 0.06f, 0.01f, argb(0.75f * in, BLOOD), argb(0, DEEP));
        }
    }

    // ---------------------------------------------------------------- Flowing Red Scale

    /** Vein paths over the body (x right, y up, z forward, blocks for a 1.8-block body): arms, neck, temples, chest. */
    static final double[][][] VEINS = {
            {{-0.36, 1.38, 0.08}, {-0.39, 1.2, 0.1}, {-0.37, 1.02, 0.11}, {-0.4, 0.86, 0.1}, {-0.38, 0.74, 0.12}},
            {{0.36, 1.38, 0.08}, {0.4, 1.22, 0.1}, {0.37, 1.04, 0.11}, {0.39, 0.88, 0.1}, {0.37, 0.75, 0.12}},
            {{-0.34, 1.3, 0.14}, {-0.3, 1.12, 0.14}, {-0.33, 0.96, 0.15}},
            {{0.34, 1.3, 0.14}, {0.31, 1.13, 0.14}, {0.34, 0.97, 0.15}},
            {{-0.06, 1.42, 0.13}, {-0.1, 1.5, 0.12}, {-0.14, 1.6, 0.2}, {-0.2, 1.72, 0.22}},
            {{0.06, 1.42, 0.13}, {0.1, 1.5, 0.12}, {0.15, 1.6, 0.2}, {0.2, 1.74, 0.22}},
            {{-0.18, 1.36, 0.14}, {-0.1, 1.22, 0.14}, {-0.14, 1.06, 0.14}},
            {{0.18, 1.36, 0.14}, {0.11, 1.24, 0.14}, {0.15, 1.08, 0.14}},
    };

    /**
     * Flowing Red Scale on the body: a red flush over the skin (a close-fitting shell of the body's parts), dark veins
     * that climb the arms, neck and temples over the first beat and throb with every heartbeat, and a dark red vapor
     * rising off the shoulders. All of it in the body's own frame, so it turns with the caster.
     */
    static void scale(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        Vol.Q q = Vol.of(c);
        Vec3[] f = Vol.body(e, c.partial);
        double s = e.getBbHeight() / 1.8;
        float t = c.age, life = Math.max(1, fx.life());
        float grow = Mth.clamp(t / 8f, 0, 1), out = Mth.clamp((life - t) / 10f, 0, 1);
        float beat = (float) Math.pow(Math.max(0, Math.sin(t * Math.PI * 2 / 16)), 6);
        float a = grow * out;
        if (a <= 0) return;
        boolean self = e == net.minecraft.client.Minecraft.getInstance().player && !c.camera.isDetached();
        if (!self) {
            // the flush: translucent red parts just over the skin
            int flush = argb((0.16f + 0.08f * beat) * a, HI);
            box(c, f, s, -0.25, 0.75, -0.13, 0.25, 1.5, 0.13, flush);
            box(c, f, s, -0.255, 1.5, -0.255, 0.255, 2.0, 0.255, argb((0.12f + 0.06f * beat) * a, HI));
            box(c, f, s, -0.5, 0.72, -0.13, -0.25, 1.5, 0.13, flush);
            box(c, f, s, 0.25, 0.72, -0.13, 0.5, 1.5, 0.13, flush);
            // veins
            for (double[][] v : VEINS) {
                int n = v.length;
                float reach = grow * (n - 1);
                for (int i = 0; i < n - 1; i++) {
                    float seg = Mth.clamp(reach - i, 0, 1);
                    if (seg <= 0) break;
                    Vec3 p0 = Vol.at(f, s, v[i][0], v[i][1], v[i][2]);
                    Vec3 p1 = p0.lerp(Vol.at(f, s, v[i + 1][0], v[i + 1][1], v[i + 1][2]), seg);
                    c.ribbon(Layer.GLOW, p0, p1, 0.035f * (float) s, 0.025f * (float) s, argb(0.95f * a, DEEP), argb(0.95f * a, BLOOD));
                    if (beat > 0.05f) c.ribbon(Layer.HOT, p0, p1, 0.02f * (float) s, 0.015f * (float) s, argb(0.5f * beat * a, HI), argb(0.4f * beat * a, HI));
                }
            }
        }
        // the vapor: dark red wisps curling up off both shoulders and the head
        Random rnd = new Random(fx.getId() * 13L);
        for (int i = 0; i < 14; i++) {
            double side = (i % 3 - 1) * 0.3;
            float ph = ((t * 0.04f + rnd.nextFloat()) % 1f);
            Vec3 base = Vol.at(f, s, side + rnd.nextGaussian() * 0.06, 1.45 + (i % 3 == 1 ? 0.35 : 0), rnd.nextGaussian() * 0.06);
            Vec3 p = base.add(0, ph * 0.9 * s, 0).add(f[0].scale(Math.sin(ph * 6 + i) * 0.08)).add(f[2].scale(Math.cos(ph * 5 + i) * 0.08));
            float fa = (float) Math.sin(ph * Math.PI) * a;
            Vol.blob(q, Layer.GLOW, p, (0.07 + ph * 0.12) * s, argb(0.4f * fa, Pal.lerp(BLOOD, DEEP, ph)), argb(0, DEEP), 9, 0.25f, i);
        }
    }

    private static void box(FxCanvas c, Vec3[] f, double s, double x0, double y0, double z0, double x1, double y1, double z1, int argb) {
        Vec3[] p = new Vec3[8];
        for (int i = 0; i < 8; i++) p[i] = Vol.at(f, s, (i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1);
        int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
        for (int[] fc : faces) c.quad(Layer.GLOW, p[fc[0]], p[fc[1]], p[fc[2]], p[fc[3]], argb);
    }

    // ---------------------------------------------------------------- Supernova

    /**
     * One orb of the ring: a heavy, wet sphere of blood that stretches a little along its path, trails droplets, is
     * joined to the next orb by a thin thread of blood, and swells and reddens in the last beat before the burst.
     */
    static void orb(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof Entity e)) return;
        Vec3 tgt = fx.target();
        int n = tgt == null ? 6 : Math.max(1, (int) Math.round(tgt.x));
        float R = tgt == null ? 2.1f : (float) tgt.y;
        int orbitT = Math.max(1, (int) c.len());
        float t = c.age, sc = e instanceof LivingEntity le ? le.getScale() : 1;
        int i = fx.style();
        Vec3 p = BmFx.orbit(i, n, t, R, orbitT, sc), prev = BmFx.orbit(i, n, t - 1, R, orbitT, sc), next = BmFx.orbit((i + 1) % n, n, t, R, orbitT, sc);
        Vol.Q q = Vol.of(c);
        float form = Mth.clamp(t / 5f, 0, 1);
        float pre = t > orbitT - 6 ? Mth.clamp((t - (orbitT - 6)) / 6f, 0, 1) : 0;
        double r = c.size() * (0.4 + 0.6 * form) * (1 + 0.35 * pre);
        Vec3 vel = p.subtract(prev);
        Vec3 ax = vel.lengthSqr() > 1e-6 ? vel.normalize() : new Vec3(1, 0, 0);
        Vec3[] b = Vol.basis(ax);
        double stretch = 1 + Math.min(0.35, vel.length() * 0.8);
        Vol.ellipsoid(q, Layer.GLOW, p, ax.scale(stretch), b[0].scale(1 / Math.sqrt(stretch)), b[1].scale(1 / Math.sqrt(stretch)), r, 14, wet(c, 0.97f));
        if (pre > 0) Vol.blob(q, Layer.HOT, p, r * (0.9 + pre * 0.5), argb(0.35f * pre, HI), argb(0, BLOOD), 12, 0, 0);
        Vol.wetDot(q, p, r, SPEC, 0.75f);
        // droplets trailing behind
        for (int k = 1; k <= 4; k++) {
            Vec3 d = BmFx.orbit(i, n, t - k * 0.9f, R, orbitT, sc);
            Vol.sphere(q, Layer.GLOW, d.add(0, -0.03 * k, 0), r * (0.35 - k * 0.06), 6, wet(c, 0.9f * form));
        }
        // the thread to the next orb, sagging a little
        int m = 6;
        Vec3[] pts = new Vec3[m + 1];
        double[] w = new double[m + 1];
        int[] col = new int[m + 1];
        for (int k = 0; k <= m; k++) {
            double u = k / (double) m;
            pts[k] = p.lerp(next, u).add(0, -Math.sin(u * Math.PI) * 0.12, 0);
            w[k] = 0.025 * sc * (0.6 + 0.4 * Math.sin(u * Math.PI));
            col[k] = argb(0.6f * form * (1 - pre * 0.6f), BLOOD);
        }
        Vol.strip(q, Layer.GLOW, pts, w, col);
    }

    /**
     * An orb bursting: a crimson flash, a dozen hard shards of blood flying out radially (spikes with bright tips), and a
     * mist of fine blood rolling out and sinking.
     */
    static void shrapnel(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float p = c.progress(), reach = c.size(), t = c.age;
        Random rnd = new Random(fx.getId() * 977L);
        Vec3 out = c.fwd();
        if (t < 3) Vol.blob(q, Layer.HOT, Vec3.ZERO, 0.6 * (1 + t * 0.4), argb(0.5f * (1 - t / 3), HI), argb(0, BLOOD), 12, 0.15f, fx.getId());
        float e = 1 - (1 - p) * (1 - p) * (1 - p);
        for (int k = 0; k < 14; k++) {
            Vec3 d = out.scale(0.6).add(rnd.nextGaussian(), rnd.nextGaussian() * 0.5, rnd.nextGaussian()).normalize();
            double dist = reach * (0.55 + rnd.nextDouble() * 0.5) * e;
            Vec3 tip = d.scale(dist).add(0, -0.4 * p * p, 0);
            Vec3 tail = tip.subtract(d.scale(0.45 + 0.3 * rnd.nextDouble()));
            float a = 1 - p;
            Vol.cone(q, Layer.GLOW, tail, tip, 0.06, 0.0, 4, (n, u, v) -> argb(0.95f * a, Pal.lerp(DEEP, BLOOD, Vol.lit(n, 0.3f))));
            c.ribbon(Layer.HOT, tip.subtract(d.scale(0.15)), tip, 0.05f, 0.01f, argb(0.5f * a, HI), argb(0.2f * a, PINK));
        }
        for (int k = 0; k < 8; k++) {
            Vec3 d = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() * 0.3, rnd.nextGaussian()).normalize();
            Vec3 at = d.scale(reach * 0.35 * e).add(0, -0.3 * p, 0);
            Vol.blob(q, Layer.GLOW, at, 0.3 + p * 0.6, argb(0.32f * (1 - p), BLOOD), argb(0, DEEP), 10, 0.3f, k + fx.getId());
        }
    }
}
