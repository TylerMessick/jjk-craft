package com.tylermessick.jjkcraft.client.spell.flames;

import com.tylermessick.jjkcraft.client.fx.Shake;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.client.spell.blood.Vol;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.flames.DfFx;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import static com.tylermessick.jjkcraft.client.spell.blood.Vol.argb;

/**
 * Disaster Flames' shapes. Palette (Design tab): fire #FF6A00 to #FFD23F, accent #FF3A00, ash #3B3B3B: smoke is always
 * dark, never gray-white. Fire is layered (a deep orange body on the alpha layer, a yellow-orange heart on the additive
 * layer under the HOT cap, dark ash rolling off the top), so no flame or lava ever burns to white.
 */
public final class FlameKinds {
    private FlameKinds() {}

    static final int ORANGE = 0xFF6A00, YELLOW = 0xFFD23F, RED = 0xFF3A00, EMBER = 0xC22A00, CHAR = 0x2A1208, ASH = 0x3B3B3B,
            SOOT = 0x1E1A18, CRUST = 0x3A1606, MAGMA = 0xFF7A10;

    public static void register() {
        SpellKinds.register(DfFx.INSECT, FlameKinds::insect);
        SpellKinds.register(DfFx.BURST, FlameKinds::burst);
        SpellKinds.register(DfFx.MARK, FlameKinds::mark);
        SpellKinds.register(DfFx.ERUPTION, FlameKinds::eruption);
        SpellKinds.register(DfFx.LAVA, FlameKinds::lava);
        SpellKinds.register(DfFx.BREATH, FlameKinds::breath);
        SpellKinds.register(DfFx.METEOR, FlameKinds::meteor);
        SpellKinds.register(DfFx.SHADOW, FlameKinds::shadow);
        SpellKinds.register(DfFx.IMPACT, FlameKinds::impact);
        SpellKinds.register(DfFx.SEAR, FlameKinds::sear);
    }

    /** Fire colour along a flame's life: yellow heart, orange, red, then ember. */
    static int fire(float u) {
        if (u < 0.3f) return Pal.lerp(YELLOW, ORANGE, u / 0.3f);
        if (u < 0.65f) return Pal.lerp(ORANGE, RED, (u - 0.3f) / 0.35f);
        return Pal.lerp(RED, EMBER, (u - 0.65f) / 0.35f);
    }

    /** One flame puff: a deep body and a smaller hot heart, both soft round blobs. */
    static void puff(Vol.Q q, Vec3 at, double r, float u, float a, int seed) {
        int body = fire(Math.min(1, u + 0.15f));
        Vol.blob(q, Layer.GLOW, at, r, argb(0.75f * a, body), argb(0, Pal.lerp(body, RED, 0.5f)), 10, 0.3f, seed);
        if (u < 0.7f) Vol.blob(q, Layer.HOT, at, r * 0.55, argb(0.55f * a * (1 - u), fire(u)), argb(0, ORANGE), 9, 0.25f, seed + 5);
    }

    /** Dark ash smoke (alpha layer, never pale). */
    static void smoke(Vol.Q q, Vec3 at, double r, float a, int seed) {
        Vol.blob(q, Layer.INK, at, r, argb(0.55f * a, SOOT), argb(0, ASH), 11, 0.35f, seed);
    }

    // ---------------------------------------------------------------- Ember Insects

