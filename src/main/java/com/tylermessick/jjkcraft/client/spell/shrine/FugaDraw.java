package com.tylermessick.jjkcraft.client.spell.shrine;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.shrine.Sr;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;
import static com.tylermessick.jjkcraft.client.spell.shrine.ShrineKinds.*;

/**
 * Fuga in world time: the palm's fire, the bow that stretches out of it, the arrow drawn back to the cheek and loosed
 * (timed off the shape's size = impact tick and len = release tick, matching the shrine_fuga clip), the dome explosion
 * with its scorched, cracked ground, and the field of flames on a hex lattice that follows the terrain.
 */
final class FugaDraw {
    private FugaDraw() {}

    /** A flame tongue from base to tip: wide dark-red root, ember body, hot tip. */
    static void tongue(FxCanvas c, Vec3 base, Vec3 tip, float w, float alpha) {
        Vec3 mid = base.add(tip.subtract(base).scale(0.55));
        c.ribbon(Layer.GLOW, base, mid, w, w * 0.7f, argb(0.75f * alpha, EMBER), argb(0.8f * alpha, FIRE));
        c.ribbon(Layer.GLOW, mid, tip, w * 0.7f, 0.01f, argb(0.75f * alpha, FIRE), argb(0.2f * alpha, ACC));
        c.ribbon(Layer.HOT, base.add(tip.subtract(base).scale(0.1)), base.add(tip.subtract(base).scale(0.7)), w * 0.35f, 0.01f,
                argb(0.7f * alpha, FLAME_HOT), argb(0.1f * alpha, FIRE));
    }

    /** A small fire: three tongues turned 120 degrees, flickering on their own beat. */
    static void fire(FxCanvas c, Vec3 at, float h, float w, float alpha, float t, int seed) {
        for (int i = 0; i < 3; i++) {
            double th = i * 2.0944 + seed * 0.7;
            float fl = 0.82f + 0.18f * Mth.sin(t * (0.7f + 0.13f * i) + seed * 1.3f + i * 2);
            Vec3 lean = new Vec3(Math.cos(th), 0, Math.sin(th)).scale(0.12 * h);
            tongue(c, at.add(lean.scale(0.4)), at.add(lean).add(0, h * fl * (i == 0 ? 1 : 0.8), 0), w * (i == 0 ? 1 : 0.8f), alpha);
        }
    }

    // ---------------------------------------------------------------- the draw

