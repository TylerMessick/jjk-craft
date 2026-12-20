package com.tylermessick.jjkcraft.client.boss;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.client.spell.blood.Vol;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.Random;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * The M6 disaster bosses' effects. bo_tele is the shared ground telegraph (circle, line, ring or cone, in the boss's
 * colour, filling from the centre or the start as the wind-up runs out). Every other kind is one move's shape: Rootmaw's
 * roots, seeds, flower field and cage (bark, gold sap, pale petals); Tidewyrm's wave, fish schools, whirlpool and bites
 * (deep teal, foam); Cindercrown's crown, flare and palm (char and magma); Patchwork's lash, spikes and unravelling
 * stitches (bone, cyan thread). Everything on the ground is laid on the terrain; flowers, spikes and fish sit on
 * deliberate patterns (spirals, rings, orbits), never random scatter.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BossFx {
    private BossFx() {}

    static final int BARK = 0x3A2716, BARK_LIGHT = 0x7A5634, SAP = 0xF0C45A, PETAL = 0xE9A6C4, PETAL_W = 0xF4EEF0, LEAF = 0x3F5A26;
    static final int DEEP = 0x0E4A55, TEAL = 0x2E9C98, FOAM = 0xCFF7F2, FISH = 0x5FC8C0;
    static final int CHAR = 0x1A0C08, MAGMA = 0xFF6A1A, GOLD = 0xFFC23A;
    static final int STITCH = 0x5FE6F0, FLESH = 0x8A6A5A, BONE = 0xD8D0BC;
    /** Telegraph colours per boss palette index: edge, fill. */
    static final int[][] TELE = {{SAP, 0x6A4A1E}, {FOAM, 0x1E7A80}, {GOLD, 0xB8340C}, {STITCH, 0x2A6A78}};
    static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));

    @SubscribeEvent
    static void setup(FMLClientSetupEvent e) {
        SpellKinds.register("bo_tele", BossFx::tele);
        SpellKinds.register("rm_root", BossFx::root);
        SpellKinds.register("rm_seed", BossFx::seed);
        SpellKinds.register("rm_burst", BossFx::burst);
        SpellKinds.register("rm_sweep", (fx, c) -> arc(c, BARK, LEAF, SAP, 3));
        SpellKinds.register("rm_splinter", (fx, c) -> chips(fx, c, 6, 0.08f, BARK_LIGHT, SAP));
        SpellKinds.register("rm_bark", (fx, c) -> chips(fx, c, 14, 0.18f, BARK, SAP));
        SpellKinds.register("rm_regrow", BossFx::regrow);
        SpellKinds.register("rm_field", (fx, c) -> flowers(fx, c, c.size(), Math.min(1f, c.age / 20f), true));
        SpellKinds.register("rm_bloomwave", (fx, c) -> flowers(fx, c, c.size() * Mth.clamp(c.age / 18f, 0, 1), 1f, false));
        SpellKinds.register("rm_cage", BossFx::cage);
        SpellKinds.register("tw_wave", BossFx::wave);
        SpellKinds.register("tw_swarm", BossFx::swarm);
        SpellKinds.register("tw_whirl", BossFx::whirl);
        SpellKinds.register("tw_splash", BossFx::splash);
        SpellKinds.register("tw_fin", (fx, c) -> arc(c, DEEP, TEAL, FOAM, 2));
        SpellKinds.register("tw_bite", BossFx::bite);
        SpellKinds.register("cc_crown", BossFx::crown);
        SpellKinds.register("cc_flare", BossFx::flare);
        SpellKinds.register("cc_palm", BossFx::palm);
        SpellKinds.register("pw_lash", BossFx::lash);
        SpellKinds.register("pw_spikes", BossFx::spikes);
        SpellKinds.register("pw_unravel", BossFx::unravel);
    }

    static Random rnd(SpellFx fx, int salt) {
        return new Random(fx.getId() * 9973L + salt);
    }

    /** Flat 2D direction of the shape's aim. */
    static Vec3 flatFwd(FxCanvas c) {
        Vec3 f = c.fwd().multiply(1, 0, 1);
        return f.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : f.normalize();
    }

    /** One ground cell quad laid on the terrain. */
    static void gq(FxCanvas c, Layer l, Vec3 a, Vec3 b, Vec3 cc, Vec3 d, int argb, float lift) {
        c.quad(l, c.onGround(a, lift), c.onGround(b, lift), c.onGround(cc, lift), c.onGround(d, lift), argb);
    }

    /** An annular sector on the ground (r0..r1, a0..a1 radians round +y from the aim), subdivided to hug the terrain. */
    static void sector(FxCanvas c, Layer l, Vec3 f, double r0, double r1, double a0, double a1, int argb, float lift) {
        int sa = Math.max(4, (int) ((a1 - a0) * Math.max(r1, 1) / 0.9)), sr = Math.max(1, (int) Math.ceil((r1 - r0) / 1.0));
        Vec3 rt = new Vec3(-f.z, 0, f.x);
        for (int i = 0; i < sa; i++) {
            double t0 = a0 + (a1 - a0) * i / sa, t1 = a0 + (a1 - a0) * (i + 1) / sa;
            Vec3 d0 = f.scale(Math.cos(t0)).add(rt.scale(Math.sin(t0))), d1 = f.scale(Math.cos(t1)).add(rt.scale(Math.sin(t1)));
            for (int j = 0; j < sr; j++) {
                double q0 = r0 + (r1 - r0) * j / sr, q1 = r0 + (r1 - r0) * (j + 1) / sr;
                gq(c, l, d0.scale(q0), d0.scale(q1), d1.scale(q1), d1.scale(q0), argb, lift);
            }
        }
    }

    // ================================================================ telegraph

    static void tele(SpellFx fx, FxCanvas c) {
        int shape = c.style() & 15, pi = Mth.clamp(c.style() >> 4, 0, 3);
        int edge = TELE[pi][0], fill = TELE[pi][1];
        float p = c.progress(), f = c.fade(), s = c.size();
        float pulse = 0.75f + 0.25f * Mth.sin(c.age * 0.9f);
        Vec3 fw = flatFwd(c);
        switch (shape) {
            case 1 -> { // line: a strip from the boss along the aim, filling from the start
                double len = Math.max(1, c.len()), w = s / 2;
                Vec3 rt = new Vec3(-fw.z, 0, fw.x);
                int n = (int) Math.ceil(len);
                for (int i = 0; i < n; i++) {
                    double z0 = len * i / n, z1 = len * (i + 1) / n;
                    boolean filled = z1 <= len * p;
                    gq(c, Layer.GLOW, fw.scale(z0).add(rt.scale(-w)), fw.scale(z1).add(rt.scale(-w)), fw.scale(z1).add(rt.scale(w)), fw.scale(z0).add(rt.scale(w)),
                            argb((filled ? 0.42f : 0.18f) * f, fill), 0.04f);
                    gq(c, Layer.HOT, fw.scale(z0).add(rt.scale(-w)), fw.scale(z1).add(rt.scale(-w)), fw.scale(z1).add(rt.scale(-w + 0.12)), fw.scale(z0).add(rt.scale(-w + 0.12)), argb(0.55f * f * pulse, edge), 0.05f);
                    gq(c, Layer.HOT, fw.scale(z0).add(rt.scale(w - 0.12)), fw.scale(z1).add(rt.scale(w - 0.12)), fw.scale(z1).add(rt.scale(w)), fw.scale(z0).add(rt.scale(w)), argb(0.55f * f * pulse, edge), 0.05f);
                    if (i % 2 == 1) { // chevrons pointing along the aim
                        Vec3 tip = fw.scale(z1), l0 = fw.scale(z0).add(rt.scale(-w * 0.6)), r0 = fw.scale(z0).add(rt.scale(w * 0.6));
                        gq(c, Layer.HOT, l0, tip, tip.add(fw.scale(-0.2)), l0.add(fw.scale(-0.2)), argb(0.4f * f, edge), 0.06f);
                        gq(c, Layer.HOT, r0, tip, tip.add(fw.scale(-0.2)), r0.add(fw.scale(-0.2)), argb(0.4f * f, edge), 0.06f);
                    }
                }
            }
            case 2 -> { // ring: the annulus the move closes on, filling inward from the rim
                sector(c, Layer.GLOW, fw, Math.max(0, s - 1.2), s, 0, Math.PI * 2, argb(0.3f * f, fill), 0.04f);
                sector(c, Layer.GLOW, fw, Math.max(0, s - 1.2 - (s - 1.2) * p), Math.max(0, s - 1.2), 0, Math.PI * 2, argb(0.14f * f, fill), 0.035f);
                c.ring(Layer.HOT, Vec3.ZERO, s, 0.14f, 48, argb(0.6f * f * pulse, edge), true);
                c.ring(Layer.HOT, Vec3.ZERO, Math.max(0.2f, s - 1.2f), 0.1f, 48, argb(0.45f * f, edge), true);
            }
            case 3 -> { // cone in front of the boss
                double half = Math.toRadians(55);
                sector(c, Layer.GLOW, fw, 0, s, -half, half, argb(0.2f * f, fill), 0.04f);
                sector(c, Layer.GLOW, fw, 0, s * p, -half, half, argb(0.3f * f, fill), 0.045f);
                sector(c, Layer.HOT, fw, s - 0.15, s, -half, half, argb(0.55f * f * pulse, edge), 0.05f);
            }
            default -> { // circle: filled from the centre as the wind-up runs out
                sector(c, Layer.GLOW, fw, 0, s, 0, Math.PI * 2, argb(0.18f * f, fill), 0.04f);
                sector(c, Layer.GLOW, fw, 0, s * p, 0, Math.PI * 2, argb(0.28f * f, fill), 0.045f);
                c.ring(Layer.HOT, Vec3.ZERO, s, 0.14f, 48, argb(0.6f * f * pulse, edge), true);
                c.ring(Layer.HOT, Vec3.ZERO, s * p, 0.08f, 48, argb(0.4f * f, edge), true);
            }
        }
    }

    // ================================================================ Rootmaw

    /** A burst of three roots twisting up out of a crack in the ground, rising fast, holding, sinking back. */
    static void root(SpellFx fx, FxCanvas c) {
        float age = c.age, f = c.fade(), s = c.size();
        float rise = Mth.clamp(age / 4f, 0, 1), sink = Mth.clamp((age - 16) / 10f, 0, 1);
        float h = 2.4f * s * (1 - (1 - rise) * (1 - rise)) * (1 - sink * 0.9f);
        Random r = rnd(fx, 3);
        Vol.Q q = Vol.of(c);
        Vec3 base = c.onGround(Vec3.ZERO, -0.2f);
        for (int k = 0; k < 3; k++) {
            double a = k * Math.PI * 2 / 3 + r.nextDouble() * 0.6, off = 0.35 * s;
            Vec3 b0 = base.add(Math.cos(a) * off, 0, Math.sin(a) * off);
            int n = 6;
            Vec3[] pts = new Vec3[n];
            double[] rad = new double[n];
            for (int i = 0; i < n; i++) {
                double u = i / (double) (n - 1);
                double twist = a + u * 2.2;
                pts[i] = b0.add(Math.cos(twist) * 0.25 * u * s, h * (0.55 + k * 0.2) * u, Math.sin(twist) * 0.25 * u * s);
                rad[i] = 0.26 * s * (1 - u) + 0.02;
            }
            Vol.tube(q, Layer.GLOW, pts, rad, 6, (nn, uu, vv) -> argb(0.95f * f, Vol.shade(vv > 0.8 ? BARK_LIGHT : BARK, nn, 0.35f)));
            // a thread of sap up each root
            c.ribbon(Layer.HOT, pts[1], pts[n - 2], 0.05f, 0.01f, argb(0.5f * f, SAP), argb(0f, SAP));
        }
        // the crack: dark broken earth and a ring of clods round the base
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + r.nextDouble() * 0.3;
            Vec3 p0 = new Vec3(Math.cos(a) * 0.3, 0, Math.sin(a) * 0.3), p1 = new Vec3(Math.cos(a) * (0.9 + 0.4 * s), 0, Math.sin(a) * (0.9 + 0.4 * s));
            c.ribbon(Layer.INK, c.onGround(p0, 0.04f), c.onGround(p1, 0.04f), 0.18f, 0.03f, argb(0.8f * f, 0x150D07), argb(0.2f * f, 0x150D07));
            float tt = age / 20f;
            Vec3 clod = c.onGround(p1.scale(0.8 + tt), 0).add(0, Math.max(0, 2.2 * tt - 4.9 * tt * tt), 0);
            c.cube(Layer.INK, clod.subtract(0.09, 0.09, 0.09), clod.add(0.09, 0.09, 0.09), argb(0.9f * f * (1 - sink), 0x2A1B10));
        }
    }

    /** A cursed seed arcing from the shoulder buds to its landing point. */
    static void seed(SpellFx fx, FxCanvas c) {
        Vec3 t = fx.target();
        if (t == null) return;
        Vec3 to = t.subtract(c.world);
        float u = Mth.clamp(c.age / 11f, 0, 1), f = c.fade();
        double arc = 3 + to.horizontalDistance() * 0.25;
        Vec3 at = to.scale(u).add(0, arc * 4 * u * (1 - u), 0);
        Vol.Q q = Vol.of(c);
        Vol.sphere(q, Layer.GLOW, at, 0.22, 8, (nn, uu, vv) -> argb(f, Vol.shade(vv > 0.5 ? LEAF : BARK_LIGHT, nn, 0.3f)));
        Vol.blob(q, Layer.HOT, at, 0.45, argb(0.35f * f, SAP), argb(0, SAP), 10, 0, 1);
        for (int i = 1; i <= 5; i++) {   // a trail of petals strung behind it along its arc
            float v = Math.max(0, u - i * 0.04f);
            Vec3 p = to.scale(v).add(0, arc * 4 * v * (1 - v), 0);
            c.billboard(Layer.GLOW, p, 0.12f - i * 0.015f, c.age * 40 + i * 70, argb(0.7f * f * (1 - i / 6f), i % 2 == 0 ? PETAL : PETAL_W));
        }
    }

    /** A seed bursting where it lands: petals thrown out on a ring, short roots whipping up, pollen. */
    static void burst(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade(), s = c.size(), tt = c.age / 20f;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            Vec3 at = c.onGround(new Vec3(Math.cos(a) * s * (0.3 + p), 0, Math.sin(a) * s * (0.3 + p)), 0).add(0, Math.max(0, 2.6 * tt - 4.9 * tt * tt) + 0.1, 0);
            c.billboard(Layer.GLOW, at, 0.14f, c.age * 30 + i * 40, argb(0.85f * f, i % 3 == 0 ? PETAL_W : PETAL));
        }
        c.ring(Layer.GLOW, Vec3.ZERO, s * (0.4f + 0.6f * p), 0.3f, 32, argb(0.35f * f * (1 - p), SAP), true);
        Vol.Q q = Vol.of(c);
        for (int k = 0; k < 4; k++) {
            double a = k * Math.PI / 2 + 0.4;
            float h = 1.1f * Mth.sin(Mth.clamp(p * 2.2f, 0, 1) * Mth.PI);
            Vec3 b0 = c.onGround(new Vec3(Math.cos(a) * 0.4, 0, Math.sin(a) * 0.4), -0.1f);
            Vol.cone(q, Layer.GLOW, b0, b0.add(Math.cos(a) * 0.3, h, Math.sin(a) * 0.3), 0.1, 0.01, 5, (nn, uu, vv) -> argb(f, Vol.shade(BARK, nn, 0.35f)));
        }
    }

    /** A wide sweep: bands of splinters and leaves along an arc in front. */
    static void arc(FxCanvas c, int dark, int mid, int hot, int bands) {
        float p = c.progress(), f = c.fade();
        float sweep = Mth.clamp(p * 2.4f, 0, 1);
        for (int k = 0; k < bands; k++) {
            double y = -0.4 + k * 0.4;
            Vec3 prev = null;
            for (int s = 0; s <= 14; s++) {
                float u = s / 14f;
                if (u > sweep) break;
                double a = (u - 0.5) * 2.4;
                Vec3 q = c.local(Math.sin(a) * c.size() * 0.9, y + (u - 0.5) * 0.3, Math.cos(a) * c.size() * 0.6 - 0.8);
                if (prev != null) {
                    float w = 0.22f * Mth.sin(u * Mth.PI), fa = f * (1 - Mth.clamp((sweep - u) * 2f, 0, 1) * p);
                    c.ribbon(Layer.INK, prev, q, w * 1.4f, argb(0.6f * fa, dark));
                    c.ribbon(Layer.GLOW, prev, q, w, argb(0.6f * fa, mid));
                    c.ribbon(Layer.HOT, prev, q, w * 0.25f, argb(0.4f * fa, hot));
                }
                prev = q;
            }
        }
    }

    /** Chunks thrown out in a fan from the shape (bark plates cracking, splinters off a blocked blow), with a sap spray. */
    static void chips(SpellFx fx, FxCanvas c, int n, float sz, int col, int spray) {
        float f = c.fade(), tt = c.age / 20f;
        Random r = rnd(fx, 9);
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + r.nextDouble() * 0.4;
            double sp = 2 + r.nextDouble() * 2;
            Vec3 at = new Vec3(Math.cos(a) * sp * tt, 1.8 * tt - 4.9 * tt * tt + (r.nextDouble() - 0.5) * 0.4, Math.sin(a) * sp * tt);
            float s = sz * (0.6f + r.nextFloat() * 0.8f);
            c.cube(Layer.GLOW, at.subtract(s, s * 0.5, s), at.add(s, s * 0.5, s), argb(0.95f * f, Vol.shade(col, new Vec3(0, 1, 0), 0.4f)));
            if (i % 3 == 0) c.ribbon(Layer.HOT, at.scale(0.4), at, 0.05f, 0.01f, argb(0.5f * f, spray), argb(0, spray));
        }
    }

    /** Tendrils of new bark curling inward to the body. */
    static void regrow(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        for (int k = 0; k < 6; k++) {
            Vec3 prev = null;
            for (int s = 0; s <= 10; s++) {
                float u = s / 10f;
                double rr = (1 - u * p) * c.size() * 1.4, a = k * Math.PI / 3 + u * 2.5 + c.age * 0.05;
                Vec3 q = new Vec3(Math.cos(a) * rr, (u - 0.5) * 1.6, Math.sin(a) * rr);
                if (prev != null) c.ribbon(Layer.GLOW, prev, q, 0.12f * (1 - u) + 0.03f, argb(0.85f * f, u > 0.7 ? SAP : BARK_LIGHT));
                prev = q;
            }
        }
    }

    /**
     * Flowers over a disc: placed on a sunflower spiral (one every ~0.6 blocks) so the field is even and deliberate.
     * {@code reach} is how far out they have bloomed; field mode adds a pale ground tint, its rim and rising pollen.
     */
    static void flowers(SpellFx fx, FxCanvas c, float reach, float grow, boolean field) {
        float f = c.fade(), R = c.size();
        int n = (int) (R * R * 2.6f);
        if (field) {
            sector(c, Layer.GLOW, new Vec3(0, 0, 1), 0, R, 0, Math.PI * 2, argb(0.16f * f, 0x8A6A7A), 0.03f);
            c.ring(Layer.HOT, Vec3.ZERO, R, 0.12f, 48, argb(0.35f * f, PETAL), true);
        }
        for (int i = 1; i < n; i++) {
            double r = R * Math.sqrt(i / (double) n), a = i * GOLDEN;
            if (r > reach) continue;
            float g = field ? Mth.clamp(grow * 1.6f - (float) (r / R) * 0.6f, 0, 1) : Mth.clamp((reach - (float) r) / 1.5f, 0, 1);
            if (g <= 0) continue;
            Vec3 base = c.onGround(new Vec3(Math.cos(a) * r, 0, Math.sin(a) * r), 0.02f);
            double sway = 0.05 * Math.sin(c.age * 0.12 + i);
            Vec3 head = base.add(sway, 0.35 * g, 0);
            c.ribbon(Layer.GLOW, base, head, 0.04f, argb(0.9f * f, LEAF));
            int col = i % 5 == 0 ? PETAL_W : PETAL;
            float pr = 0.16f * g;
            for (int k = 0; k < 4; k++) {   // four petals on a cross, opening flat
                double pa = a + k * Math.PI / 2;
                Vec3 o = new Vec3(Math.cos(pa) * pr, 0.03, Math.sin(pa) * pr);
                Vec3 sd = new Vec3(-Math.sin(pa) * pr * 0.45, 0, Math.cos(pa) * pr * 0.45);
                c.quad(Layer.GLOW, head, head.add(o).add(sd), head.add(o.scale(1.6)), head.add(o).subtract(sd), argb(0.95f * f, col));
            }
            c.billboard(Layer.HOT, head.add(0, 0.04, 0), 0.04f, 0, argb(0.6f * f, SAP));
        }
        if (field) for (int i = 0; i < 24; i++) {   // pollen rising on fixed columns
            double a = i * GOLDEN * 3, r = R * Math.sqrt((i + 0.5) / 24.0);
            double y = ((c.age * 0.03 + i * 0.37) % 1.0) * 2.2;
            Vec3 at = c.onGround(new Vec3(Math.cos(a) * r, 0, Math.sin(a) * r), (float) y);
            c.billboard(Layer.HOT, at, 0.05f, 0, argb(0.5f * f * (float) (1 - y / 2.2), SAP));
        }
    }

    /** Root Cage: twelve roots rise round the ring, arch over and close into a dome, then break. */
    static void cage(SpellFx fx, FxCanvas c) {
        float age = c.age, f = c.fade(), R = c.size();
        float rise = Mth.clamp(age / 8f, 0, 1), close = Mth.clamp((age - 10) / 4f, 0, 1), brk = Mth.clamp((age - 28) / 10f, 0, 1);
        Vol.Q q = Vol.of(c);
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6;
            Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 b0 = c.onGround(out.scale(R), -0.2f);
            int n = 7;
            Vec3[] pts = new Vec3[n];
            double[] rad = new double[n];
            for (int i = 0; i < n; i++) {
                double u = i / (double) (n - 1) * rise;
                double inward = (close * 0.85) * Math.sin(u * Math.PI / 2) * R;
                double h = (3.2 + close * 0.6) * Math.sin(u * Math.PI * (0.5 + 0.25 * close));
                pts[i] = b0.add(out.scale(-inward * u)).add(0, h * (1 - brk * 0.8), 0);
                rad[i] = 0.32 * (1 - i / (double) n) + 0.04;
            }
            Vol.tube(q, Layer.GLOW, pts, rad, 6, (nn, uu, vv) -> argb(0.95f * f, Vol.shade(vv > 0.75 ? BARK_LIGHT : BARK, nn, 0.35f)));
            if (k % 2 == 0) c.ribbon(Layer.HOT, pts[1], pts[n - 2], 0.05f, 0.01f, argb(0.45f * f, SAP), argb(0, SAP));
        }
        if (close >= 1 && brk <= 0) c.ring(Layer.HOT, Vec3.ZERO, R * 0.5f, 0.2f, 32, argb(0.3f * f, SAP), true);
    }

    // ================================================================ Tidewyrm

    /** Tide Surge: a curling wall of water running out along the aim, foam on its crest, a wet stripe behind it. */
    static void wave(SpellFx fx, FxCanvas c) {
        float f = c.fade(), len = Math.max(1, c.len()), w = c.size();
        float front = Math.min(len, (c.age + 1) * len / 14f);
        float ebb = Mth.clamp((c.age - 14) / 8f, 0, 1);
        Vec3 fw = flatFwd(c), rt = new Vec3(-fw.z, 0, fw.x);
        float H = 2.3f * (1 - ebb);
        int seg = 10;
        Vec3[] crest = new Vec3[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double x = (i / (double) seg - 0.5) * 2 * w;
            double bow = -0.6 * (1 - Math.pow(x / w, 2));     // the middle runs ahead
            Vec3 foot = c.onGround(fw.scale(front - bow).add(rt.scale(x)), 0);
            crest[i] = foot.add(fw.scale(0.5)).add(0, H * (0.85 + 0.15 * Math.sin(c.age * 0.7 + i)), 0);
            if (i > 0) {
                Vec3 pf = c.onGround(fw.scale(front + 0.6 * (1 - Math.pow((x - 2 * w / seg) / w, 2))).add(rt.scale(x - 2 * w / seg)), 0);
                // the face of the wave from the ground up to the crest
                c.quad(Layer.GLOW, pf, foot, crest[i], crest[i - 1], argb(0.75f * f, TEAL));
                c.quad(Layer.INK, pf.add(fw.scale(-1.2)), foot.add(fw.scale(-1.2)), crest[i].add(fw.scale(-0.6)), crest[i - 1].add(fw.scale(-0.6)), argb(0.55f * f, DEEP));
                c.ribbon(Layer.HOT, crest[i - 1], crest[i], 0.22f, argb(0.6f * f, FOAM));
            }
        }
        // the wet stripe left behind, and spray thrown off the crest
        double back = Math.max(0, front - 4);
        gq(c, Layer.GLOW, fw.scale(back).add(rt.scale(-w)), fw.scale(front).add(rt.scale(-w)), fw.scale(front).add(rt.scale(w)), fw.scale(back).add(rt.scale(w)), argb(0.25f * f, DEEP), 0.03f);
        for (int i = 0; i <= seg; i += 2) {
            Vec3 sp = crest[i].add(fw.scale(0.4 + 0.3 * Math.sin(c.age + i))).add(0, 0.3 + 0.2 * Math.cos(c.age * 0.9 + i), 0);
            c.billboard(Layer.GLOW, sp, 0.25f, c.age * 20 + i * 30, argb(0.45f * f, FOAM));
        }
    }

    /** A school of shikigami fish circling its prey on tilted orbits, darting in and out. */
    static void swarm(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        int n = 12, school = c.style();
        Vol.Q q = Vol.of(c);
        for (int i = 0; i < n; i++) {
            double ph = i * Math.PI * 2 / n + school * 0.7;
            double sp = 0.22 + 0.04 * (i % 3);
            double a = ph + c.age * sp * (school == 0 ? 1 : -1);
            double r = 1.3 + 0.35 * Math.sin(c.age * 0.3 + i) - 0.5 * Math.max(0, Math.sin(c.age * 0.4 + i * 1.7));
            double y = 0.6 + (i % 4) * 0.35 + 0.15 * Math.sin(c.age * 0.5 + i);
            Vec3 at = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            Vec3 dir = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(school == 0 ? 1 : -1);
            Vec3 up = new Vec3(0, 1, 0), side = dir.cross(up);
            Vol.ellipsoid(q, Layer.GLOW, at, dir.scale(0.28), up.scale(0.1), side.scale(0.07), 1, 6, (nn, uu, vv) -> argb(0.95f * f, Vol.shade(nn.y > 0 ? FISH : DEEP, nn, 0.35f)));
            Vec3 tail = at.subtract(dir.scale(0.3));
            double wag = 0.12 * Math.sin(c.age * 2.4 + i);
            c.quad(Layer.GLOW, tail, tail.subtract(dir.scale(0.18)).add(side.scale(wag)).add(0, 0.12, 0), tail.subtract(dir.scale(0.22)).add(side.scale(wag)),
                    tail.subtract(dir.scale(0.18)).add(side.scale(wag)).add(0, -0.12, 0), argb(0.85f * f, TEAL));
            c.billboard(Layer.HOT, at.add(dir.scale(0.2)).add(0, 0.04, 0), 0.04f, 0, argb(0.8f * f, FOAM));
        }
    }

    /** Whirlpool: four spiral arms of water turning in to a dark eye, foam on the rim, spray rising in the middle. */
    static void whirl(SpellFx fx, FxCanvas c) {
        float f = c.fade(), R = c.size(), spin = c.age * 0.16f;
        sector(c, Layer.GLOW, new Vec3(0, 0, 1), 0, R, 0, Math.PI * 2, argb(0.3f * f, DEEP), 0.03f);
        sector(c, Layer.INK, new Vec3(0, 0, 1), 0, R * 0.25, 0, Math.PI * 2, argb(0.5f * f, 0x04161A), 0.04f);
        for (int k = 0; k < 4; k++) {
            Vec3 prev = null;
            for (int s = 0; s <= 24; s++) {
                double u = s / 24.0, r = R * (0.2 + 0.8 * u), a = k * Math.PI / 2 + u * 3.2 - spin;
                Vec3 p = c.onGround(new Vec3(Math.cos(a) * r, 0, Math.sin(a) * r), 0.06f);
                if (prev != null) {
                    c.ribbon(Layer.GLOW, prev, p, (float) (0.5 * u + 0.1), argb(0.55f * f, TEAL));
                    c.ribbon(Layer.HOT, prev.add(0, 0.01, 0), p.add(0, 0.01, 0), (float) (0.12 * u + 0.03), argb(0.45f * f, FOAM));
                }
                prev = p;
            }
        }
        c.ring(Layer.HOT, Vec3.ZERO, R, 0.3f, 48, argb(0.4f * f, FOAM), true);
        for (int i = 0; i < 10; i++) {
            double a = i * GOLDEN * 2 - spin * 2, y = ((c.age * 0.05 + i * 0.1) % 1.0) * 2.5;
            Vec3 at = c.onGround(new Vec3(Math.cos(a) * 0.5, 0, Math.sin(a) * 0.5), (float) y);
            c.billboard(Layer.GLOW, at, 0.22f, (float) (a * 57), argb(0.4f * f * (float) (1 - y / 2.5), FOAM));
        }
    }

    /** A burst of water: droplets thrown on arcs round the ring, a foam ring running out. */
    static void splash(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade(), R = c.size(), tt = c.age / 20f;
        c.ring(Layer.GLOW, Vec3.ZERO, R * Mth.sqrt(p), 0.5f, 48, argb(0.45f * f * (1 - p), TEAL), true);
        c.ring(Layer.HOT, Vec3.ZERO, R * Mth.sqrt(p), 0.15f, 48, argb(0.5f * f * (1 - p), FOAM), true);
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            double sp = R * 0.8 * (0.7 + 0.3 * ((i * 7) % 5) / 4.0);
            Vec3 at = c.onGround(new Vec3(Math.cos(a) * sp * tt, 0, Math.sin(a) * sp * tt), 0).add(0, Math.max(0, 4.5 * tt - 6 * tt * tt), 0);
            c.billboard(Layer.GLOW, at, 0.2f, i * 20, argb(0.7f * f, i % 3 == 0 ? FOAM : FISH));
        }
    }

    /** A sure-hit bite: a fish breaks the surface beside its prey, arcs over and snaps at the body. */
    static void bite(SpellFx fx, FxCanvas c) {
        float u = Mth.clamp(c.age / 9f, 0, 1), f = c.fade(), H = Math.max(1f, c.size());
        double a = (c.style() % 360) * Math.PI / 180;
        Vec3 from = new Vec3(Math.sin(a) * 2.2, 0, Math.cos(a) * 2.2), to = new Vec3(0, H * 0.6, 0);
        Vec3 at = from.scale(1 - u).add(to.scale(u)).add(0, 1.6 * 4 * u * (1 - u), 0);
        Vec3 dir = to.subtract(from).normalize();
        Vol.Q q = Vol.of(c);
        Vec3 up = new Vec3(0, 1, 0), side = dir.cross(up).normalize();
        Vol.ellipsoid(q, Layer.GLOW, at, dir.scale(0.45), up.scale(0.18), side.scale(0.13), 1, 7, (nn, uu, vv) -> argb(f, Vol.shade(nn.y > 0 ? FISH : DEEP, nn, 0.35f)));
        double jaw = u > 0.8 ? 0.05 : 0.25;
        Vec3 snout = at.add(dir.scale(0.45));
        c.quad(Layer.INK, snout, snout.add(dir.scale(0.3)).add(0, jaw, 0), snout.add(dir.scale(0.3)).add(side.scale(0.1)), snout.add(side.scale(0.1)), argb(0.9f * f, 0x02080A));
        c.quad(Layer.INK, snout, snout.add(dir.scale(0.3)).add(0, -jaw, 0), snout.add(dir.scale(0.3)).add(side.scale(-0.1)), snout.add(side.scale(-0.1)), argb(0.9f * f, 0x02080A));
        if (u < 0.4) c.ring(Layer.HOT, from, 0.6f + u, 0.12f, 20, argb(0.5f * f, FOAM), true);
        for (int i = 0; i < 6; i++) c.billboard(Layer.GLOW, at.subtract(dir.scale(0.3 + i * 0.18)).add(0, -0.05 * i, 0), 0.08f, i * 50, argb(0.6f * f * (1 - i / 6f), FOAM));
    }

    // ================================================================ Cindercrown

    /** The crown's horns blazing: five flame tongues licking up over the head, a heat ring round them. */
    static void crown(SpellFx fx, FxCanvas c) {
        float f = c.fade(), g = Mth.clamp(c.age / 6f, 0, 1) * (c.style() == 1 ? 0.7f : 1f);
        Vol.Q q = Vol.of(c);
        Vec3 top = new Vec3(0, 0.6, 0);
        for (int k = 0; k < 5; k++) {
            double a = k * Math.PI * 2 / 5 + c.age * 0.05;
            Vec3 b0 = top.add(Math.sin(a) * 0.3, 0, Math.cos(a) * 0.3);
            for (int j = 0; j < 4; j++) {
                double h = (0.25 + j * 0.28) * g * (1 + 0.2 * Math.sin(c.age * 0.8 + k + j));
                Vec3 p = b0.add(Math.sin(a) * 0.12 * j, h, Math.cos(a) * 0.12 * j);
                float r = 0.2f * (1 - j / 4.5f) * g;
                Vol.blob(q, j < 2 ? Layer.HOT : Layer.GLOW, p, r, argb(0.7f * f, j < 2 ? GOLD : MAGMA), argb(0, MAGMA), 8, 0.25f, k * 4 + j);
            }
        }
        c.ring(Layer.GLOW, top, 0.55f, 0.08f, 24, argb(0.5f * f, MAGMA), false);
    }

    /** Crown Flare: a ring of flame tongues runs out over the ground, a char ring left behind it, embers. */
    static void flare(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade(), R = c.size();
        float front = R * Mth.sqrt(Mth.clamp(p * 1.8f, 0, 1));
        Vol.Q q = Vol.of(c);
        sector(c, Layer.INK, new Vec3(0, 0, 1), Math.max(0, front - 1.4), front, 0, Math.PI * 2, argb(0.5f * f, CHAR), 0.03f);
        int n = Math.max(12, (int) (front * 5));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            Vec3 b0 = c.onGround(new Vec3(Math.cos(a) * front, 0, Math.sin(a) * front), 0);
            float h = 1.4f * (1 - p) * (0.7f + 0.3f * Mth.sin(c.age * 0.9f + i));
            for (int j = 0; j < 3; j++) {
                Vec3 at = b0.add(0, h * (0.2 + j * 0.35), 0);
                Vol.blob(q, j == 0 ? Layer.HOT : Layer.GLOW, at, 0.35f * (1 - j * 0.25f), argb(0.75f * f, j == 0 ? GOLD : MAGMA), argb(0, MAGMA), 8, 0.3f, i * 3 + j);
            }
        }
        for (int i = 0; i < 16; i++) {
            double a = i * GOLDEN * 2, y = ((c.age * 0.06 + i * 0.13) % 1.0) * 3;
            Vec3 at = c.onGround(new Vec3(Math.cos(a) * front * 0.8, 0, Math.sin(a) * front * 0.8), (float) y);
            c.billboard(Layer.HOT, at, 0.06f, 0, argb(0.7f * f * (float) (1 - y / 3), GOLD));
        }
    }

    /** Magma Palm: a cone of fire bursting forward out of the open hand. */
    static void palm(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade(), L = c.size();
        Vol.Q q = Vol.of(c);
        for (int i = 0; i < 10; i++) {
            float u = i / 9f;
            float d = L * u * Mth.clamp(p * 2.5f, 0, 1);
            float r = 0.25f + 0.8f * u;
            Vec3 at = c.local(Math.sin(i * 2.1) * r * 0.3, Math.cos(i * 1.7) * r * 0.2, d);
            Vol.blob(q, u < 0.4 ? Layer.HOT : Layer.GLOW, at, r * (1 - p * 0.5f), argb(0.75f * f * (1 - u * 0.4f), u < 0.4 ? GOLD : MAGMA), argb(0, MAGMA), 9, 0.3f, i);
        }
        Vol.blob(q, Layer.INK, c.local(0, 0.3, L * 0.9), 0.8f * p, argb(0.4f * f * p, 0x2A1A14), argb(0, 0x2A1A14), 9, 0.4f, 99);
    }

    // ================================================================ Patchwork

    /** Stitch Lash: the bone blade's path, a dark cut with a stitched cyan edge, from the shoulder along the aim. */
    static void lash(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade(), L = c.size();
        float reach = L * Mth.clamp(p * 3f, 0, 1);
        Vec3 prev = null;
        for (int s = 0; s <= 16; s++) {
            float u = s / 16f;
            if (u * L > reach) break;
            Vec3 q = c.local(Math.sin(u * 3.0) * 0.6 * (1 - u), -0.8 * u, u * L);
            if (prev != null) {
                c.ribbon(Layer.INK, prev, q, 0.35f * (1 - u) + 0.08f, argb(0.7f * f, 0x0A0A10));
                c.ribbon(Layer.GLOW, prev, q, 0.2f * (1 - u) + 0.05f, argb(0.8f * f, BONE));
                if (s % 2 == 0) c.ribbon(Layer.HOT, prev.add(0, 0.12, 0), q.add(0, 0.12, 0), 0.04f, argb(0.6f * f, STITCH));
            }
            prev = q;
        }
    }

    /** Spike Shell: bone spikes burst out of the body in three tiers and pull back. */
    static void spikes(SpellFx fx, FxCanvas c) {
        float age = c.age, f = c.fade(), R = c.size();
        float out = Mth.clamp(age / 3f, 0, 1) * (1 - Mth.clamp((age - 12) / 8f, 0, 1));
        Vol.Q q = Vol.of(c);
        for (int tier = 0; tier < 3; tier++) {
            int n = 8 + tier * 2;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI * 2 / n + tier * 0.3;
                double y = 0.6 + tier * 0.7, tilt = 0.4 - tier * 0.35;
                Vec3 dir = new Vec3(Math.cos(a), tilt, Math.sin(a)).normalize();
                Vec3 b0 = new Vec3(Math.cos(a) * 0.4, y, Math.sin(a) * 0.4);
                Vol.cone(q, Layer.GLOW, b0, b0.add(dir.scale(R * 0.75 * out)), 0.16, 0.01, 5, (nn, uu, vv) -> argb(0.95f * f, Vol.shade(BONE, nn, 0.4f)));
            }
        }
        c.ring(Layer.HOT, Vec3.ZERO, R * out, 0.1f, 40, argb(0.4f * f, STITCH), true);
    }

    /** Patchwork's phase turn: cyan threads unspool from the body in spirals and drift out, flecks of soul. */
    static void unravel(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade(), R = c.size();
        for (int k = 0; k < 8; k++) {
            Vec3 prev = null;
            for (int s = 0; s <= 16; s++) {
                float u = s / 16f;
                double r = 0.4 + u * R * p, a = k * Math.PI / 4 + u * 4 + c.age * 0.1;
                Vec3 q = new Vec3(Math.cos(a) * r, 0.4 + u * 2.4 + 0.3 * Math.sin(u * 8 + k), Math.sin(a) * r);
                if (prev != null) c.ribbon(Layer.HOT, prev, q, 0.05f, argb(0.65f * f * (1 - u * 0.6f), STITCH));
                prev = q;
            }
        }
        Vol.Q q = Vol.of(c);
        for (int i = 0; i < 10; i++) {
            double a = i * GOLDEN * 2, r = R * p * (0.4 + 0.6 * ((i * 3) % 7) / 6.0);
            Vec3 at = new Vec3(Math.cos(a) * r, 1 + (i % 4) * 0.5 + p, Math.sin(a) * r);
            Vol.blob(q, Layer.GLOW, at, 0.25f, argb(0.4f * f * (1 - p), Pal.lerp(FLESH, STITCH, 0.4f)), argb(0, STITCH), 8, 0.3f, i);
        }
    }
}
