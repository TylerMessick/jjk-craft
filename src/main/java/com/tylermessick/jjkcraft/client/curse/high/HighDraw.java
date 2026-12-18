package com.tylermessick.jjkcraft.client.curse.high;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Shapes for the Grade 2, Grade 1 and Special curses. Every shape follows the thing it belongs to: pools and fog hug
 * the terrain and stay at leg height, pulls spiral into their source, eruptions rise from the ground along the attack's
 * path, ropes sag between their two ends, a train runs on the rails it laid. Colours are each curse's own (from its
 * texture palette), never the technique palette. No flat thin rings, no screen-filling mists, HOT capped by FxCanvas.
 */
final class HighDraw {
    private HighDraw() {}

    static final Vec3 O = Vec3.ZERO, UP = new Vec3(0, 1, 0);

    static double hash(int a, int b) {
        int n = a * 374761393 + b * 668265263;
        n = (n ^ (n >>> 13)) * 1274126177;
        return ((n ^ (n >>> 16)) & 0xFFFF) / 65535.0;
    }

    static float frac(double x) {
        return (float) (x - Math.floor(x));
    }

    /** Ground point at horizontal offset (x, z) from the shape, lifted a little. */
    static Vec3 g(FxCanvas c, double x, double z, float lift) {
        return c.onGround(new Vec3(x, 0, z), lift);
    }

    /** A filled, terrain-hugging blob of irregular outline (fan of thin wedges), radius r. */
    static void blob(FxCanvas c, Layer l, float r, int segs, int seed, float wobble, float lift, int col) {
        Vec3 center = g(c, 0, 0, lift);
        Vec3 prev = null;
        for (int i = 0; i <= segs; i++) {
            double a = i * Math.PI * 2 / segs;
            double rr = r * (1 - wobble + wobble * (0.6 * hash(seed, i % segs) + 0.4 * Math.sin(a * 3 + seed)));
            Vec3 p = g(c, Math.cos(a) * rr, Math.sin(a) * rr, lift);
            if (prev != null) c.quad(l, center, center, p, prev, col);
            prev = p;
        }
    }

    /** A small cube centred at p with half size h. */
    static void box(FxCanvas c, Layer l, Vec3 p, double h, int col) {
        c.cube(l, p.subtract(h, h, h), p.add(h, h, h), col);
    }

    static void box(FxCanvas c, Layer l, Vec3 p, double hx, double hy, double hz, int col) {
        c.cube(l, p.subtract(hx, hy, hz), p.add(hx, hy, hz), col);
    }

    /** A tapering polyline of camera-facing ribbons through pts. */
    static void line(FxCanvas c, Layer l, Vec3[] pts, float w0, float w1, int c0, int c1) {
        for (int i = 0; i + 1 < pts.length; i++) {
            float a = i / (float) (pts.length - 1), b = (i + 1) / (float) (pts.length - 1);
            c.ribbon(l, pts[i], pts[i + 1], Mth.lerp(a, w0, w1), Mth.lerp(b, w0, w1),
                    blend(c0, c1, a), blend(c0, c1, b));
        }
    }

    static int blend(int a, int b, float t) {
        int aa = (a >>> 24) & 255, ab = (b >>> 24) & 255;
        int al = (int) Mth.lerp(t, aa, ab);
        return (al << 24) | Pal.lerp(a & 0xFFFFFF, b & 0xFFFFFF, t);
    }

    /** Dust puffs: soft small billboards (never large) at a point. */
    static void dust(FxCanvas c, Vec3 p, float size, float alpha, int col, int seed) {
        for (int k = 0; k < 3; k++) {
            Vec3 o = p.add((hash(seed, k) - 0.5) * size, hash(seed, k + 7) * size * 0.5, (hash(seed, k + 3) - 0.5) * size);
            c.billboard(Layer.GLOW, o, size * (0.4f + 0.3f * (float) hash(seed, k + 11)), (float) hash(seed, k) * 360, argb(alpha, col));
        }
    }

    /** Debris chunks flying out from origin along dir (or all round when dir is null) on gravity arcs. */
    static void debris(FxCanvas c, Vec3 at, Vec3 dir, int n, float speed, float t, float alpha, int col, int seed) {
        for (int k = 0; k < n; k++) {
            double a = hash(seed, k) * Math.PI * 2;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            if (dir != null) d = dir.scale(0.7).add(d.scale(0.5)).normalize();
            double v = speed * (0.5 + hash(seed, k + 20));
            double up = 0.25 + 0.3 * hash(seed, k + 40);
            Vec3 p = at.add(d.scale(v * t)).add(0, up * t * 2.2 - 0.5 * t * t * 1.4, 0);
            if (p.y < at.y - 0.3) continue;
            box(c, Layer.GLOW, p, 0.05 + 0.06 * hash(seed, k + 60), argb(alpha, col));
        }
    }

    // =============================================================================================== palettes
    static final int SMILE_INK = 0x0d0910, SMILE_GLINT = 0xffe9a8;
    static final int WATER_DEEP = 0x0c2a33, WATER_MID = 0x2f7f92, WATER_FOAM = 0xb8f6ff, TEAR = 0xc6fbff;
    static final int RUST = 0x87472a, EMBER = 0xffb35c, PHANTOM = 0x9db4ff, PHANTOM_HOT = 0xdce6ff;
    static final int MUD = 0x1a1210, MUD_MID = 0x3a2a20, THROAT = 0xbe1e28, FLESH = 0xa6776a;
    static final int DOLL_PINK = 0xff9fc8, PORC = 0xddd2bd, THREAD = 0xd8ecff, FOG = 0x9aa4b4;
    static final int CLAY = 0x876348, CLAY_HOT = 0xffa040, FIRE = 0xff7a1a, FIRE_HOT = 0xffd080;
    static final int ROT = 0x4f5a2a, SPORE = 0xd8e890, ROOT = 0x3a2819, GHOST = 0x8cffbe, GRAVE = 0x80838a;
    static final int LANTERN = 0xffb050, LANTERN_HOT = 0xffe0a0, GOLD = 0xf0d890, DUST = 0x8a8072;
    static final int[][] STYLE = {        // phase two palettes {dark, mid, light}
            {0x0e1a12, 0x3fbf7a, 0xb8ffd8},   // grave bloom: ghost green
            {0x2a0a00, 0xff7a1a, 0xffd08a},   // herald: lantern fire
            {0x0a1030, 0x4f7bff, 0xcfe0ff},   // conductor: station blue
            {0x120a1a, 0xc89a3a, 0xffe6a8},   // veil keeper: eye gold
            {0x1a0800, 0xff6a1a, 0xffc080}};  // wanderer: ember

    static int[] style(int s) {
        return STYLE[Mth.clamp(s, 0, STYLE.length - 1)];
    }

    // =============================================================================================== Smile Curse / blinks
    /** An afterimage where something stepped out of the world: horizontal smears of ink up its height that stretch and
     * thin; style 1 (arrival) adds the grin glinting first; 2 a thread-grey tailor; 3 the conductor's dash streaked to its target. */
    static void smear(SpellFx fx, FxCanvas c) {
        float p = Math.min(1, c.age / 14f), h = Math.max(1, c.len()), w = c.size();
        int ink = c.style() == 2 ? 0x2a2a34 : c.style() == 3 ? 0x101a40 : SMILE_INK;
        Vec3 shift = c.style() == 3 && fx.target() != null ? fx.target().subtract(c.world) : Vec3.ZERO;
        for (int k = 0; k < 10; k++) {
            float y = h * (k + 0.5f) / 10;
            float spread = w * (0.5f + 1.6f * p) * (0.6f + 0.4f * (float) hash(fx.getId(), k));
            double drift = (hash(fx.getId(), k + 30) - 0.5) * p * 0.8;
            Vec3 a = new Vec3(-spread + drift, y, drift * 0.3), b = new Vec3(spread + drift, y, -drift * 0.3);
            c.ribbon(Layer.INK, a, b, 0.14f * (1 - p) + 0.03f, argb(0.75f * (1 - p), ink));
            if (c.style() == 3) {
                for (int s = 1; s <= 4; s++) {
                    Vec3 o = shift.scale(s / 5.0);
                    c.ribbon(Layer.HOT, a.add(o), b.add(o), 0.05f, argb(0.4f * (1 - p) * (1 - s / 5f), PHANTOM_HOT));
                }
            }
        }
        if (c.style() == 1) {
            // the grin arrives a beat before the body: a crescent of glinting teeth at head height
            float gy = h * 0.85f, a0 = (1 - p);
            for (int k = -4; k <= 4; k++) {
                double x = k * w * 0.11, y = gy + 0.02 * k * k;
                c.ribbon(Layer.HOT, new Vec3(x - 0.03, y, -w * 0.3), new Vec3(x + 0.03, y - 0.06, -w * 0.3), 0.06f, argb(0.85f * a0, SMILE_GLINT));
            }
        }
        if (c.style() == 2) {
            for (int k = 0; k < 4; k++) {
                double a = k * Math.PI / 2 + p;
                c.ribbon(Layer.HOT, new Vec3(Math.cos(a) * w, 0.1, Math.sin(a) * w), new Vec3(0, h * 0.7, 0), 0.02f, argb(0.6f * (1 - p), THREAD));
            }
        }
    }