    static void draw(SpellFx fx, FxCanvas c) {
        Entity e = fx.follow();
        if (e == null) return;
        float age = c.age;
        float impact = Math.max(10, c.size()), release = Math.max(6, Math.min(impact - 2, c.len()));
        Vec3 F = new Vec3(c.fwd().x, 0, c.fwd().z).normalize();
        Vec3 Rt = new Vec3(-F.z, 0, F.x); // the character's right
        Vec3 U = UP;
        float sc = e.getBbHeight() / 1.8f;
        Vec3 palm = U.scale(1.07 * sc).add(F.scale(0.34)).add(Rt.scale(0.12));
        Vec3 grip = U.scale(1.42 * sc).add(F.scale(0.62)).add(Rt.scale(-0.30));
        Vec3 cheek = U.scale(1.50 * sc).add(F.scale(-0.02)).add(Rt.scale(0.10));
        Vec3 target = fx.target() == null ? F.scale(30) : fx.target().subtract(c.world);
        Vec3 aim = target.subtract(grip).normalize();
        float kindleEnd = impact * 0.28f, bowEnd = impact * 0.42f, drawEnd = release - 2;
        // kindle: fire in the palm, growing
        if (age < bowEnd + 2) {
            float k = smooth(age / kindleEnd);
            float a = age < bowEnd ? 1f : clamp01((bowEnd + 2 - age) / 2f);
            Vec3 at = age < kindleEnd ? palm : palm.add(grip.subtract(palm).scale(smooth((age - kindleEnd) / (bowEnd - kindleEnd))));
            fire(c, at, 0.18f + 0.32f * k, 0.12f + 0.12f * k, a * (0.5f + 0.5f * k), age, 3);
            c.billboard(Layer.GLOW, at.add(0, 0.12, 0), 0.25f + 0.25f * k, age * 4, argb(0.3f * a * k, FIRE));
        }
        // the bow: a burning arc through the grip, bowed toward the target, its limbs stretching out of the fire
        float bowA = age < kindleEnd ? 0 : age < release ? smooth((age - kindleEnd) / (bowEnd - kindleEnd)) : clamp01(1 - (age - release) / 5f);
        Vec3 drawHand = age < bowEnd ? grip : age < drawEnd ? grip.add(cheek.subtract(grip).scale(smooth((age - bowEnd) / (drawEnd - bowEnd)))) : cheek;
        Vec3 side = aim.cross(U).normalize(); // across the bow (horizontal)
        Vec3 limb = side.cross(aim).normalize(); // up along the bow
        if (bowA > 0) {
            float grow = age < bowEnd ? smooth((age - kindleEnd) / (bowEnd - kindleEnd)) : 1;
            int n = 14;
            Vec3[] arc = new Vec3[n + 1];
            for (int i = 0; i <= n; i++) {
                float t = (i / (float) n * 2 - 1) * grow;
                double bend = 0.22 * (1 - t * t) - 0.05;
                double pull = age > bowEnd && age < release ? 0.12 * smooth((age - bowEnd) / (drawEnd - bowEnd)) : 0;
                arc[i] = grip.add(limb.scale(0.78 * t * sc)).add(aim.scale(bend + pull * t * t));
            }
            for (int i = 0; i < n; i++) {
                float t = Math.abs(i / (float) n * 2 - 1);
                float w = 0.09f * (1 - 0.6f * t);
                c.ribbon(Layer.GLOW, arc[i], arc[i + 1], w * 1.8f, argb(0.45f * bowA, EMBER));
                c.ribbon(Layer.HOT, arc[i], arc[i + 1], w * 0.6f, argb(0.75f * bowA, FLAME_HOT));
                // flames licking off the limbs, one per joint, pointing back along the arc's outside
                if (i % 2 == 1) tongue(c, arc[i], arc[i].add(aim.scale(-0.1)).add(U.scale(0.16)), 0.06f, bowA * 0.7f);
            }
            // the string: tips to the drawing hand
            if (grow > 0.95f && age < release) {
                c.ribbon(Layer.HOT, arc[0], drawHand, 0.012f, argb(0.6f * bowA, FLAME_HOT));
                c.ribbon(Layer.HOT, arc[n], drawHand, 0.012f, argb(0.6f * bowA, FLAME_HOT));
            }
        }
        // the arrow: nocked from the bow's forming, drawn with the string, loosed on release
        if (age >= bowEnd - 1 && age < release) {
            Vec3 dir = grip.subtract(drawHand);
            if (dir.lengthSqr() < 1e-3) dir = aim;
            dir = dir.normalize();
            arrow(c, drawHand, drawHand.add(dir.scale(Math.max(0.9, drawHand.distanceTo(grip) + 0.55))), clamp01((age - bowEnd + 1) / 3f), age);
        } else if (age >= release) {
            float k = clamp01((age - release) / Math.max(1, impact - release));
            float kk = k * k * (0.4f + 0.6f * k) + 0.6f * k * (1 - k);
            Vec3 from = grip;
            Vec3 head = from.add(target.subtract(from).scale(Math.min(1, kk)));
            Vec3 d = target.subtract(from).normalize();
            if (age < impact + 1) arrow(c, head.subtract(d.scale(1.3)), head, 1f, age);
            // the streak behind it
            Vec3 tail = from.add(target.subtract(from).scale(Math.max(0, kk - 0.5f)));
            float a = clamp01(1 - (age - impact) / 3f);
            c.ribbon(Layer.GLOW, tail, head, 0.01f, 0.22f, argb(0f, EMBER), argb(0.6f * a, FIRE));
            c.ribbon(Layer.HOT, tail, head, 0.005f, 0.08f, argb(0f, FLAME_HOT), argb(0.7f * a, FLAME_HOT));
        }
    }