    /**
     * A fire insect: a glowing segmented body (head, thorax, swollen abdomen with dark bands), two pairs of flickering
     * wings of flame, six short legs, and a flame trail flickering off behind it.
     */
    static void insect(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float s = c.size(), t = c.age;
        Vec3 f = c.fwd(), r = c.right(), u = c.up();
        int i = fx.style();
        Vol.Paint shell = (n, uu, vv) -> {
            float l = Vol.lit(n, 0.35f);
            boolean band = ((int) (vv * 6)) % 2 == 0;
            return argb(0.97f, band ? Pal.lerp(CHAR, EMBER, l) : Pal.lerp(EMBER, MAGMA, l));
        };
        Vec3 head = f.scale(s * 0.75), thorax = Vec3.ZERO, abd = f.scale(-s * 0.85);
        Vol.ellipsoid(q, Layer.GLOW, abd, f.scale(1.4), r, u, s * 0.5, 10, shell);
        Vol.sphere(q, Layer.GLOW, thorax, s * 0.36, 8, shell);
        Vol.sphere(q, Layer.GLOW, head, s * 0.26, 8, (n, uu, vv) -> argb(0.97f, Pal.lerp(CHAR, EMBER, Vol.lit(n, 0.3f))));
        // glowing heart showing through the abdomen and eyes
        Vol.blob(q, Layer.HOT, abd, s * 0.55, argb(0.65f, ORANGE), argb(0, RED), 10, 0.1f, i);
        Vol.blob(q, Layer.HOT, head.add(f.scale(s * 0.18)).add(r.scale(s * 0.12)), s * 0.08, argb(0.8f, YELLOW), argb(0, ORANGE), 6, 0, 0);
        Vol.blob(q, Layer.HOT, head.add(f.scale(s * 0.18)).add(r.scale(-s * 0.12)), s * 0.08, argb(0.8f, YELLOW), argb(0, ORANGE), 6, 0, 0);
        // wings: two pairs of flame-membrane blades beating fast
        float beat = (float) Math.sin(t * 2.6 + i * 1.7);
        for (int side = -1; side <= 1; side += 2) {
            for (int pair = 0; pair < 2; pair++) {
                double ang = Math.toRadians(20 + 45 * beat) * (pair == 0 ? 1 : 0.8);
                Vec3 out = Vol.rot(r.scale(side), f, side * ang);
                Vec3 root = thorax.add(u.scale(s * 0.2)).add(f.scale(pair == 0 ? s * 0.1 : -s * 0.2));
                Vec3 tip = root.add(out.scale(s * (pair == 0 ? 1.9 : 1.5))).add(f.scale(-s * (pair == 0 ? 0.5 : 0.8)));
                Vec3 back = root.add(f.scale(-s * 0.7)).add(out.scale(s * 0.6));
                c.quad(Layer.GLOW, root, tip, back, back, argb(0.45f, Pal.lerp(ORANGE, YELLOW, 0.4f)));
                c.quad(Layer.HOT, root, root.lerp(tip, 0.85), root.lerp(back, 0.7), root.lerp(back, 0.7), argb(0.3f, YELLOW));
            }
            // legs
            for (int k = 0; k < 3; k++) {
                Vec3 root = thorax.add(f.scale(s * (0.15 - k * 0.2))).add(u.scale(-s * 0.15));
                Vec3 knee = root.add(r.scale(side * s * 0.45)).add(u.scale(-s * 0.1));
                Vec3 foot = knee.add(r.scale(side * s * 0.15)).add(u.scale(-s * 0.35)).add(f.scale(-s * 0.1 * k));
                c.ribbon(Layer.GLOW, root, knee, 0.03f, 0.025f, argb(0.95f, CHAR), argb(0.95f, CHAR));
                c.ribbon(Layer.GLOW, knee, foot, 0.025f, 0.01f, argb(0.95f, CHAR), argb(0.9f, EMBER));
            }
        }
        // the trail: flame licks streaming back, smoke at the end
        for (int k = 0; k < 7; k++) {
            float uu = k / 7f;
            Vec3 p = abd.add(f.scale(-s * (0.6 + k * 0.55))).add(r.scale(Math.sin(t * 0.8 + k) * s * 0.15 * uu)).add(u.scale(s * 0.1 * k * uu));
            if (k < 5) puff(q, p, s * (0.45 - k * 0.04), 0.25f + uu * 0.75f, 0.8f * (1 - uu), i * 17 + k);
            else smoke(q, p.add(u.scale(s * 0.2)), s * 0.5, 0.5f * (1 - uu), i * 17 + k);
        }
    }