    // =============================================================================================== ropes and hair
    /** A sagging rope from the shape to its target; style 1 is a wet rope of hair with drops shaking off. */
    static void rope(SpellFx fx, FxCanvas c) {
        Vec3 t = fx.target();
        if (t == null) return;
        Vec3 end = t.subtract(c.world);
        float len = (float) end.length(), f = c.fade();
        int n = 14;
        Vec3[] pts = new Vec3[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n;
            double sag = Math.sin(u * Math.PI) * Math.min(1.2, len * 0.1) * (0.8 + 0.2 * Math.sin(c.age * 0.4));
            pts[i] = end.scale(u).add(0, -sag, 0);
        }
        if (c.style() == 1) {
            line(c, Layer.INK, pts, c.size() * 2.2f, c.size() * 1.2f, argb(0.9f * f, 0x0b1311), argb(0.9f * f, 0x142420));
            for (int k = 0; k < 6; k++) {
                float u = frac(k / 6.0 + c.age * 0.05);
                Vec3 p = end.scale(u).add(0, -Math.sin(u * Math.PI) * Math.min(1.2, len * 0.1) - frac(c.age * 0.1 + k * 0.3) * 0.5, 0);
                c.billboard(Layer.HOT, p, 0.04f, 0, argb(0.7f * f, TEAR));
            }
        } else {
            line(c, Layer.GLOW, pts, c.size() * 1.6f, c.size() * 1.6f, argb(0.95f * f, 0x6d5a36), argb(0.95f * f, 0xa38c5c));
            for (int i = 1; i < n; i += 2) c.ribbon(Layer.INK, pts[i], pts[i + 1], c.size() * 0.6f, argb(0.5f * f, 0x2b2216));
            // the noose at the end
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4, b = (k + 1) * Math.PI / 4;
                c.ribbon(Layer.GLOW, end.add(Math.cos(a) * 0.32, Math.sin(a) * 0.32 - 0.2, 0), end.add(Math.cos(b) * 0.32, Math.sin(b) * 0.32 - 0.2, 0), 0.08f, argb(0.95f * f, 0x8a7448));
            }
        }
    }

    // =============================================================================================== screams
    /** A cone of sound pushing out along the aim: partial ripples riding outward, streaks between them. Style 1 = doll pink. */
    static void wail(SpellFx fx, FxCanvas c) {
        int col = c.style() == 1 ? DOLL_PINK : WATER_FOAM, deep = c.style() == 1 ? 0x5a1a30 : WATER_MID;
        float f = c.fade(), len = Math.max(2, c.len());
        for (int k = 0; k < 4; k++) {
            float u = frac(c.age / 10f + k / 4f);
            double d = len * u, r = 0.2 + d * 0.65;
            int segs = 14;
            Vec3 prev = null;
            for (int i = 0; i <= segs; i++) {
                double a = -Math.PI * 0.6 + Math.PI * 1.2 * i / segs;
                Vec3 p = c.local(Math.sin(a) * r, Math.cos(a) * r * 0.7, d);
                if (prev != null) {
                    c.ribbon(Layer.GLOW, prev, p, 0.18f, argb(0.25f * f * (1 - u), deep));
                    c.ribbon(Layer.HOT, prev, p, 0.05f, argb(0.45f * f * (1 - u), col));
                }
                prev = p;
            }
        }
        for (int k = 0; k < 10; k++) {
            double a = hash(fx.getId(), k) * Math.PI * 2, s = 0.3 + 0.6 * hash(fx.getId(), k + 9);
            float u = frac(c.age / 8f + (float) hash(fx.getId(), k + 4));
            Vec3 a0 = c.local(Math.cos(a) * s * len * u * 0.6, Math.sin(a) * s * len * u * 0.4, len * u);
            Vec3 a1 = c.local(Math.cos(a) * s * len * (u + 0.15) * 0.6, Math.sin(a) * s * len * (u + 0.15) * 0.4, len * (u + 0.15));
            c.ribbon(Layer.HOT, a0, a1, 0.04f, argb(0.5f * f * (1 - u), col));
        }
    }

    // =============================================================================================== Bridge Weeper pool
    /** The flood of tears: an irregular terrain-hugging pool that spreads, deep at its middle, with ripples riding out
     * from where tears keep falling into it. */
    static void pool(SpellFx fx, FxCanvas c) {
        float grow = Mth.clamp(c.age / (fx.life() * 0.25f), 0, 1), f = c.fade();
        float r = c.size() * (0.25f + 0.75f * (1 - (1 - grow) * (1 - grow)));
        int id = fx.getId();
        blob(c, Layer.GLOW, r, 28, id, 0.18f, 0.03f, argb(0.45f * f, WATER_MID));
        blob(c, Layer.GLOW, r * 0.7f, 24, id + 1, 0.2f, 0.04f, argb(0.45f * f, WATER_DEEP));
        blob(c, Layer.INK, r * 0.35f, 18, id + 2, 0.25f, 0.05f, argb(0.55f * f, 0x05090b));
        for (int k = 0; k < 6; k++) {
            // tears falling into the pool, each sending a ripple out from where it lands
            double a = hash(id, k) * Math.PI * 2, d = r * 0.7 * hash(id, k + 5);
            float u = frac(c.age / 26f + (float) hash(id, k + 11));
            Vec3 land = g(c, Math.cos(a) * d, Math.sin(a) * d, 0.06f);
            if (u < 0.3f) {
                float fall = u / 0.3f;
                Vec3 p = land.add(0, 2.2 * (1 - fall), 0);
                c.ribbon(Layer.HOT, p, p.add(0, 0.25, 0), 0.05f, 0.01f, argb(0.7f * f, TEAR), argb(0, TEAR));
            } else {
                float rr = (u - 0.3f) / 0.7f * 1.6f;
                int segs = 16;
                Vec3 prev = null;
                for (int i = 0; i <= segs; i++) {
                    double b = i * Math.PI * 2 / segs;
                    Vec3 q = c.onGround(land.add(Math.cos(b) * rr, 0, Math.sin(b) * rr), 0.07f);
                    if (prev != null) c.ribbon(Layer.HOT, prev, q, 0.05f, argb(0.4f * f * (1 - (u - 0.3f) / 0.7f), WATER_FOAM));
                    prev = q;
                }
            }
        }
    }

    // =============================================================================================== rails and trains
    /** Rails laid along the ground ahead: two rails and sleepers that light up from the near end, a pulse running out
     * along them. Style 0 = the centipede's rust and lamp-amber, 1 = the conductor's phantom blue (and the line is
     * centred so the train crosses the target). */
    static void rails(SpellFx fx, FxCanvas c) {
        float f = c.fade(), len = Math.max(2, c.len()), gauge = c.size() * 0.5f;
        int hot = c.style() == 1 ? PHANTOM_HOT : EMBER, mid = c.style() == 1 ? PHANTOM : RUST;
        float lay = Mth.clamp(c.age / 8f, 0, 1);
        int n = (int) (len * 2);
        Vec3 fw = c.fwd(), rt = c.right();
        Vec3 pl = null, pr = null;
        for (int i = 0; i <= n * lay; i++) {
            double d = i * 0.5;
            Vec3 base = new Vec3(fw.x * d, 0, fw.z * d);
            Vec3 l = c.onGround(base.add(rt.scale(gauge)), 0.06f), r = c.onGround(base.subtract(rt.scale(gauge)), 0.06f);
            if (pl != null) {
                c.ribbon(Layer.HOT, pl, l, 0.06f, argb(0.6f * f, hot));
                c.ribbon(Layer.HOT, pr, r, 0.06f, argb(0.6f * f, hot));
            }
            if (i % 2 == 0) c.ribbon(Layer.GLOW, c.onGround(base.add(rt.scale(gauge * 1.5)), 0.04f), c.onGround(base.subtract(rt.scale(gauge * 1.5)), 0.04f), 0.16f, argb(0.5f * f, mid));
            pl = l;
            pr = r;
        }
        float pulse = frac(c.age / 12f) * len;
        Vec3 pb = new Vec3(fw.x * pulse, 0, fw.z * pulse);
        c.ribbon(Layer.HOT, c.onGround(pb.add(rt.scale(gauge * 1.6)), 0.1f), c.onGround(pb.subtract(rt.scale(gauge * 1.6)), 0.1f), 0.35f, argb(0.6f * f, hot));
    }

    /** A phantom train running along its rails: lit carriages trailing back from a headlamp, sparks at the wheels. */
    static void train(SpellFx fx, FxCanvas c) {
        float f = c.fade(), len = Math.max(4, c.len());
        Vec3 fw = new Vec3(c.fwd().x, 0, c.fwd().z).normalize(), rt = new Vec3(-fw.z, 0, fw.x);
        int cars = (int) (len / 3);
        for (int k = 0; k < cars; k++) {
            double z0 = -k * 3.0;
            Vec3 base = c.onGround(fw.scale(z0 - 1.4), 0f);
            // carriage body: translucent shell with a darker core so it reads as a volume
            obox(c, Layer.GLOW, base.add(0, 1.3, 0), fw, rt, 1.35, 1.1, 1.05, argb(0.22f * f, PHANTOM));
            box(c, Layer.INK, base.add(0, 1.3, 0), 0.7, 0.8, 0.7, argb(0.25f * f, 0x0a1030));
            for (int w = -1; w <= 1; w++) {
                Vec3 win = base.add(fw.scale(w * 0.8)).add(0, 1.6, 0);
                c.ribbon(Layer.HOT, win.add(rt.scale(1.12)), win.add(rt.scale(1.12)).add(0, 0.5, 0), 0.4f, argb(0.55f * f, PHANTOM_HOT));
                c.ribbon(Layer.HOT, win.subtract(rt.scale(1.12)), win.subtract(rt.scale(1.12)).add(0, 0.5, 0), 0.4f, argb(0.55f * f, PHANTOM_HOT));
            }
            for (int s = 0; s < 3; s++) {
                double u = hash(fx.getId() + k, (int) c.age + s);
                Vec3 sp = base.add(rt.scale(s % 2 == 0 ? 1 : -1)).add(fw.scale(-u * 2)).add(0, 0.1, 0);
                c.ribbon(Layer.HOT, sp, sp.add(fw.scale(-0.4)).add(0, 0.25 * u, 0), 0.03f, argb(0.7f * f, EMBER));
            }
        }
        Vec3 lamp = c.onGround(fw.scale(0.1), 1.6f);
        c.orb(lamp, 0.45f, PHANTOM_HOT, PHANTOM, f);
        c.beam(lamp, lamp.add(fw.scale(7)).add(0, -1.2, 0), 0.35f, PHANTOM_HOT, PHANTOM, 0.35f * f);
    }

    /** A box turned to a flat heading: half length hl along fw, half width hw along rt, half height hh. */
    static void obox(FxCanvas c, Layer l, Vec3 ctr, Vec3 fw, Vec3 rt, double hl, double hw, double hh, int col) {
        Vec3[] v = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            v[i] = ctr.add(fw.scale((i & 1) == 0 ? -hl : hl)).add(rt.scale((i & 2) == 0 ? -hw : hw)).add(0, (i & 4) == 0 ? -hh : hh, 0);
        }
        c.quad(l, v[0], v[1], v[3], v[2], col);
        c.quad(l, v[4], v[5], v[7], v[6], col);
        c.quad(l, v[0], v[1], v[5], v[4], col);
        c.quad(l, v[2], v[3], v[7], v[6], col);
        c.quad(l, v[0], v[2], v[6], v[4], col);
        c.quad(l, v[1], v[3], v[7], v[5], col);
    }

    /** The derailment: iron and earth thrown forward and up, sparks, dust settling. */
    static void derail(SpellFx fx, FxCanvas c) {
        float t = c.age / 6f, f = c.fade();
        debris(c, O, c.fwd(), 18, 1.3f, t, 0.9f * f, RUST, fx.getId());
        debris(c, O, c.fwd(), 14, 1.0f, t, 0.9f * f, MUD_MID, fx.getId() + 3);
        for (int k = 0; k < 12; k++) {
            double a = hash(fx.getId(), k + 80) * Math.PI - Math.PI / 2;
            Vec3 d = c.fwd().yRot((float) a).add(0, 0.6 * hash(fx.getId(), k + 90), 0).normalize();
            float u = Math.min(1, c.age / 10f);
            c.ribbon(Layer.HOT, d.scale(u * 1.6), d.scale(u * 2.2), 0.05f, 0.01f, argb(0.8f * (1 - u), EMBER), argb(0, EMBER));
        }
        for (int k = 0; k < 6; k++) dust(c, g(c, (hash(fx.getId(), k) - 0.5) * 3, (hash(fx.getId(), k + 1) - 0.5) * 3, 0.3f), 0.8f, 0.25f * f, DUST, fx.getId() + k);
    }

    // =============================================================================================== Well Mouth
    /** The well's pull: mud arms spiralling inward over the ground, a dark hole at the heart, pale hands sliding in. */
    static void vortex(SpellFx fx, FxCanvas c) {
        float r = c.size(), f = c.fade(), spin = c.age * 0.06f;
        blob(c, Layer.INK, r * 0.15f, 18, fx.getId(), 0.15f, 0.04f, argb(0.85f * f, 0x050203));
        blob(c, Layer.GLOW, r * 0.08f, 14, fx.getId() + 1, 0.2f, 0.05f, argb(0.5f * f, THROAT));
        for (int arm = 0; arm < 6; arm++) {
            Vec3 prev = null;
            for (int i = 0; i <= 16; i++) {
                float u = i / 16f;
                double rr = r * (0.25 + 0.75 * u), a = arm * Math.PI / 3 + spin + u * 2.4;
                Vec3 p = g(c, Math.cos(a) * rr, Math.sin(a) * rr, 0.05f);
                if (prev != null) c.ribbon(Layer.INK, prev, p, 0.5f * (1 - u) + 0.1f, argb(0.6f * f * (1 - u * 0.6f), MUD));
                prev = p;
            }
        }
        for (int k = 0; k < 7; k++) {
            float u = frac(c.age / 40f + (float) hash(fx.getId(), k));
            double rr = r * (1 - u) * 0.9 + 0.3, a = hash(fx.getId(), k + 7) * Math.PI * 2 + spin + (1 - u) * 2.4;
            Vec3 p = g(c, Math.cos(a) * rr, Math.sin(a) * rr, 0.05f);
            Vec3 in = new Vec3(-Math.cos(a), 0, -Math.sin(a));
            hand(c, p, in, 0.5f + 0.2f * (float) hash(fx.getId(), k + 3), (1 - u * u) * f, FLESH, 1f - u);
        }
    }

    /** A grasping hand at p reaching along dir, raised by rise (0 flat .. 1 up). */
    static void hand(FxCanvas c, Vec3 p, Vec3 dir, float s, float alpha, int col, float rise) {
        Vec3 d = new Vec3(dir.x, 0, dir.z);
        d = d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize();
        Vec3 sideV = new Vec3(-d.z, 0, d.x);
        Vec3 wrist = p.add(0, 0.05, 0), palm = wrist.add(d.scale(0.12 * s)).add(0, 0.35 * s * rise + 0.03, 0);
        c.ribbon(Layer.GLOW, wrist.add(0, -0.1, 0), palm, 0.16f * s, 0.2f * s, argb(alpha, Pal.shade(col, 0.6f)), argb(alpha, col));
        for (int k = 0; k < 4; k++) {
            Vec3 base = palm.add(sideV.scale((k - 1.5) * 0.07 * s));
            Vec3 knuckle = base.add(d.scale(0.12 * s)).add(0, 0.12 * s * rise, 0);
            Vec3 tip = knuckle.add(d.scale(0.1 * s)).add(0, -0.1 * s, 0);
            c.ribbon(Layer.GLOW, base, knuckle, 0.05f * s, argb(alpha, col));
            c.ribbon(Layer.GLOW, knuckle, tip, 0.045f * s, 0.03f * s, argb(alpha, col), argb(alpha, Pal.shade(col, 1.25f)));
        }
    }

    /** Mud closing round a victim's legs, dark fingers curling up toward the knees. */
    static void sink(SpellFx fx, FxCanvas c) {
        float f = c.fade(), w = Math.max(0.3f, c.size() * 0.7f), up = Math.min(1, c.age / 10f);
        blob(c, Layer.INK, w + 0.35f, 14, fx.getId(), 0.25f, 0.05f, argb(0.8f * f, MUD));
        for (int k = 0; k < 7; k++) {
            double a = k * Math.PI * 2 / 7 + hash(fx.getId(), k);
            Vec3 b = g(c, Math.cos(a) * w, Math.sin(a) * w, 0.02f);
            Vec3 m = b.add(-Math.cos(a) * 0.1, 0.35 * up, -Math.sin(a) * 0.1);
            Vec3 t = m.add(-Math.cos(a) * 0.2, (0.2 + 0.1 * Math.sin(c.age * 0.3 + k)) * up, -Math.sin(a) * 0.2);
            c.ribbon(Layer.INK, b, m, 0.1f, 0.07f, argb(0.9f * f, MUD), argb(0.9f * f, MUD_MID));
            c.ribbon(Layer.INK, m, t, 0.07f, 0.02f, argb(0.9f * f, MUD_MID), argb(0.6f * f, MUD_MID));
        }
    }

    // =============================================================================================== Doll Choir
    /** Pink threads winding up a listener's legs while the song holds them. */
    static void bind(SpellFx fx, FxCanvas c) {
        float f = c.fade(), w = Math.max(0.3f, c.size() * 0.6f), h = Math.min(1.1f, c.age / 12f * 1.1f);
        for (int s = 0; s < 3; s++) {
            Vec3 prev = null;
            for (int i = 0; i <= 20; i++) {
                float u = i / 20f;
                double a = s * Math.PI * 2 / 3 + u * 9 + c.age * 0.05;
                Vec3 p = new Vec3(Math.cos(a) * w * (1 - u * 0.2), u * h, Math.sin(a) * w * (1 - u * 0.2));
                if (prev != null) c.ribbon(Layer.HOT, prev, p, 0.035f, argb(0.7f * f, DOLL_PINK));
                prev = p;
            }
        }
    }

    /** The song: three ribbons waving from the choir to a listener, the wave travelling toward them. */
    static void song(SpellFx fx, FxCanvas c) {
        Vec3 t = fx.target();
        if (t == null) return;
        Vec3 end = t.subtract(c.world);
        Vec3 dir = end.normalize(), side = dir.cross(UP);
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up2 = side.cross(dir).normalize();
        float f = c.fade(), L = (float) end.length();
        for (int s = 0; s < 3; s++) {
            Vec3 prev = null;
            for (int i = 0; i <= 24; i++) {
                float u = i / 24f;
                double ph = u * L * 2.2 - c.age * 0.5 + s * 2.1;
                double amp = 0.25 * Math.sin(u * Math.PI);
                Vec3 p = end.scale(u).add(side.scale(Math.sin(ph) * amp)).add(up2.scale(Math.cos(ph) * amp * 0.6 + (s - 1) * 0.12));
                if (prev != null) {
                    c.ribbon(Layer.GLOW, prev, p, 0.12f, argb(0.25f * f, 0x5a1a30));
                    c.ribbon(Layer.HOT, prev, p, 0.035f, argb(0.6f * f, DOLL_PINK));
                }
                prev = p;
            }
        }
    }

    /** A little porcelain doll scuttling along the ground on its hands, head tilted, eyes lit. */
    static void doll(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        Vec3 fw = new Vec3(c.fwd().x, 0, c.fwd().z);
        fw = fw.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : fw.normalize();
        Vec3 rt = new Vec3(-fw.z, 0, fw.x);
        double bob = Math.abs(Math.sin(c.age * 0.9)) * 0.05;
        Vec3 body = new Vec3(0, 0.22 + bob, 0);
        box(c, Layer.GLOW, body, 0.12, 0.1, 0.16, argb(0.95f * f, PATCH[c.style() % 3]));
        Vec3 head = body.add(fw.scale(0.12)).add(0, 0.18, 0);
        box(c, Layer.GLOW, head, 0.11, argb(0.97f * f, PORC));
        for (int s = -1; s <= 1; s += 2) {
            Vec3 eye = head.add(fw.scale(0.115)).add(rt.scale(s * 0.05)).add(0, 0.02, 0);
            c.billboard(Layer.HOT, eye, 0.022f, 0, argb(0.9f * f, 0xd9f2ff));
            double sw = Math.sin(c.age * 0.9 + (s > 0 ? 0 : Math.PI)) * 0.08;
            Vec3 sh = body.add(rt.scale(s * 0.12)).add(fw.scale(0.08));
            c.ribbon(Layer.GLOW, sh, sh.add(fw.scale(0.1 + sw)).add(rt.scale(s * 0.06)).add(0, -0.2 - bob, 0), 0.05f, argb(0.95f * f, PORC));
            Vec3 hip = body.add(rt.scale(s * 0.08)).add(fw.scale(-0.1));
            c.ribbon(Layer.GLOW, hip, hip.add(fw.scale(-0.1 - sw)).add(rt.scale(s * 0.05)).add(0, -0.2 - bob, 0), 0.05f, argb(0.95f * f, PORC));
        }
    }

    static final int[] PATCH = {0x5d3550, 0x3f566b, 0x625233};

    // =============================================================================================== Fog Tailor
    /** A low bank of fog: soft puffs at leg height drifting slowly, never near the camera, with pale threads running through. */
    static void fog(SpellFx fx, FxCanvas c) {
        float r = c.size(), f = c.fade() * Mth.clamp(c.age / 30f, 0, 1);
        int id = fx.getId();
        for (int k = 0; k < 46; k++) {
            double a = hash(id, k) * Math.PI * 2 + c.age * 0.004 * (k % 2 == 0 ? 1 : -1);
            double d = r * Math.sqrt(hash(id, k + 100));
            Vec3 p = g(c, Math.cos(a) * d, Math.sin(a) * d, 0.25f + 0.55f * (float) hash(id, k + 200));
            double cd = p.distanceTo(c.cam);
            if (cd < 2.5) continue;                                     // keep the view clear inside the fog
            float near = (float) Mth.clamp((cd - 2.5) / 3, 0, 1);
            c.billboard(Layer.GLOW, p, 0.9f + 0.6f * (float) hash(id, k + 300), (float) (hash(id, k) * 360 + c.age * 0.3), argb(0.14f * f * near, FOG));
        }
        for (int k = 0; k < 8; k++) {
            double a = hash(id, k + 400) * Math.PI * 2, b = a + 1.2 + hash(id, k + 500);
            double d1 = r * (0.3 + 0.6 * hash(id, k + 600)), d2 = r * (0.3 + 0.6 * hash(id, k + 700));
            Vec3 p1 = g(c, Math.cos(a) * d1, Math.sin(a) * d1, 0.5f), p2 = g(c, Math.cos(b) * d2, Math.sin(b) * d2, 0.6f);
            c.ribbon(Layer.HOT, p1, p2, 0.02f, argb(0.25f * f, THREAD));
        }
    }

    /** A needle in flight trailing its thread back toward the throw. */
    static void needle(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        Vec3 d = c.fwd();
        c.ribbon(Layer.HOT, d.scale(-0.35), d.scale(0.25), 0.05f, 0.015f, argb(0.85f * f, 0xd3dae2), argb(0.9f * f, 0xffffff));
        Vec3 t = fx.target();
        if (t != null) {
            Vec3 back = t.subtract(c.world);
            Vec3 tail = back.length() > 3 ? back.normalize().scale(3) : back;
            c.ribbon(Layer.HOT, d.scale(-0.3), tail, 0.03f, 0.005f, argb(0.6f * f, THREAD), argb(0f, THREAD));
        }
    }

    /** Stitched in place: threads from the victim's waist down to four pins driven into the ground round it. */
    static void thread(SpellFx fx, FxCanvas c) {
        float f = c.fade(), w = Math.max(0.5f, c.size() + 0.4f), pull = Math.min(1, c.age / 5f);
        Vec3 waist = new Vec3(0, 0.95, 0);
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + Math.PI / 4;
            Vec3 pin = g(c, Math.cos(a) * w, Math.sin(a) * w, 0f);
            Vec3 knot = waist.add(Math.cos(a) * 0.25, 0, Math.sin(a) * 0.25);
            Vec3 end = knot.add(pin.subtract(knot).scale(pull));
            c.ribbon(Layer.HOT, knot, end, 0.035f, argb(0.75f * f, THREAD));
            c.ribbon(Layer.GLOW, pin, pin.add(0, 0.45, 0), 0.06f, 0.03f, argb(0.95f * f, 0x8f98a3), argb(0.95f * f, 0xd3dae2));
            c.billboard(Layer.HOT, pin.add(0, 0.47, 0), 0.05f, 45, argb(0.8f * f, 0xffffff));
        }
        for (int k = 0; k < 6; k++) {                                     // cross-stitches across the body
            double y = 0.4 + k * 0.18, a = k * 1.1;
            Vec3 p = new Vec3(Math.cos(a) * 0.3, y, Math.sin(a) * 0.3);
            c.ribbon(Layer.HOT, p.add(-0.12, -0.08, 0), p.add(0.12, 0.08, 0), 0.03f, argb(0.6f * f, THREAD));
            c.ribbon(Layer.HOT, p.add(-0.12, 0.08, 0), p.add(0.12, -0.08, 0), 0.03f, argb(0.6f * f, THREAD));
        }
    }

    // =============================================================================================== Prism Serpent
    static int hue(double h, float s, float v) {
        float hh = (float) (h - Math.floor(h)) * 6f;
        int i = (int) hh;
        float fr = hh - i, p = v * (1 - s), q = v * (1 - s * fr), t = v * (1 - s * (1 - fr));
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255);
    }

    /** The ram's line: a thin prismatic lance from the serpent's head to where it will strike, a bright pulse running down it. */
    static void prismLine(SpellFx fx, FxCanvas c) {
        float f = c.fade(), len = Math.max(2, c.len());
        int n = 16;
        for (int i = 0; i < n; i++) {
            float u0 = i / (float) n, u1 = (i + 1) / (float) n;
            int col = hue(0.55 + u0 * 0.6 + c.age * 0.02, 0.55f, 1f);
            c.ribbon(Layer.GLOW, c.fwd().scale(len * u0), c.fwd().scale(len * u1), 0.22f, argb(0.25f * f, col));
            c.ribbon(Layer.HOT, c.fwd().scale(len * u0), c.fwd().scale(len * u1), 0.05f, argb(0.55f * f, col));
        }
        float p = frac(c.age / 6f);
        c.orb(c.fwd().scale(len * p), 0.25f, 0xffffff, hue(0.6 + p, 0.5f, 1f), 0.7f * f);
    }

    /** A thrown scale-shard: a long crystal of one band of the spectrum, a fading prism trail. */
    static void shard(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        int col = hue(0.5 + c.style() * 0.12, 0.6f, 1f);
        Vec3 d = c.fwd(), s = c.right().scale(0.09), u = c.up().scale(0.09);
        c.quad(Layer.GLOW, d.scale(0.45), s, d.scale(-0.3), s.scale(-1), argb(0.8f * f, col));
        c.quad(Layer.GLOW, d.scale(0.45), u, d.scale(-0.3), u.scale(-1), argb(0.8f * f, col));
        c.ribbon(Layer.HOT, d.scale(0.3), d.scale(-0.15), 0.06f, argb(0.8f * f, 0xffffff));
        c.ribbon(Layer.HOT, d.scale(-0.2), d.scale(-1.6), 0.12f, 0.01f, argb(0.45f * f, col), argb(0, col));
    }

    // =============================================================================================== Tunnel Maw
    /** The inhale: streaks of air and grit flowing from the whole cone into the mouth, faster as they near it. */
    static void suction(SpellFx fx, FxCanvas c) {
        float f = c.fade(), len = Math.max(3, c.len());
        for (int k = 0; k < 28; k++) {
            float u = 1 - frac(c.age / 22f + (float) hash(fx.getId(), k));
            double a = hash(fx.getId(), k + 50) * Math.PI * 2, spread = 0.15 + 0.85 * hash(fx.getId(), k + 70);
            double d = len * u * u;
            double rr = d * 0.5 * spread;
            Vec3 p = c.local(Math.cos(a) * rr, Math.sin(a) * rr * 0.6, d);
            Vec3 q = c.local(Math.cos(a) * rr * 0.85, Math.sin(a) * rr * 0.5, d * 0.85 - 0.25);
            c.ribbon(Layer.GLOW, p, q, 0.06f, argb(0.35f * f * (1 - u * 0.5f), 0xc8ccd2));
            if (k % 4 == 0) box(c, Layer.GLOW, p, 0.04, argb(0.8f * f, DUST));
        }
        c.orb(c.local(0, 0, 0.2), 0.35f, THROAT, 0x3a0710, 0.5f * f);
    }

    /** Something moving under the ground: a travelling bulge of cracked earth, clods popping up, cracks radiating. */
    static void burrow(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        for (int k = 0; k < 7; k++) {
            double a = k * Math.PI * 2 / 7 + hash(fx.getId(), k);
            Vec3 a0 = g(c, Math.cos(a) * 0.3, Math.sin(a) * 0.3, 0.03f), a1 = g(c, Math.cos(a) * 1.3, Math.sin(a) * 1.3, 0.03f);
            c.ribbon(Layer.INK, a0, a1, 0.1f, 0.02f, argb(0.85f * f, MUD), argb(0.4f * f, MUD));
        }
        blob(c, Layer.GLOW, 0.8f, 12, fx.getId(), 0.3f, 0.12f + 0.06f * (float) Math.sin(c.age), argb(0.8f * f, MUD_MID));
        for (int k = 0; k < 6; k++) {
            float u = frac(c.age / 8f + (float) hash(fx.getId(), k + 9));
            double a = hash(fx.getId(), k + 19) * Math.PI * 2;
            Vec3 p = g(c, Math.cos(a) * 0.5, Math.sin(a) * 0.5, 0).add(Math.cos(a) * u * 0.6, u * 1.4 - u * u * 1.6, Math.sin(a) * u * 0.6);
            box(c, Layer.GLOW, p, 0.08, argb(0.9f * f, MUD_MID));
        }
    }

    // =============================================================================================== impacts
    /** A shockwave along the ground: a band of dust puffs riding outward over the terrain, earth chunks thrown up, cracks
     * left behind. Style 1 = an eruption from below (more cracks, upward debris), 2 = a small slab impact, 3 = the drum's
     * violet-black beat. */
    static void shock(SpellFx fx, FxCanvas c) {
        float f = c.fade(), u = Math.min(1, c.age / (fx.life() * 0.6f)), r = c.size() * (0.2f + 0.8f * (1 - (1 - u) * (1 - u)));
        int dustCol = c.style() == 3 ? 0x3a2a5a : DUST;
        int n = Math.max(10, (int) (r * 7));
        for (int k = 0; k < n; k++) {
            double a = k * Math.PI * 2 / n + hash(fx.getId(), k) * 0.3;
            Vec3 p = g(c, Math.cos(a) * r, Math.sin(a) * r, 0.25f);
            c.billboard(Layer.GLOW, p, 0.35f + 0.25f * (float) hash(fx.getId(), k + 5), (float) (hash(fx.getId(), k) * 360), argb(0.35f * f * (1 - u * 0.7f), dustCol));
        }
        int cracks = c.style() == 1 ? 10 : 6;
        for (int k = 0; k < cracks; k++) {
            double a = hash(fx.getId(), k + 30) * Math.PI * 2;
            double len = c.size() * (0.4 + 0.5 * hash(fx.getId(), k + 40));
            Vec3 prev = g(c, 0, 0, 0.03f);
            for (int i = 1; i <= 4; i++) {
                double d = len * i / 4, jit = (hash(fx.getId(), k * 7 + i) - 0.5) * 0.4;
                Vec3 p = g(c, Math.cos(a + jit) * d, Math.sin(a + jit) * d, 0.03f);
                c.ribbon(Layer.INK, prev, p, 0.12f * (1 - i / 5f), argb(0.8f * f, 0x0c0a08));
                if (c.style() == 1 || c.style() == 3) c.ribbon(Layer.HOT, prev, p, 0.03f, argb(0.4f * f * (1 - u), c.style() == 3 ? 0xa07aff : EMBER));
                prev = p;
            }
        }
        debris(c, g(c, 0, 0, 0.1f), c.style() == 1 ? UP : null, c.style() == 2 ? 6 : 14, c.size() * 0.5f, c.age / 7f, 0.9f * f, MUD_MID, fx.getId());
    }

    // =============================================================================================== Hanging Shrine
    /** The bell's toll: paper talismans and dust flung outward along the ground, a tremor shaking up from beneath. */
    static void toll(SpellFx fx, FxCanvas c) {
        float f = c.fade(), u = Math.min(1, c.age / 16f), r = c.size() * (1 - (1 - u) * (1 - u));
        for (int k = 0; k < 22; k++) {
            double a = hash(fx.getId(), k) * Math.PI * 2;
            double d = r * (0.6 + 0.4 * hash(fx.getId(), k + 3));
            Vec3 p = g(c, Math.cos(a) * d, Math.sin(a) * d, 0.2f + 0.6f * (float) Math.abs(Math.sin(c.age * 0.4 + k)));
            float roll = c.age * 25 + k * 40;
            c.billboard(Layer.GLOW, p, 0.16f, roll, argb(0.9f * f, 0xefe9da));
            c.billboard(Layer.HOT, p, 0.05f, roll, argb(0.7f * f, 0xc81e1e));
        }
        for (int k = 0; k < 14; k++) {
            double a = k * Math.PI * 2 / 14;
            dust(c, g(c, Math.cos(a) * r, Math.sin(a) * r, 0.2f), 0.7f, 0.25f * f * (1 - u), DUST, fx.getId() + k);
        }
    }

    // =============================================================================================== Crowd of Hands / Grave Bloom
    /** Hands bursting up out of the ground and clutching: style 0-2 flesh (three arrangements), 3-4 grave-pale. */
    static void hands(SpellFx fx, FxCanvas c) {
        float f = c.fade(), up = Math.min(1, c.age / 5f), sink = Math.max(0, (c.age - fx.life() * 0.7f) / (fx.life() * 0.3f));
        int col = c.style() >= 3 ? 0xa9b8a6 : FLESH;
        blob(c, Layer.INK, 0.55f * c.size(), 12, fx.getId(), 0.35f, 0.04f, argb(0.85f * f, MUD));
        int n = 3;
        for (int k = 0; k < n; k++) {
            double a = (k + c.style() * 0.4) * Math.PI * 2 / n + hash(fx.getId(), k);
            Vec3 base = g(c, Math.cos(a) * 0.25 * c.size(), Math.sin(a) * 0.25 * c.size(), 0);
            float h = (0.5f + 0.4f * (float) hash(fx.getId(), k + 3)) * c.size() * up * (1 - sink);
            Vec3 lean = new Vec3(Math.cos(a), 0, Math.sin(a)).scale(0.15);
            Vec3 wrist = base.add(lean).add(0, h, 0);
            c.ribbon(Layer.GLOW, base, wrist, 0.2f * c.size(), 0.16f * c.size(), argb(f, Pal.shade(col, 0.55f)), argb(f, col));
            float curl = Math.min(1, Math.max(0, (c.age - 5) / 6f));
            for (int i = 0; i < 4; i++) {
                double fa = a + (i - 1.5) * 0.35;
                Vec3 fd = new Vec3(Math.cos(fa), 0, Math.sin(fa));
                Vec3 k1 = wrist.add(fd.scale(0.08)).add(0, 0.16 * c.size(), 0);
                Vec3 k2 = k1.add(fd.scale(-0.1 * curl)).add(0, 0.12 * c.size() * (1 - curl * 0.8), 0);
                c.ribbon(Layer.GLOW, wrist, k1, 0.05f, argb(f, col));
                c.ribbon(Layer.GLOW, k1, k2, 0.045f, 0.03f, argb(f, col), argb(f, Pal.shade(col, 1.2f)));
            }
        }
        if (c.age < 6) debris(c, g(c, 0, 0, 0.1f), UP, 8, 0.5f, c.age / 4f, 0.9f, MUD_MID, fx.getId());
    }

    // =============================================================================================== Kiln Father
    /** A ball of wet clay, lumpy, its fired cracks glowing. */
    static void clay(SpellFx fx, FxCanvas c) {
        float f = c.fade(), s = c.size();
        for (int k = 0; k < 5; k++) {
            Vec3 o = new Vec3(hash(fx.getId(), k) - 0.5, hash(fx.getId(), k + 1) - 0.5, hash(fx.getId(), k + 2) - 0.5).scale(s * 0.6);
            box(c, Layer.GLOW, o, s * (0.35 + 0.15 * hash(fx.getId(), k + 3)), argb(0.97f * f, Pal.shade(CLAY, 0.8f + 0.3f * (float) hash(fx.getId(), k + 4))));
        }
        c.ribbon(Layer.HOT, new Vec3(-s * 0.4, 0, 0), new Vec3(s * 0.4, s * 0.1, 0), 0.03f, argb(0.6f * f, CLAY_HOT));
        c.ribbon(Layer.GLOW, O, c.fwd().scale(-1.0), s * 0.6f, 0.02f, argb(0.4f * f, CLAY), argb(0, CLAY));
    }

    /** Hardened clay: a rough shell of slabs closed round the victim to the waist, cracks glowing; style 1 a splat on the ground. */
    static void clayShell(SpellFx fx, FxCanvas c) {
        float f = c.fade(), w = Math.max(0.35f, c.size() * 0.65f);
        if (c.style() == 1) {
            blob(c, Layer.GLOW, c.size(), 14, fx.getId(), 0.35f, 0.05f, argb(0.95f * f, Pal.shade(CLAY, 0.7f)));
            for (int k = 0; k < 6; k++) {
                double a = hash(fx.getId(), k) * Math.PI * 2, d = c.size() * 0.7 * hash(fx.getId(), k + 1);
                box(c, Layer.GLOW, g(c, Math.cos(a) * d, Math.sin(a) * d, 0.08f), 0.12, 0.08, 0.12, argb(0.95f * f, CLAY));
            }
            return;
        }
        float close = Math.min(1, c.age / 4f), crack = Math.max(0, (c.age - fx.life() * 0.75f) / (fx.life() * 0.25f));
        float h = Math.max(1f, c.len() * 0.55f);
        for (int k = 0; k < 8; k++) {
            double a = k * Math.PI / 4;
            double rr = w + 0.12 + crack * 0.25;
            Vec3 p = new Vec3(Math.cos(a) * rr, h * 0.5 * close - crack * 0.2, Math.sin(a) * rr);
            box(c, Layer.GLOW, p, 0.13, h * 0.5 * close, 0.13, argb(0.95f * f, Pal.shade(CLAY, 0.75f + 0.25f * (float) hash(fx.getId(), k))));
            if (k % 2 == 0) c.ribbon(Layer.HOT, p.add(0, -h * 0.3, 0), p.add(0, h * 0.2, 0), 0.03f, argb(0.5f * f, CLAY_HOT));
        }
    }

    /** The furnace breath: tongues of flame curling out of the open door along the aim, embers and heat shimmer. */
    static void heat(SpellFx fx, FxCanvas c) {
        float f = c.fade(), len = Math.max(2, c.len());
        for (int k = 0; k < 9; k++) {
            Vec3 prev = O;
            double a = (k - 4) * 0.12, lift = hash(fx.getId(), k) * 0.3;
            for (int i = 1; i <= 10; i++) {
                float u = i / 10f;
                double wob = Math.sin(c.age * 0.7 + k * 1.3 + u * 6) * 0.25 * u;
                Vec3 p = c.local(Math.sin(a) * len * u + wob, lift * u * len * 0.3 + u * u * 0.8, len * u * (0.75 + 0.25 * hash(fx.getId(), k + 5)));
                float w = 0.5f * (1 - u) + 0.08f;
                c.ribbon(Layer.HOT, prev, p, w * 0.5f, argb(0.6f * f * (1 - u * 0.7f), u < 0.4f ? FIRE_HOT : FIRE));
                c.ribbon(Layer.GLOW, prev, p, w, argb(0.18f * f * (1 - u), 0x8a2000));
                prev = p;
            }
        }
        for (int k = 0; k < 10; k++) {
            float u = frac(c.age / 14f + (float) hash(fx.getId(), k + 20));
            Vec3 p = c.local((hash(fx.getId(), k + 30) - 0.5) * len * 0.6 * u, u * 1.2, len * u);
            c.billboard(Layer.HOT, p, 0.04f, 0, argb(0.8f * f * (1 - u), FIRE_HOT));
        }
    }

    // =============================================================================================== Orchard Widow
    /** A falling rotten fruit with a sunken little face. */
    static void fruit(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        box(c, Layer.GLOW, O, 0.16, argb(0.97f * f, 0x8a2f33));
        box(c, Layer.GLOW, new Vec3(0.05, 0.08, 0.05), 0.08, argb(0.9f * f, 0x3b3a1a));
        c.ribbon(Layer.GLOW, new Vec3(0, 0.16, 0), new Vec3(0.02, 0.32, 0), 0.03f, argb(f, 0x3a2819));
        c.billboard(Layer.HOT, new Vec3(0, -0.02, 0), 0.05f, 0, argb(0.7f * f, 0xff8c46));
    }

    /** Burst rot: a terrain-hugging patch of mould with spores rising slowly off it. */
    static void rot(SpellFx fx, FxCanvas c) {
        float f = c.fade(), r = c.size() * Math.min(1, c.age / 5f);
        blob(c, Layer.GLOW, r, 16, fx.getId(), 0.35f, 0.04f, argb(0.55f * f, ROT));
        blob(c, Layer.GLOW, r * 0.5f, 12, fx.getId() + 1, 0.4f, 0.05f, argb(0.5f * f, 0x5a1a22));
        for (int k = 0; k < 14; k++) {
            float u = frac(c.age / 30f + (float) hash(fx.getId(), k));
            double a = hash(fx.getId(), k + 4) * Math.PI * 2, d = r * hash(fx.getId(), k + 8);
            Vec3 p = g(c, Math.cos(a) * d, Math.sin(a) * d, 0.05f + u * 1.5f).add(Math.sin(c.age * 0.1 + k) * 0.1 * u, 0, 0);
            c.billboard(Layer.HOT, p, 0.035f, 0, argb(0.6f * f * (1 - u), SPORE));
        }
    }

    /** Roots: style 0 the warning (soil heaving, cracks), style 1 the eruption (sharp roots bursting up at angles). */
    static void roots(SpellFx fx, FxCanvas c) {
        float f = c.fade(), r = c.size();
        if (c.style() == 0) {
            for (int k = 0; k < 6; k++) {
                double a = k * Math.PI / 3 + hash(fx.getId(), k);
                c.ribbon(Layer.INK, g(c, 0, 0, 0.03f), g(c, Math.cos(a) * r, Math.sin(a) * r, 0.03f), 0.12f, 0.02f, argb(0.85f * f, 0x0c0a08), argb(0.5f * f, 0x0c0a08));
            }
            blob(c, Layer.GLOW, r * 0.6f, 12, fx.getId(), 0.3f, 0.08f + 0.05f * (float) Math.sin(c.age * 1.3), argb(0.6f * f, MUD_MID));
            return;
        }
        float up = Math.min(1, c.age / 4f);
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + hash(fx.getId(), k + 2);
            double d = r * 0.4 * hash(fx.getId(), k + 3);
            Vec3 base = g(c, Math.cos(a) * d, Math.sin(a) * d, 0);
            Vec3 tip = base.add(Math.cos(a) * 0.5, (1.2 + 0.8 * hash(fx.getId(), k + 4)) * up, Math.sin(a) * 0.5);
            Vec3 mid = base.add(tip.subtract(base).scale(0.5)).add(Math.sin(k) * 0.15, 0, Math.cos(k) * 0.15);
            c.ribbon(Layer.GLOW, base, mid, 0.26f, 0.16f, argb(f, 0x24180f), argb(f, ROOT));
            c.ribbon(Layer.GLOW, mid, tip, 0.16f, 0.01f, argb(f, ROOT), argb(f, 0x523a25));
            if (k % 2 == 0) c.ribbon(Layer.HOT, base, mid, 0.04f, argb(0.5f * f, 0xe09a3a));
        }
        if (c.age < 6) debris(c, g(c, 0, 0, 0.1f), UP, 10, 0.6f, c.age / 4f, 0.9f, MUD_MID, fx.getId());
    }

    /** A drifting cloud of spores round a body: motes orbiting slowly at different heights. Style 1 = grave-ghost wisps. */
    static void spores(SpellFx fx, FxCanvas c) {
        float f = c.fade(), r = c.size(), h = Math.max(1.5f, c.len());
        int col = c.style() == 1 ? GHOST : SPORE;
        for (int k = 0; k < 40; k++) {
            double a = hash(fx.getId(), k) * Math.PI * 2 + c.age * 0.02 * (0.5 + hash(fx.getId(), k + 1));
            double d = r * (0.3 + 0.7 * Math.sqrt(hash(fx.getId(), k + 2)));
            double y = h * frac(hash(fx.getId(), k + 3) + c.age * 0.004);
            Vec3 p = new Vec3(Math.cos(a) * d, y, Math.sin(a) * d);
            if (p.distanceTo(c.cam) < 1.5) continue;
            c.billboard(Layer.HOT, p, 0.04f + 0.03f * (float) hash(fx.getId(), k + 4), 0, argb(0.6f * f, col));
            if (k % 5 == 0) c.billboard(Layer.GLOW, p, 0.35f, (float) (k * 40), argb(0.08f * f, col));
        }
    }

    // =============================================================================================== Grave Bloom petals
    /** A tombstone petal spinning end over end, its incised marks glowing, a ghost trail behind. */
    static void petal(SpellFx fx, FxCanvas c) {
        float f = c.fade(), spin = c.age * 0.5f + c.style();
        Vec3 d = c.fwd(), s = c.right(), u = d.cross(s).normalize();
        Vec3 ax = d.scale(Math.cos(spin)).add(u.scale(Math.sin(spin))).scale(0.38), bx = s.scale(0.2);
        c.quad(Layer.GLOW, ax.add(bx), ax.subtract(bx), ax.scale(-1).subtract(bx), ax.scale(-1).add(bx), argb(0.95f * f, GRAVE));
        c.ribbon(Layer.HOT, ax.scale(0.6), ax.scale(-0.6), 0.04f, argb(0.6f * f, GHOST));
        c.ribbon(Layer.GLOW, O, d.scale(-1.4), 0.35f, 0.02f, argb(0.25f * f, GHOST), argb(0, GHOST));
    }

    // =============================================================================================== Night Parade Herald
    /** The lantern's gaze: a warm beam from the lantern head to the spot it stares at, embers drifting off it, a hot spot where it lands. */
    static void beam(SpellFx fx, FxCanvas c) {
        Vec3 t = fx.target();
        if (t == null) return;
        Vec3 end = t.subtract(c.world);
        float f = c.fade();
        c.beam(O, end, c.size() * (1 + 0.15f * (float) Math.sin(c.age * 0.8)), LANTERN_HOT, LANTERN, f);
        for (int k = 0; k < 8; k++) {
            float u = frac(c.age / 12f + (float) hash(fx.getId(), k));
            Vec3 p = end.scale(u).add(0, u * 0.3 + Math.sin(c.age * 0.3 + k) * 0.1, 0);
            c.billboard(Layer.HOT, p, 0.04f, 0, argb(0.7f * f * (1 - u), FIRE_HOT));
        }
        c.orb(end, 0.35f, LANTERN_HOT, FIRE, 0.6f * f);
        c.orb(O, 0.3f, LANTERN_HOT, LANTERN, 0.6f * f);
    }

    /** One of the procession: a tall veiled phantom marching with a small lantern, translucent, a step bob. */
    static void phantom(SpellFx fx, FxCanvas c) {
        float f = c.fade() * Math.min(1, c.age / 10f);
        Vec3 fw = new Vec3(c.fwd().x, 0, c.fwd().z);
        fw = fw.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : fw.normalize();
        Vec3 rt = new Vec3(-fw.z, 0, fw.x);
        double bob = Math.abs(Math.sin(c.age * 0.35 + c.style())) * 0.08;
        Vec3 feet = new Vec3(0, -1.2 + bob, 0);
        double h = 2.2 + 0.3 * hash(fx.getId(), c.style());
        c.ribbon(Layer.GLOW, feet, feet.add(0, h * 0.8, 0), 0.9f, 0.45f, argb(0.4f * f, 0x1d1a29), argb(0.35f * f, 0x463e52));
        c.ribbon(Layer.INK, feet.add(0, 0.2, 0), feet.add(0, h * 0.7, 0), 0.5f, 0.25f, argb(0.4f * f, 0x07060a), argb(0.3f * f, 0x07060a));
        Vec3 head = feet.add(0, h * 0.88, 0);
        c.billboard(Layer.GLOW, head, 0.18f, 0, argb(0.6f * f, 0xc9c2da));
        c.billboard(Layer.HOT, head.add(rt.scale(0.06)), 0.03f, 0, argb(0.7f * f, 0xbea0ff));
        c.billboard(Layer.HOT, head.subtract(rt.scale(0.06)), 0.03f, 0, argb(0.7f * f, 0xbea0ff));
        Vec3 hand = feet.add(rt.scale(0.4)).add(fw.scale(0.2)).add(0, h * 0.5, 0);
        Vec3 lamp = hand.add(0, c.style() % 2 == 0 ? 0.9 : -0.25, 0);
        c.ribbon(Layer.GLOW, hand, lamp, 0.03f, argb(0.6f * f, 0x5a4024));
        c.orb(lamp, 0.16f, LANTERN_HOT, LANTERN, 0.8f * f);
    }

    // =============================================================================================== Veil Keeper
    /** The drape: a ring of heavy curtain panels dropped round the arena, folds swaying, eyes on them opening one by one. */
    static void veil(SpellFx fx, FxCanvas c) {
        float f = c.fade(), r = c.size(), drop = Math.min(1, c.age / 10f);
        int panels = 30;
        float h = 4.2f;
        for (int k = 0; k < panels; k++) {
            double a0 = k * Math.PI * 2 / panels, a1 = (k + 1) * Math.PI * 2 / panels;
            Vec3 b0 = g(c, Math.cos(a0) * r, Math.sin(a0) * r, 0), b1 = g(c, Math.cos(a1) * r, Math.sin(a1) * r, 0);
            double sway = Math.sin(c.age * 0.08 + k * 0.7) * 0.15;
            Vec3 top0 = b0.add(0, h, 0), top1 = b1.add(0, h, 0);
            Vec3 bot0 = b0.add(Math.cos(a0) * sway, h * (1 - drop), Math.sin(a0) * sway), bot1 = b1.add(Math.cos(a1) * sway, h * (1 - drop), Math.sin(a1) * sway);
            float shade = 0.75f + 0.25f * (float) Math.abs(Math.sin(k * 1.7));
            c.quad(Layer.INK, bot0, bot1, top1, top0, argb(0.82f * f, Pal.shade(0x120a1a, shade)));
            if (drop >= 1 && hash(fx.getId(), k) > 0.45) {
                float open = Mth.clamp((c.age - 10 - (float) hash(fx.getId(), k + 3) * 40) / 8f, 0, 1);
                Vec3 eye = b0.add(b1).scale(0.5).add(0, 1.2 + 2.2 * hash(fx.getId(), k + 5), 0).subtract(Math.cos(a0) * 0.05, 0, Math.sin(a0) * 0.05);
                Vec3 tang = b1.subtract(b0).normalize().scale(0.14);
                c.ribbon(Layer.HOT, eye.subtract(tang), eye.add(tang), 0.09f * open + 0.01f, argb(0.85f * f, GOLD));
                c.billboard(Layer.INK, eye, 0.03f * open, 0, argb(0.9f * f, 0x050303));
            }
        }
    }

    /** The eyes' gaze: three gold rays converging from the veil onto what they see. */
    static void gaze(SpellFx fx, FxCanvas c) {
        Vec3 t = fx.target();
        if (t == null) return;
        Vec3 end = t.subtract(c.world);
        float f = c.fade();
        for (int k = -1; k <= 1; k++) {
            Vec3 from = new Vec3(k * 0.4, k * 0.3, 0);
            c.ribbon(Layer.HOT, from, end, 0.07f, 0.02f, argb(0.7f * f, GOLD), argb(0.5f * f, 0xffffff));
            c.ribbon(Layer.GLOW, from, end, 0.25f, 0.05f, argb(0.25f * f, 0xc89a3a), argb(0.1f * f, 0xc89a3a));
        }
        c.orb(end, 0.25f, 0xffffff, GOLD, 0.6f * f);
    }

    // =============================================================================================== Wanderer of Ruin
    /** Rubble: style 0 the warning (ground cracking, grit trickling down out of empty air above), style 1 the fall (chunks
     * dropping onto the spot and breaking apart in dust). */
    static void rubble(SpellFx fx, FxCanvas c) {
        float f = c.fade(), r = c.size();
        if (c.style() == 0) {
            for (int k = 0; k < 5; k++) {
                double a = k * Math.PI * 2 / 5 + hash(fx.getId(), k);
                c.ribbon(Layer.INK, g(c, 0, 0, 0.03f), g(c, Math.cos(a) * r, Math.sin(a) * r, 0.03f), 0.1f, 0.02f, argb(0.8f * f, 0x0c0a08), argb(0.4f * f, 0x0c0a08));
            }
            for (int k = 0; k < 10; k++) {
                float u = frac(c.age / 10f + (float) hash(fx.getId(), k + 9));
                double a = hash(fx.getId(), k + 2) * Math.PI * 2, d = r * 0.5 * hash(fx.getId(), k + 3);
                Vec3 p = g(c, Math.cos(a) * d, Math.sin(a) * d, 0).add(0, 6 * (1 - u), 0);
                c.ribbon(Layer.GLOW, p, p.add(0, 0.3, 0), 0.04f, argb(0.7f * f, DUST));
            }
            return;
        }
        float t = c.age;
        for (int k = 0; k < 6; k++) {
            double a = hash(fx.getId(), k) * Math.PI * 2, d = r * 0.5 * hash(fx.getId(), k + 1);
            Vec3 land = g(c, Math.cos(a) * d, Math.sin(a) * d, 0.2f);
            double fallT = 4 + k;
            Vec3 p = t < fallT ? land.add(0, 6 * (1 - t / fallT) * (1 - t / fallT), 0) : land;
            double s = 0.18 + 0.15 * hash(fx.getId(), k + 2);
            box(c, Layer.GLOW, p.add(0, s, 0), s, argb(0.97f * f, Pal.shade(0x7a7468, 0.7f + 0.4f * (float) hash(fx.getId(), k + 3))));
            if (t >= fallT && t < fallT + 8) dust(c, land, 0.9f, 0.3f * f * (1 - (t - (float) fallT) / 8f), DUST, fx.getId() + k);
        }
    }

    // =============================================================================================== Special grade: phase two
    /** The turn at half health: a column of the curse's energy torn up out of the ground, shards thrown out, the ground cracking. */
    static void phase(SpellFx fx, FxCanvas c) {
        int[] p = style(c.style());
        float f = c.fade(), u = Math.min(1, c.age / 10f), h = Math.max(2, c.len()) * 2.2f;
        float w = c.size() * (0.5f + 0.5f * u);
        for (int k = 0; k < 10; k++) {
            double a = k * Math.PI * 2 / 10 + c.age * 0.05;
            Vec3 b = g(c, Math.cos(a) * w, Math.sin(a) * w, 0);
            Vec3 t = b.add(-Math.cos(a) * w * 0.6, h * u, -Math.sin(a) * w * 0.6);
            c.ribbon(Layer.GLOW, b, t, 0.5f, 0.05f, argb(0.4f * f, p[1]), argb(0.05f * f, p[0]));
            c.ribbon(Layer.HOT, b, t, 0.12f, 0.02f, argb(0.6f * f, p[2]), argb(0.1f * f, p[1]));
        }
        c.beam(g(c, 0, 0, 0), new Vec3(0, h * u, 0), 0.4f * (1 - u * 0.5f), p[2], p[1], 0.6f * f);
        for (int k = 0; k < 14; k++) {
            double a = hash(fx.getId(), k) * Math.PI * 2;
            Vec3 d = new Vec3(Math.cos(a), 0.4 + 0.6 * hash(fx.getId(), k + 1), Math.sin(a)).normalize();
            float s = Math.min(1, c.age / 14f);
            c.ribbon(Layer.HOT, d.scale(1 + s * 4), d.scale(1.6 + s * 4.6), 0.12f, 0.02f, argb(0.7f * (1 - s), p[2]), argb(0, p[1]));
        }
        shockCracks(c, fx.getId(), c.size() * 3, f, p[1]);
    }

    static void shockCracks(FxCanvas c, int seed, float len, float f, int hot) {
        for (int k = 0; k < 9; k++) {
            double a = hash(seed, k + 30) * Math.PI * 2;
            Vec3 prev = g(c, 0, 0, 0.03f);
            for (int i = 1; i <= 5; i++) {
                double d = len * i / 5 * (0.6 + 0.4 * hash(seed, k + 40)), jit = (hash(seed, k * 7 + i) - 0.5) * 0.4;
                Vec3 p = g(c, Math.cos(a + jit) * d, Math.sin(a + jit) * d, 0.03f);
                c.ribbon(Layer.INK, prev, p, 0.14f * (1 - i / 6f), argb(0.85f * f, 0x0c0a08));
                c.ribbon(Layer.HOT, prev, p, 0.04f, argb(0.5f * f, hot));
                prev = p;
            }
        }
    }

    /** Phase two's aura: tongues of the curse's energy rising off its body's outline, with each curse's own motif
     * circling it (0 ghost petals, 1 little phantom lanterns, 2 clock ticks, 3 opening eyes, 4 embers off the ruin). */
    static void aura(SpellFx fx, FxCanvas c) {
        int[] p = style(c.style());
        float w = Math.max(0.5f, c.size() * 0.6f), h = Math.max(1.5f, c.len());
        for (int k = 0; k < 14; k++) {
            double a = k * Math.PI * 2 / 14;
            double rr = w * (0.9 + 0.15 * Math.sin(c.age * 0.2 + k));
            float ph = frac(c.age / 16f + (float) hash(fx.getId(), k));
            Vec3 b = new Vec3(Math.cos(a) * rr, h * (0.1 + 0.6 * hash(fx.getId(), k + 1)), Math.sin(a) * rr);
            Vec3 t = b.add(Math.sin(c.age * 0.15 + k) * 0.15, 0.5 + 0.6 * ph, Math.cos(c.age * 0.15 + k) * 0.15);
            c.ribbon(Layer.GLOW, b, t, 0.22f, 0.02f, argb(0.3f * (1 - ph), p[1]), argb(0, p[0]));
            c.ribbon(Layer.HOT, b, t, 0.06f, 0.01f, argb(0.45f * (1 - ph), p[2]), argb(0, p[1]));
        }
        for (int k = 0; k < 6; k++) {
            double a = k * Math.PI / 3 + c.age * 0.03;
            Vec3 o = new Vec3(Math.cos(a) * (w + 0.6), h * (0.4 + 0.3 * Math.sin(c.age * 0.05 + k)), Math.sin(a) * (w + 0.6));
            switch (c.style()) {
                case 0 -> c.billboard(Layer.GLOW, o, 0.15f, c.age * 4 + k * 60, argb(0.6f, GRAVE));
                case 1 -> c.orb(o, 0.1f, LANTERN_HOT, LANTERN, 0.7f);
                case 2 -> c.ribbon(Layer.HOT, o, o.add(0, 0.25, 0), 0.05f, argb(0.7f, p[2]));
                case 3 -> {
                    float open = (float) Math.max(0, Math.sin(c.age * 0.1 + k));
                    c.ribbon(Layer.HOT, o.add(-0.12, 0, 0), o.add(0.12, 0, 0), 0.08f * open + 0.01f, argb(0.8f, GOLD));
                }
                default -> {
                    float u = frac(c.age / 20f + k / 6f);
                    Vec3 e = new Vec3(Math.cos(a) * w * 0.4, h * 0.95 + u * 1.5, Math.sin(a) * w * 0.4);
                    c.billboard(Layer.HOT, e, 0.05f, 0, argb(0.8f * (1 - u), p[2]));
                }
            }
        }
    }
}