    static void arrow(FxCanvas c, Vec3 tail, Vec3 head, float alpha, float t) {
        Vec3 d = head.subtract(tail).normalize();
        c.ribbon(Layer.INK, tail, head, 0.07f, argb(0.4f * alpha, INKC));
        c.ribbon(Layer.GLOW, tail, head, 0.06f, 0.1f, argb(0.7f * alpha, EMBER), argb(0.85f * alpha, FIRE));
        c.ribbon(Layer.HOT, tail.add(d.scale(0.2)), head, 0.02f, 0.05f, argb(0.6f * alpha, FIRE), argb(0.85f * alpha, FLAME_HOT));
        // the head: a bright point drawn back into two barbs
        Vec3 side = d.cross(c.cam.subtract(head)).normalize().scale(0.1);
        c.ribbon(Layer.HOT, head, head.subtract(d.scale(0.25)).add(side), 0.04f, 0.01f, argb(0.85f * alpha, FLAME_HOT), argb(0.2f * alpha, FIRE));
        c.ribbon(Layer.HOT, head, head.subtract(d.scale(0.25)).subtract(side), 0.04f, 0.01f, argb(0.85f * alpha, FLAME_HOT), argb(0.2f * alpha, FIRE));
        // fire trailing off the shaft: tongues at fixed stations, flickering
        for (int i = 0; i < 4; i++) {
            Vec3 p = tail.add(head.subtract(tail).scale(0.15 + 0.22 * i));
            float fl = 0.7f + 0.3f * Mth.sin(t * 1.3f + i * 2.1f);
            tongue(c, p, p.subtract(d.scale(0.32 * fl)).add(0, 0.12 * fl, 0), 0.07f, alpha * 0.8f);
        }
    }

    // ---------------------------------------------------------------- the blast

    static void blast(SpellFx fx, FxCanvas c) {
        float age = c.age, life = fx.life();
        float r = Math.max(2, c.size());
        float grow = easeOut(age / 8f);
        float R = r * grow;
        // the flash at the heart, for a few frames, capped below white
        if (age < 6) {
            float a = 1 - age / 6f;
            c.billboard(Layer.GLOW, new Vec3(0, r * 0.25, 0), r * (0.35f + 0.3f * grow), 0, argb(0.55f * a, FIRE));
            c.billboard(Layer.HOT, new Vec3(0, r * 0.22, 0), r * 0.22f, 45, argb(0.7f * a, FLAME_HOT));
        }
        // the dome: a hemisphere shell of fire on a meridian x latitude lattice, flame tongues standing out of each node
        int mer = 24, lat = 6;
        float shellA = clamp01(age / 2f) * clamp01((32 - age) / 22f);
        if (shellA > 0) {
            for (int i = 0; i < mer; i++) {
                double p0 = Math.PI * 2 * i / mer, p1 = Math.PI * 2 * (i + 1) / mer;
                for (int j = 0; j < lat; j++) {
                    double t0 = Math.PI / 2 * j / lat, t1 = Math.PI / 2 * (j + 1) / lat;
                    Vec3 a = dome(R, p0, t0), b = dome(R, p1, t0), cc = dome(R, p1, t1), d = dome(R, p0, t1);
                    float heat = (float) j / lat;
                    int col = Pal.lerp(EMBER, FIRE, heat);
                    c.quad(Layer.GLOW, a, b, cc, d, argb(0.22f * shellA * (1 - 0.4f * heat), col));
                    if ((i + j) % 2 == 0) {
                        Vec3 nrm = a.normalize();
                        float fl = 0.75f + 0.25f * Mth.sin(age * 0.9f + i * 1.7f + j * 2.3f);
                        tongue(c, a, a.add(nrm.scale(r * 0.16 * fl)).add(0, r * 0.05, 0), r * 0.05f, shellA);
                    }
                }
            }
            // the rim where the dome meets the ground, hugging it
            Vec3 prev = null;
            for (int i = 0; i <= 48; i++) {
                double p = Math.PI * 2 * i / 48;
                Vec3 q = c.onGround(new Vec3(Math.cos(p) * R, 0, Math.sin(p) * R), 0.05f);
                if (prev != null) c.ribbon(Layer.HOT, prev, q, 0.12f * shellA + 0.02f, argb(0.6f * shellA, FIRE));
                prev = q;
            }
        }
        // the column: tongues stacked up the middle, climbing then thinning
        if (age > 1 && age < 44) {
            float a = clamp01((44 - age) / 20f);
            for (int k = 0; k < 6; k++) {
                float y = (float) (k * r * 0.18 + (age * 0.15 % 1) * r * 0.18);
                if (y > r * 1.15f) continue;
                double th = k * 2.4 + age * 0.05;
                Vec3 base = new Vec3(Math.cos(th) * 0.4, y, Math.sin(th) * 0.4);
                tongue(c, base, base.add(0, r * 0.32, 0), r * 0.12f * (1 - y / (r * 1.3f)), a);
            }
        }
        // scorched ground: a burnt fan of wedges that follows the terrain, and ember cracks along fixed spokes
        float sa = clamp01(age / 4f) * clamp01((life - age) / 18f);
        int wedges = 36;
        for (int i = 0; i < wedges; i++) {
            double p0 = Math.PI * 2 * i / wedges, p1 = Math.PI * 2 * (i + 1) / wedges;
            for (int ring = 0; ring < 3; ring++) {
                float ra = r * 1.05f * ring / 3, rb = r * 1.05f * (ring + 1) / 3;
                Vec3 a = c.onGround(new Vec3(Math.cos(p0) * ra, 0, Math.sin(p0) * ra), 0.02f);
                Vec3 b = c.onGround(new Vec3(Math.cos(p1) * ra, 0, Math.sin(p1) * ra), 0.02f);
                Vec3 cc = c.onGround(new Vec3(Math.cos(p1) * rb, 0, Math.sin(p1) * rb), 0.02f);
                Vec3 d = c.onGround(new Vec3(Math.cos(p0) * rb, 0, Math.sin(p0) * rb), 0.02f);
                c.quad(Layer.INK, a, b, cc, d, argb(sa * (0.72f - 0.2f * ring), SCORCH));
            }
        }
        float ember = clamp01(1 - age / life) * sa;
        for (int s = 0; s < 14; s++) {
            double th = Math.PI * 2 * s / 14 + 0.11;
            Vec3 prev = c.onGround(Vec3.ZERO, 0.04f);
            for (int k = 1; k <= 6; k++) {
                double rr = r * 0.17 * k;
                double jig = (Sr.hash(s * 31 + k) - 0.5) * 0.35;
                Vec3 q = c.onGround(new Vec3(Math.cos(th + jig) * rr, 0, Math.sin(th + jig) * rr), 0.04f);
                c.ribbon(Layer.GLOW, prev, q, 0.09f * (1 - k / 7f), argb(0.8f * ember, EMBER));
                c.ribbon(Layer.HOT, prev, q, 0.03f * (1 - k / 7f), argb(0.6f * ember * (1 - age / 40f), FIRE));
                prev = q;
            }
        }
    }