    /** A burst of fire: a ball of flame folding outward, a hot heart, sparks, and dark smoke rolling up off it. */
    static void burst(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float p = c.progress(), r = c.size(), t = c.age;
        Random rnd = new Random(fx.getId() * 131L);
        float e = 1 - (1 - p) * (1 - p);
        for (int k = 0; k < 10; k++) {
            Vec3 d = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() * 0.6 + 0.3, rnd.nextGaussian()).normalize();
            Vec3 at = d.scale(r * 0.7 * e).add(0, p * r * 0.4, 0);
            puff(q, at, r * (0.45 + 0.25 * rnd.nextDouble()) * (0.6 + 0.6 * e), 0.15f + p * 0.85f, 1 - p * p, k + fx.getId());
        }
        if (t < 4) Vol.blob(q, Layer.HOT, Vec3.ZERO, r * (0.6 + t * 0.2), argb(0.6f * (1 - t / 4f), YELLOW), argb(0, ORANGE), 12, 0.2f, 3);
        for (int k = 0; k < 6; k++) {
            Vec3 at = new Vec3(rnd.nextGaussian() * r * 0.4, r * (0.4 + p * 1.6) + k * 0.1, rnd.nextGaussian() * r * 0.4);
            smoke(q, at, r * (0.35 + p * 0.5), Mth.clamp((p - 0.15f) * 2, 0, 1) * (1 - p), k * 7 + fx.getId());
        }
        for (int k = 0; k < 12; k++) {
            Vec3 d = new Vec3(rnd.nextGaussian(), rnd.nextGaussian() * 0.5 + 0.5, rnd.nextGaussian()).normalize();
            Vec3 a = d.scale(r * 1.4 * e), b = d.scale(r * 1.4 * e + 0.25).add(0, -0.3 * p * p, 0);
            c.ribbon(Layer.HOT, a, b, 0.05f, 0.01f, argb(0.7f * (1 - p), YELLOW), argb(0, ORANGE));
        }
    }

    // ---------------------------------------------------------------- Volcano

    /** The telegraph: jagged seams crack outward from the point, glowing hotter; heat shimmer and embers rise off them. */
    static void mark(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), t = c.age, T = Math.max(1, c.len());
        float k = Mth.clamp(t / T, 0, 1);
        Random rnd = new Random(fx.getId() * 53L);
        int arms = 9;
        for (int a = 0; a < arms; a++) {
            double ang = Math.PI * 2 * a / arms + rnd.nextDouble() * 0.4;
            double len = R * (0.55 + rnd.nextDouble() * 0.6) * Math.min(1, k * 1.6);
            Vec3 prev = c.onGround(Vec3.ZERO, 0.03f);
            int steps = 6;
            for (int s = 1; s <= steps; s++) {
                double u = s / (double) steps;
                double jit = (rnd.nextDouble() - 0.5) * 0.5;
                Vec3 pt = new Vec3(Math.cos(ang + jit * 0.5) * len * u, 0, Math.sin(ang + jit * 0.5) * len * u);
                pt = c.onGround(pt, 0.03f);
                float w = (float) (0.22 * (1 - u * 0.7) * (0.4 + k));
                c.ribbon(Layer.GLOW, prev, pt, w * 1.8f, w * 1.4f, argb(0.6f, CHAR), argb(0.5f, CHAR));
                c.ribbon(Layer.HOT, prev.add(0, 0.01, 0), pt.add(0, 0.01, 0), w, w * 0.7f, argb(0.4f + 0.45f * k, fire(0.3f - 0.3f * k)), argb(0.3f + 0.4f * k, ORANGE));
                prev = pt;
            }
        }
        // the heart of the mark glows up and bulges
        Vec3 ctr = c.onGround(Vec3.ZERO, 0.05f);
        Vol.blob(q, Layer.HOT, ctr.add(0, 0.1, 0), R * 0.45 * (0.4 + k), argb(0.35f + 0.35f * k, ORANGE), argb(0, RED), 12, 0.2f, 1);
        c.ring(Layer.GLOW, Vec3.ZERO, R, 0.18f, 36, argb(0.35f * k, RED), true);
        for (int e = 0; e < 10; e++) {
            float ph = (t * 0.05f + rnd.nextFloat()) % 1f;
            Vec3 at = c.onGround(new Vec3(rnd.nextGaussian() * R * 0.4, 0, rnd.nextGaussian() * R * 0.4), (float) (ph * 2.2));
            Vol.blob(q, Layer.HOT, at, 0.05, argb(0.8f * (1 - ph) * k, YELLOW), argb(0, ORANGE), 6, 0, e);
        }
    }

    /**
     * The eruption: a column of magma bursting up (a fat tube of fire with a hot core) that peaks and collapses, gobs of
     * lava flung out on arcs, a ring of rock chunks, and a thick dark plume climbing over it.
     */
    static void eruption(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), t = c.age, p = c.progress();
        Random rnd = new Random(fx.getId() * 41L);
        Vec3 base = c.onGround(Vec3.ZERO, 0);
        float rise = Mth.clamp(t / 4f, 0, 1), fall = Mth.clamp((t - 10) / 14f, 0, 1);
        double H = R * 2.6 * rise * (1 - fall * 0.85);
        if (H > 0.2) {
            int n = 8;
            Vec3[] pts = new Vec3[n + 1];
            double[] rad = new double[n + 1];
            for (int k = 0; k <= n; k++) {
                double u = k / (double) n;
                pts[k] = base.add(Math.sin(u * 5 + t * 0.6) * 0.15, H * u, Math.cos(u * 4 + t * 0.5) * 0.15);
                rad[k] = R * 0.55 * (1 - u * 0.5) * (1 - fall * 0.5) * (1 + 0.15 * Math.sin(u * 12 - t));
            }
            Vol.tube(q, Layer.GLOW, pts, rad, 10, (nn, u, v) -> argb(0.85f, fire(0.35f + (float) v * 0.4f)));
            double[] core = rad.clone();
            for (int k = 0; k < core.length; k++) core[k] *= 0.55;
            Vol.tube(q, Layer.HOT, pts, core, 8, (nn, u, v) -> argb(0.55f, fire((float) v * 0.4f)));
            for (int k = 0; k < 6; k++) puff(q, base.add(rnd.nextGaussian() * R * 0.3, H * (0.6 + k * 0.08), rnd.nextGaussian() * R * 0.3), R * 0.6, 0.3f + k * 0.1f, 0.9f, k);
        }
        // lava gobs on arcs
        for (int k = 0; k < 14; k++) {
            double a = rnd.nextDouble() * Math.PI * 2, sp = 0.15 + rnd.nextDouble() * 0.2, up = 0.35 + rnd.nextDouble() * 0.35;
            double tt = t * 0.9;
            double y = up * tt - 0.03 * tt * tt;
            if (y < -0.5) continue;
            Vec3 at = base.add(Math.cos(a) * sp * tt * R / 3, y, Math.sin(a) * sp * tt * R / 3);
            Vol.sphere(q, Layer.GLOW, at, 0.12 + rnd.nextDouble() * 0.12, 7, (nn, u, v) -> argb(0.97f, Pal.lerp(CRUST, MAGMA, Vol.lit(nn, 0.5f))));
            Vol.blob(q, Layer.HOT, at, 0.18, argb(0.45f, ORANGE), argb(0, RED), 6, 0, k);
        }
        // the plume
        for (int k = 0; k < 12; k++) {
            float ph = Mth.clamp((t - 2 - k * 0.6f) / 30f, 0, 1);
            if (ph <= 0) continue;
            Vec3 at = base.add(rnd.nextGaussian() * R * 0.35, R * 1.2 + ph * R * 3.2 + k * 0.25, rnd.nextGaussian() * R * 0.35);
            smoke(q, at, R * (0.5 + ph * 0.9), (1 - ph) * (1 - p * 0.5f), k * 3 + fx.getId());
        }
        if (t < 3) c.ring(Layer.HOT, Vec3.ZERO, R * (0.6f + t * 0.4f), 0.4f, 36, argb(0.5f * (1 - t / 3), ORANGE), true);
    }

    /**
     * A lava pool lying on the ground: a mesh of patches, each a dark cooling crust plate or a bright channel between
     * them by a slow moving noise; the rim cools to black rock; bubbles swell and pop. It crusts over as it ends.
     */
    static void lava(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), t = c.age, life = Math.max(1, fx.life());
        float in = Mth.clamp(t / 6f, 0, 1), cool = Mth.clamp((t - (life - 20)) / 20f, 0, 1);
        int rings = 7, seg = 28;
        for (int j = 0; j < rings; j++) {
            double r0 = R * in * j / rings, r1 = R * in * (j + 1) / rings;
            for (int i = 0; i < seg; i++) {
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
                double wob0 = 1 + 0.1 * Math.sin(a0 * 3 + fx.getId()), wob1 = 1 + 0.1 * Math.sin(a1 * 3 + fx.getId());
                Vec3 p00 = c.onGround(new Vec3(Math.cos(a0) * r0 * wob0, 0, Math.sin(a0) * r0 * wob0), 0.04f);
                Vec3 p10 = c.onGround(new Vec3(Math.cos(a1) * r0 * wob1, 0, Math.sin(a1) * r0 * wob1), 0.04f);
                Vec3 p11 = c.onGround(new Vec3(Math.cos(a1) * r1 * wob1, 0, Math.sin(a1) * r1 * wob1), 0.04f);
                Vec3 p01 = c.onGround(new Vec3(Math.cos(a0) * r1 * wob0, 0, Math.sin(a0) * r1 * wob0), 0.04f);
                double mx = Math.cos((a0 + a1) / 2) * (r0 + r1) / 2, mz = Math.sin((a0 + a1) / 2) * (r0 + r1) / 2;
                double nse = Math.sin(mx * 2.1 + t * 0.05) * Math.cos(mz * 1.7 - t * 0.04) + 0.5 * Math.sin(mx * 4.3 - mz * 3.1 + t * 0.09);
                float edge = (float) ((j + 0.5) / rings);
                boolean channel = nse > 0.35 - edge * 0.5 - cool;
                int col = channel ? fire(0.25f + edge * 0.4f + cool * 0.5f) : Pal.lerp(CRUST, CHAR, edge);
                c.quad(Layer.GLOW, p00, p10, p11, p01, argb(0.97f, col));
                if (channel && edge < 0.9f) c.quad(Layer.HOT, p00.add(0, 0.01, 0), p10.add(0, 0.01, 0), p11.add(0, 0.01, 0), p01.add(0, 0.01, 0),
                        argb(0.35f * (1 - cool) * (1 - edge), ORANGE));
            }
        }
        Random rnd = new Random(fx.getId() * 3L);
        for (int k = 0; k < 6; k++) {
            float ph = (t * 0.06f + rnd.nextFloat()) % 1f;
            Vec3 at = c.onGround(new Vec3(rnd.nextGaussian() * R * 0.35, 0, rnd.nextGaussian() * R * 0.35), 0.05f);
            double br = 0.08 + ph * 0.18;
            if (ph < 0.85f) Vol.sphere(q, Layer.GLOW, at, br, 8, (nn, u, v) -> nn.y < -0.1 ? 0 : argb(0.95f * (1 - cool), Pal.lerp(EMBER, MAGMA, Vol.lit(nn, 0.5f))));
            else Vol.blob(q, Layer.HOT, at.add(0, 0.1, 0), 0.3, argb(0.5f, YELLOW), argb(0, ORANGE), 8, 0.3f, k);
        }
        // heat glow over the pool
        Vol.blob(q, Layer.GLOW, c.onGround(Vec3.ZERO, 0.6f), R * 0.9, argb(0.12f * in * (1 - cool), ORANGE), argb(0, RED), 14, 0.1f, 2);
    }

    // ---------------------------------------------------------------- Flame Breath

    /**
     * The breath: flame puffs pour from the mouth along the look in a widening cone, each puff carried out and swelling
     * as it cools from a yellow heart through orange and red; licks curl at the edge and dark smoke peels off the end.
     */
    static void breath(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        Vol.Q q = Vol.of(c);
        float len = c.len(), half = (float) Math.toRadians(c.size()), t = c.age;
        Vec3 look = c.fwd();
        double eye = e.getEyeHeight() - 0.18 * e.getScale();
        boolean self = e == Minecraft.getInstance().player && !c.camera.isDetached();
        Vec3 mouth = new Vec3(0, eye, 0).add(look.scale(self ? 0.75 : 0.32));
        Vec3[] b = Vol.basis(look);
        float in = Mth.clamp(t / 4f, 0, 1);
        int N = 46;
        for (int i = 0; i < N; i++) {
            float u = ((t * 0.09f + i / (float) N * 1.7f) % 1f);
            double dist = len * u * in;
            double spread = Math.tan(half) * dist * (0.4 + 0.6 * ((i * 0.618f) % 1f));
            double ang = i * 2.39996 + u * 2.5;
            Vec3 at = mouth.add(look.scale(dist)).add(b[0].scale(Math.cos(ang) * spread)).add(b[1].scale(Math.sin(ang) * spread)).add(0, u * u * 0.5, 0);
            double r = 0.12 + u * 0.75;
            float a = Mth.clamp(u * 8, 0, 1) * (1 - u * u) * in;
            if (u < 0.85f) puff(q, at, r, u, a, i);
            else smoke(q, at.add(0, 0.3, 0), r * 1.2, (1 - u) * 5 * in, i);
        }
        // a hot ribbon of flame at the lips
        c.ribbon(Layer.HOT, mouth, mouth.add(look.scale(1.2 * in)), 0.18f, 0.35f, argb(0.6f, YELLOW), argb(0.3f, ORANGE));
    }

    // ---------------------------------------------------------------- Maximum: Meteor

    /**
     * The meteor: a huge rough rock of dark crust split by glowing magma seams (the surface noise decides crust or seam),
     * its leading face blazing, a heat envelope around it, and a thick trail of fire and dark smoke streaming up behind.
     */
    static void meteor(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), t = c.age, T = Math.max(1, c.len());
        float k = Mth.clamp(t / T, 0, 1);
        float form = Mth.clamp(t / 6f, 0, 1);
        double r = R * (0.5 + 0.5 * form);
        int seed = fx.getId();
        Vol.Paint rock = (n, u, v) -> {
            double nz = Math.sin(n.x * 5.3 + seed) * Math.cos(n.y * 4.7) + Math.sin(n.z * 6.1 - n.x * 2.3) * 0.7;
            boolean seam = Math.abs(nz) < 0.18;
            float lead = (float) Math.max(0, -n.y); // the underside, ploughing through the air, blazes
            if (seam || lead > 0.75f) return argb(0.98f, fire(0.15f + (seam ? 0.1f : 0.3f) * (1 - lead)));
            return argb(0.98f, Pal.lerp(CHAR, CRUST, Vol.lit(n, 0.25f) + lead * 0.5f));
        };
        // lumpy: an ellipsoid with a wobble per axis, slowly tumbling
        double tum = t * 0.04;
        Vec3 ax = new Vec3(Math.cos(tum), 0, Math.sin(tum)), az = new Vec3(-Math.sin(tum), 0, Math.cos(tum));
        Vol.ellipsoid(q, Layer.GLOW, Vec3.ZERO, ax.scale(1.08), new Vec3(0, 0.92, 0), az.scale(1.0), r, 22, rock);
        for (int i = 0; i < 6; i++) {
            Vec3 d = Vol.rot(new Vec3(1, 0.3 * (i % 3 - 1), 0).normalize(), new Vec3(0, 1, 0), i * 1.05 + tum);
            Vol.sphere(q, Layer.GLOW, d.scale(r * 0.82), r * 0.42, 12, rock);
        }
        Vol.sphere(q, Layer.GLOW, Vec3.ZERO, r * 1.28, 16, (n, u, v) -> argb((0.12f + 0.25f * (float) Math.max(0, -n.y)) * form, ORANGE));
        Vol.blob(q, Layer.HOT, new Vec3(0, -r * 0.85, 0), r * 0.9, argb(0.45f * form, ORANGE), argb(0, RED), 14, 0.25f, seed);
        // trail: fire close behind, dark smoke above it, as long as it has fallen
        Random rnd = new Random(seed * 7L);
        double trail = Math.min(40, 6 + t * 2.5);
        for (int i = 0; i < 26; i++) {
            double u = i / 26.0;
            Vec3 at = new Vec3(rnd.nextGaussian() * r * 0.35 * (1 + u), r * 0.6 + u * trail, rnd.nextGaussian() * r * 0.35 * (1 + u));
            if (u < 0.35) puff(q, at, r * (0.8 + u), (float) (u * 2.2), form * (1 - (float) u), i + seed);
            else smoke(q, at, r * (0.9 + u * 1.4), form * (1 - (float) u) * 0.9f, i + seed);
        }
        if (k > 0.9f) Vol.blob(q, Layer.HOT, new Vec3(0, -r, 0), r * 1.4, argb(0.4f * (k - 0.9f) * 10, YELLOW), argb(0, ORANGE), 16, 0.2f, 1);
    }

    /** The meteor's shadow on the ground, darkening and tightening as it falls, ringed by a growing heat glow. */
    static void shadow(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), t = c.age, T = Math.max(1, c.len());
        float k = Mth.clamp(t / T, 0, 1);
        double r = R * (1.6 - 0.8 * k);
        int seg = 32, rings = 4;
        for (int j = 0; j < rings; j++) {
            double r0 = r * j / rings, r1 = r * (j + 1) / rings;
            float a0 = 0.6f * k * (1 - j / (float) rings), a1 = 0.6f * k * (1 - (j + 1) / (float) rings);
            for (int i = 0; i < seg; i++) {
                double u0 = Math.PI * 2 * i / seg, u1 = Math.PI * 2 * (i + 1) / seg;
                Vec3 i0 = c.onGround(new Vec3(Math.cos(u0) * r0, 0, Math.sin(u0) * r0), 0.05f), i1 = c.onGround(new Vec3(Math.cos(u1) * r0, 0, Math.sin(u1) * r0), 0.05f);
                Vec3 o1 = c.onGround(new Vec3(Math.cos(u1) * r1, 0, Math.sin(u1) * r1), 0.05f), o0 = c.onGround(new Vec3(Math.cos(u0) * r1, 0, Math.sin(u0) * r1), 0.05f);
                Vol.ringQuad(q, Layer.INK, i0, i1, o1, o0, argb(a0, SOOT), argb(a1, SOOT));
            }
        }
        c.ring(Layer.HOT, Vec3.ZERO, (float) (R * (0.6 + k)), 0.35f + k, 40, argb(0.25f + 0.35f * k, ORANGE), true);
        c.ring(Layer.GLOW, Vec3.ZERO, (float) (R * (0.8 + k * 1.2)), 0.8f, 40, argb(0.2f * k, RED), true);
    }

    private static final Set<Integer> SHOOK = new HashSet<>();

    /**
     * The impact (size = radius, len = fire field radius, life = the field's): a blinding orange dome for a few ticks
     * (capped, never white), a shock ring racing out on the ground, a wall of dark dust rolling outward and rising,
     * thrown rocks, then the fire field: tongues of flame flickering over the crater until it burns out.
     */
    static void impact(SpellFx fx, FxCanvas c) {
        Vol.Q q = Vol.of(c);
        float R = c.size(), FR = Math.max(R, c.len()), t = c.age, life = Math.max(1, fx.life());
        if (SHOOK.add(fx.getId())) {
            double d = c.cam.length();
            if (d < 90) Shake.add((float) (0.9 * (1 - d / 90)), 1.2f);
            if (SHOOK.size() > 64) SHOOK.clear();
        }
        Random rnd = new Random(fx.getId() * 911L);
        // flash dome
        if (t < 8) {
            float k = t / 8f;
            Vol.sphere(q, Layer.HOT, Vec3.ZERO, R * (0.4 + 0.9 * k), 20, (n, u, v) -> n.y < -0.2 ? 0 : argb(0.5f * (1 - k), fire(0.1f + k * 0.4f)));
            Vol.sphere(q, Layer.GLOW, Vec3.ZERO, R * (0.6 + 1.0 * k), 20, (n, u, v) -> n.y < -0.2 ? 0 : argb(0.45f * (1 - k), ORANGE));
        }
        // shock ring
        if (t < 14) c.ring(Layer.HOT, Vec3.ZERO, R * (0.3f + t / 14f * 2.2f), 0.6f, 56, argb(0.55f * (1 - t / 14f), ORANGE), true);
        // dust wall: dark ash billows on a ring that rolls out and climbs
        if (t < 70) {
            float k = Mth.clamp(t / 50f, 0, 1);
            float a = t < 50 ? 1 : 1 - (t - 50) / 20f;
            double rr = R * (0.5 + 1.9 * (1 - (1 - k) * (1 - k)));
            int n = 34;
            for (int i = 0; i < n; i++) {
                double ang = Math.PI * 2 * i / n + rnd.nextDouble() * 0.1;
                for (int layer = 0; layer < 3; layer++) {
                    double h = layer * R * 0.22 * (0.5 + k) + rnd.nextDouble() * 0.6;
                    Vec3 at = c.onGround(new Vec3(Math.cos(ang) * (rr - layer * 0.6), 0, Math.sin(ang) * (rr - layer * 0.6)), (float) (0.6 + h));
                    smoke(q, at, R * 0.2 * (1 + k) + layer * 0.3, a * (0.8f - layer * 0.15f), i * 3 + layer);
                }
            }
        }
        // thrown rocks
        if (t < 40) for (int i = 0; i < 18; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2, sp = 0.25 + rnd.nextDouble() * 0.35, up = 0.4 + rnd.nextDouble() * 0.5;
            double y = up * t - 0.04 * t * t;
            if (y < -1) continue;
            Vec3 at = new Vec3(Math.cos(ang) * sp * t, y + 0.5, Math.sin(ang) * sp * t);
            Vol.sphere(q, Layer.GLOW, at, 0.18 + rnd.nextDouble() * 0.2, 7, (n, u, v) -> argb(0.98f, Pal.lerp(CHAR, EMBER, Vol.lit(n, 0.3f))));
        }
        // the fire field
        float field = Mth.clamp((t - 4) / 10f, 0, 1) * Mth.clamp((life - t) / 30f, 0, 1);
        if (field > 0) {
            for (int i = 0; i < 40; i++) {
                double ang = rnd.nextDouble() * Math.PI * 2, rr = Math.sqrt(rnd.nextDouble()) * FR;
                Vec3 base = c.onGround(new Vec3(Math.cos(ang) * rr, 0, Math.sin(ang) * rr), 0.05f);
                double hgt = (0.6 + rnd.nextDouble() * 1.2) * (0.8 + 0.25 * Math.sin(t * 0.5 + i));
                for (int s = 0; s < 3; s++) {
                    float u = s / 3f;
                    puff(q, base.add(Math.sin(t * 0.3 + i + s) * 0.08, hgt * u, 0), 0.35 * (1 - u * 0.5), u * 0.8f + 0.1f, field, i * 5 + s);
                }
                if (i % 4 == 0) smoke(q, base.add(0, hgt + 0.8 + (t * 0.05 % 1), 0), 0.6, field * 0.6f, i);
            }
        }
    }

    /** Fire clinging to a body: tongues of flame licking up the sides, sparks, smoke off the top. */
    static void sear(SpellFx fx, FxCanvas c) {
        if (!(fx.follow() instanceof LivingEntity e)) return;
        Vol.Q q = Vol.of(c);
        float t = c.age, p = c.progress();
        double h = e.getBbHeight(), w = e.getBbWidth() * 0.6;
        Random rnd = new Random(fx.getId() * 17L);
        float a = Mth.clamp(t / 3f, 0, 1) * (1 - p * p);
        boolean self = e == Minecraft.getInstance().player && !c.camera.isDetached();
        if (self) return;
        for (int i = 0; i < 18; i++) {
            double ang = rnd.nextDouble() * Math.PI * 2;
            float ph = (t * 0.12f + rnd.nextFloat()) % 1f;
            Vec3 at = new Vec3(Math.cos(ang) * w, h * (0.1 + 0.8 * rnd.nextDouble()) + ph * 0.6, Math.sin(ang) * w);
            puff(q, at, 0.22 * (1 - ph * 0.5), ph, a * (1 - ph), i);
        }
        smoke(q, new Vec3(0, h + 0.4 + p, 0), 0.5 + p * 0.5, a * 0.7f, fx.getId());
    }
}