    static Vec3 dome(double R, double phi, double theta) {
        return new Vec3(Math.cos(phi) * Math.cos(theta) * R, Math.sin(theta) * R, Math.sin(phi) * Math.cos(theta) * R);
    }

    // ---------------------------------------------------------------- the fire field

    static void field(SpellFx fx, FxCanvas c) {
        float age = c.age, life = fx.life();
        float R = Math.max(2, c.size());
        float on = smooth(age / 14f) * clamp01((life - age) / 40f);
        if (on <= 0) return;
        double sp = 1.55;
        int n = (int) Math.ceil(R / sp) + 1;
        for (int q = -n; q <= n; q++) {
            for (int rr = -n; rr <= n; rr++) {
                double x = sp * (q + rr * 0.5), z = sp * rr * 0.8660254;
                double d = Math.sqrt(x * x + z * z);
                int seed = (q * 73856093) ^ (rr * 19349663);
                float h01 = Sr.hash(seed);
                if (d > R * (0.82 + 0.18 * h01)) continue;
                // the fire reaches out from the blast: nearer cells catch first
                float lit = clamp01((age - (float) d * 0.9f) / 8f) * on;
                if (lit <= 0) continue;
                Vec3 at = c.onGround(new Vec3(x + (Sr.hash(seed + 1) - 0.5) * 0.35, 0, z + (Sr.hash(seed + 2) - 0.5) * 0.35), 0.0f);
                float h = (float) ((0.55 + 0.55 * h01) * (1 - 0.45 * d / R));
                fire(c, at, h * lit, 0.28f * (0.7f + 0.3f * lit), 0.85f * lit, age, seed);
                c.billboard(Layer.GLOW, at.add(0, 0.25 * h, 0), 0.4f * h, 0, argb(0.16f * lit, FIRE));
            }
        }
    }
}
