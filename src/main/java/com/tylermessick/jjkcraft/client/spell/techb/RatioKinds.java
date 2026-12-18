package com.tylermessick.jjkcraft.client.spell.techb;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.ratio.RaFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;
import static com.tylermessick.jjkcraft.client.spell.techb.TbDraw.*;

/**
 * Ratio shapes. Palette (technique JSON): soot #1E1B16, line gold #C9A227, pale gold #F5E6B0, red #E04A2A.
 * Everything is measured: the mark is a ruler of ten divisions laid beside the body with the seventh struck in red and
 * a line round the body at that height; a hit on the line flares it and cuts across; Collapse lays the same ten
 * divisions over the struck wall section before it breaks.
 */
public final class RatioKinds {
    private RatioKinds() {}

    static final int SOOT = 0x1E1B16, GOLD = 0xC9A227, PALE = 0xF5E6B0, RED = 0xE04A2A, RED_HOT = 0xFF8A5A;

    public static void register() {
        SpellKinds.register(RaFx.MARK, RatioKinds::mark);
        SpellKinds.register(RaFx.CRIT, RatioKinds::crit);
        SpellKinds.register(RaFx.OVERTIME_ON, RatioKinds::overtimeOn);
        SpellKinds.register(RaFx.OVERTIME, RatioKinds::overtime);
        SpellKinds.register(RaFx.WALL, RatioKinds::wall);
        SpellKinds.register(RaFx.SHRAPNEL, RatioKinds::shrapnel);
        SpellKinds.register(RaFx.CLEAVE, RatioKinds::cleave);
    }

    // ---------------------------------------------------------------- 7:3 Mark

    static void mark(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        float w = Math.max(0.3f, c.size()), hh = Math.max(0.5f, c.len());
        float line = Mth.clamp(c.style() / 1000f, 0.1f, 0.95f);
        float t = c.age;
        float fade = c.fade();
        float life = fx.life() <= 0 ? 1e9f : fx.life();
        if (life - t < 40) fade *= 0.4f + 0.6f * (0.5f + 0.5f * Mth.sin(t * 0.8f)); // blinks out at the end
        // the ruler stands beside the body on the side the camera sees, just outside its silhouette
        Vec3 toCam = new Vec3(c.cam.x, 0, c.cam.z);
        if (toCam.lengthSqr() < 1e-4) toCam = new Vec3(0, 0, 1);
        toCam = toCam.normalize();
        Vec3 side = new Vec3(-toCam.z, 0, toCam.x);
        float edge = w * 0.5f + 0.16f;
        Vec3 base = side.scale(-edge).add(toCam.scale(w * 0.3f));
        float grow = easeOut(t / 6f);
        Vec3 top = base.add(0, hh * grow, 0);
        c.ribbon(Layer.GLOW, base, top, 0.07f, argb(fade * 0.35f, SOOT));
        c.ribbon(Layer.HOT, base, top, 0.025f, argb(fade * 0.7f, GOLD));
        for (int i = 1; i <= 9; i++) {
            float y = hh * i / 10f;
            if (y > hh * grow) break;
            boolean seven = i == Math.round(line * 10);
            float len = seven ? 0.3f : i == 5 ? 0.16f : 0.1f;
            Vec3 p = base.add(0, y, 0);
            c.ribbon(Layer.HOT, p, p.add(side.scale(len)), seven ? 0.05f : 0.022f, argb(fade * (seven ? 0.85f : 0.6f), seven ? RED : GOLD));
        }
        // the line round the body at seven tenths, swept on after the ruler
        float sweep = smooth((t - 4) / 6f);
        if (sweep <= 0) return;
        float y = hh * line;
        float yaw = TbBody.bodyYaw(h, c.partial);
        Vec3 f = TbBody.fwd(yaw), r = TbBody.right(f);
        int seg = 28;
        float pulse = 0.8f + 0.2f * Mth.sin(t * 0.25f);
        Vec3 prev = null;
        for (int i = 0; i <= seg * sweep; i++) {
            double a = i * Math.PI * 2 / seg;
            // an ellipse that follows the body's chest: wider across than deep
            Vec3 p = r.scale(Math.cos(a) * w * 0.66).add(f.scale(Math.sin(a) * w * 0.46)).add(0, y, 0);
            if (prev != null) {
                c.ribbon(Layer.GLOW, prev, p, 0.16f, argb(fade * 0.28f * pulse, RED));
                c.ribbon(Layer.HOT, prev, p, 0.045f, argb(fade * 0.8f * pulse, Pal.lerp(GOLD, RED, 0.55f)));
            }
            prev = p;
        }
        // the 7 | 3 split glint where the ruler meets the line
        glint(c, base.add(0, y, 0), 0.22f, 0.05f, PALE, fade * 0.6f * pulse, 45);
    }

    /** A hit on the line: the line flares across the body, cut through, with a red split at the impact. */
    static void crit(SpellFx fx, FxCanvas c) {
        Vec3 look = fx.aimDir();
        Vec3 across = new Vec3(-look.z, 0, look.x);
        if (across.lengthSqr() < 1e-4) across = new Vec3(1, 0, 0);
        across = across.normalize();
        float s = Math.max(0.8f, c.size());
        float t = c.age;
        float k = easeOut3(t / 3f);
        float a = 1 - smooth((t - 3) / 10f);
        float half = s * (0.6f + 0.9f * k);
        // the cut: long, straight, hot in the middle, tapering
        c.ribbon(Layer.GLOW, across.scale(-half * 1.1), across.scale(half * 1.1), 0.0f, 0.0f, argb(0f, RED), argb(0f, RED));
        c.ribbon(Layer.GLOW, across.scale(-half), FxCanvas.ORIGIN, 0.0f, 0.32f * (1 - k * 0.5f), argb(0f, RED), argb(a * 0.5f, RED));
        c.ribbon(Layer.GLOW, FxCanvas.ORIGIN, across.scale(half), 0.32f * (1 - k * 0.5f), 0.0f, argb(a * 0.5f, RED), argb(0f, RED));
        c.ribbon(Layer.HOT, across.scale(-half), FxCanvas.ORIGIN, 0.0f, 0.09f, argb(0f, PALE), argb(a * 0.85f, PALE));
        c.ribbon(Layer.HOT, FxCanvas.ORIGIN, across.scale(half), 0.09f, 0.0f, argb(a * 0.85f, PALE), argb(0f, PALE));
        // the 7:3 split: two short uprights at the cut, opening apart
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            Vec3 at = across.scale(sgn * 0.12f * k);
            c.ribbon(Layer.HOT, at.add(0, -0.25 * s * (1 - 0.4 * k), 0), at.add(0, 0.25 * s * (1 - 0.4 * k), 0), 0.05f, argb(a * 0.8f, RED_HOT));
        }
        // sparks thrown along the line at even steps
        for (int i = 0; i < 8; i++) {
            float off = (i - 3.5f) / 3.5f;
            Vec3 p = across.scale(off * half * 0.8f);
            Vec3 d = look.scale(0.4 + 0.3 * (i % 2)).add(0, 0.25 * ((i % 3) - 1), 0);
            c.ribbon(Layer.HOT, p.add(d.scale(k * 0.4)), p.add(d.scale(k * 0.9)), 0.04f, 0f, argb(a * 0.7f, GOLD), argb(0f, GOLD));
        }
        globe(c, Layer.HOT, FxCanvas.ORIGIN, 0.18f + 0.18f * k, g(PALE, RED, 0.6f * a, 0.15f * a, 1.5f), t, fx.getId());
    }

    // ---------------------------------------------------------------- Overtime

    /** The tie comes off: a dark band edged in gold is pulled from the collar, whips out to the side and falls away. */
    static void overtimeOn(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        float t = c.age;
        float yaw = TbBody.bodyYaw(h, c.partial);
        Vec3 f = TbBody.fwd(yaw), r = TbBody.right(f);
        boolean fp = TbBody.ownFirstPerson(h);
        Vec3 collar = new Vec3(0, h.getBbHeight() * 0.8, 0).add(f.scale(0.17));
        float pull = easeOut(t / 6f), fly = smooth((t - 6) / 14f);
        float a = c.fade();
        int n = 9;
        Vec3[] tie = new Vec3[n];
        for (int i = 0; i < n; i++) {
            float k = i / (float) (n - 1);
            // hanging down the shirt front, then drawn out to the right in an arc, then thrown back and down
            Vec3 hang = collar.add(0, -0.55 * k, 0).add(f.scale(0.02 * k));
            Vec3 drawn = collar.add(r.scale(0.25 + 0.55 * k)).add(0, 0.1 * k - 0.15 * k * k, 0).add(f.scale(0.25 * k));
            Vec3 thrown = drawn.add(r.scale(0.6 + 0.4 * k)).add(f.scale(-0.9 - 0.3 * k)).add(0, -1.1 * fly * fly - 0.2 * k, 0);
            Vec3 p = hang.lerp(drawn, pull).lerp(thrown, fly);
            p = p.add(0, Mth.sin(t * 0.9f + k * 6) * 0.03 * k, 0);
            tie[i] = p;
        }
        if (!fp || fly > 0.3f) {
            line(c, Layer.INK, tie, 0.11f, 0.15f, SOOT, SOOT, a * 0.9f, a * 0.7f * (1 - fly));
            line(c, Layer.HOT, tie, 0.035f, 0.05f, GOLD, RED, a * 0.7f, a * 0.5f * (1 - fly));
        }
        // the collar flares where the knot gave
        float burst = 1 - smooth((t - 1) / 7f);
        if (burst > 0 && !fp) {
            for (int s = -1; s <= 1; s += 2) glint(c, collar.add(r.scale(s * 0.12)), 0.25f * burst, 0.05f, PALE, burst * 0.7f, 30 * s);
        }
    }

    /** Overtime held: heat lifting off the shoulders in tapered gold strands, the knuckles lit. */
    static void overtime(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        float t = c.age;
        float yaw = TbBody.bodyYaw(h, c.partial);
        Vec3 f = TbBody.fwd(yaw);
        float hh = h.getBbHeight();
        float in = Mth.clamp(t / 10f, 0, 1);
        boolean fp = TbBody.ownFirstPerson(h);
        if (!fp) {
            for (int s = -1; s <= 1; s += 2) {
                for (int j = 0; j < 3; j++) {
                    float cyc = (t * 0.04f + j / 3f) % 1f;
                    Vec3 sh = TbBody.at(f, s * (0.3 + 0.04 * j), hh * 0.76, -0.05 * j);
                    Vec3[] pts = new Vec3[6];
                    for (int i = 0; i < 6; i++) {
                        float k = i / 5f;
                        pts[i] = sh.add(0, (0.15 + 0.6 * cyc) * k + 0.1 * cyc, 0).add(f.scale(-0.25 * k * cyc))
                                .add(TbBody.right(f).scale(s * (0.05 * k + Mth.sin(t * 0.2f + j + k * 3) * 0.04)));
                    }
                    float a = in * 0.45f * Mth.sin(cyc * Mth.PI);
                    line(c, Layer.HOT, pts, 0.05f, 0.0f, GOLD, RED, a, 0f);
                }
            }
        }
        // the fists: small hot balls at the hands with a red rim (not in your own first-person view)
        if (!fp) {
            for (int s = -1; s <= 1; s += 2) {
                Vec3 fist = TbBody.at(f, s * 0.38, hh * 0.42, 0.1);
                globe(c, Layer.GLOW, fist, 0.1f, g(GOLD, RED, 0.35f * in, 0.15f * in, 1.6f).noise(0.2f), t * 0.2f, fx.getId() + s);
            }
        }
    }

    // ---------------------------------------------------------------- Collapse

    /** The struck wall section: its frame and ten divisions, the seventh in red at the strike, then the cracks. */
    static void wall(SpellFx fx, FxCanvas c) {
        Vec3 n = fx.aimDir();
        int size = Math.max(3, Math.round(c.size()));
        float t = c.age;
        float fade = c.fade();
        // axes of the face plane (as the server's Collapse.axes)
        Vec3 u, v;
        if (Math.abs(n.y) > 0.7) {
            u = new Vec3(1, 0, 0);
            v = new Vec3(0, 0, 1);
        } else if (Math.abs(n.x) > Math.abs(n.z)) {
            u = new Vec3(0, 0, 1);
            v = new Vec3(0, 1, 0);
        } else {
            u = new Vec3(1, 0, 0);
            v = new Vec3(0, 1, 0);
        }
        // the struck block's face centre, from the shape's position (the hit point on that face)
        Vec3 w = c.world;
        Vec3 inBlock = w.subtract(n.scale(0.1));
        Vec3 bc = new Vec3(Math.floor(inBlock.x) + 0.5, Math.floor(inBlock.y) + 0.5, Math.floor(inBlock.z) + 0.5);
        Vec3 face = bc.add(n.scale(0.505)).subtract(w);
        int lo = -(int) Math.round(size * 0.7 - 0.5), hi = lo + size - 1;
        int ulo = -(size / 2), uhi = ulo + size - 1;
        double u0 = ulo - 0.5, u1 = uhi + 0.5, v0 = lo - 0.5, v1 = hi + 0.5;
        float draw = easeOut(t / 8f);
        float shatter = smooth((t - 14) / 8f);
        float a = fade * (1 - shatter);
        if (a > 0.01f) {
            Vec3 c00 = face.add(u.scale(u0)).add(v.scale(v0)), c10 = face.add(u.scale(u1)).add(v.scale(v0));
            Vec3 c11 = face.add(u.scale(u1)).add(v.scale(v1)), c01 = face.add(u.scale(u0)).add(v.scale(v1));
            c.quad(Layer.INK, c00, c10, c11, c01, argb(a * 0.18f, SOOT));
            Vec3[] frameLines = {c00, c10, c11, c01, c00};
            for (int i = 0; i < 4; i++) c.ribbon(Layer.HOT, frameLines[i], frameLines[i].lerp(frameLines[i + 1], draw), 0.05f, argb(a * 0.7f, GOLD));
            // ten divisions up the section; the seventh is the line through the strike
            for (int i = 1; i <= 9; i++) {
                double vv = v0 + (v1 - v0) * i / 10.0;
                boolean seven = i == 7;
                float d = Mth.clamp(draw * 10 - i * 0.6f, 0, 1);
                if (d <= 0) continue;
                Vec3 p0 = face.add(u.scale(u0)).add(v.scale(vv)), p1 = face.add(u.scale(Mth.lerp(d, (float) u0, (float) u1))).add(v.scale(vv));
                if (seven) c.ribbon(Layer.GLOW, p0, p1, 0.3f, argb(a * 0.35f, RED));
                c.ribbon(Layer.HOT, p0, p1, seven ? 0.08f : 0.025f, argb(a * (seven ? 0.9f : 0.45f), seven ? RED : GOLD));
            }
        }
        // cracks: from the strike out across the face, lit gold from inside, as it gives
        float crack = smooth((t - 7) / 6f) * fade * (1 - smooth((t - 24) / 10f));
        if (crack > 0) {
            Vec3 strike = w.subtract(w).add(n.scale(0.01));
            for (int i = 0; i < 9; i++) {
                double ang = i * Math.PI * 2 / 9 + hash(fx.getId(), i) * 0.4;
                Vec3[] pts = new Vec3[6];
                for (int j = 0; j < 6; j++) {
                    float k = j / 5f * Mth.clamp((t - 7) / 8f, 0, 1);
                    double aj = ang + (hash(fx.getId() * 3 + i, j) - 0.5) * 0.5;
                    pts[j] = strike.add(u.scale(Math.cos(aj) * size * 0.55 * k)).add(v.scale(Math.sin(aj) * size * 0.55 * k));
                }
                line(c, Layer.HOT, pts, 0.12f, 0.03f, PALE, GOLD, crack * 0.85f, crack * 0.3f);
            }
            glint(c, strike, 0.9f * crack, 0.12f, PALE, crack * 0.8f, 20);
        }
    }

    /** Shrapnel: the block itself is drawn by TechBClient; here a gold dust trail and its crumble as it goes. */
    static void shrapnel(SpellFx fx, FxCanvas c) {
        float t = c.age;
        Shrapnel.State now = Shrapnel.at(fx, t), before = Shrapnel.at(fx, Math.max(0, t - 2.5f));
        Vec3 p1 = now.pos().subtract(c.world), p0 = before.pos().subtract(c.world);
        float a = Mth.clamp(t / 2f, 0, 1) * (now.landed() ? 0.25f : 0.5f);
        if (p0.distanceToSqr(p1) > 0.004) c.ribbon(Layer.GLOW, p0, p1, 0.0f, 0.12f * fx.size(), argb(0f, GOLD), argb(a, GOLD));
        float life = Math.max(1, fx.life());
        float k = Mth.clamp((t - (life - 10)) / 10f, 0, 1);
        for (int i = 0; i < 4 && k > 0; i++) {
            Vec3 d = unit(fx.getId() * 5 + i);
            c.billboard(Layer.HOT, p1.add(d.scale(0.15 + 0.35 * k)).add(0, 0.2 * k, 0), 0.035f, 0, argb(0.6f * (1 - k), PALE));
        }
    }

    // ---------------------------------------------------------------- Cleaver Rush

    /** One cleaver stroke: a thick crescent swept along the swing, dark edged, gold bodied, hot on its leading edge. */
    static void cleave(SpellFx fx, FxCanvas c) {
        Vec3 d = fx.aimDir();
        float s = Math.max(0.8f, c.size());
        int style = c.style();
        boolean line = style == 3;
        float t = c.age;
        float sweep = easeOut3(t / 2.2f);
        float a = 1 - smooth((t - 2) / (line ? 9f : 6f));
        // the swing plane: the swing direction and the direction toward the camera's side of it
        Vec3 n = d.cross(UP);
        if (n.lengthSqr() < 1e-4) n = d.cross(new Vec3(1, 0, 0));
        n = n.normalize();
        Vec3 bend = n.cross(d).normalize();
        if (bend.dot(c.cam) < 0) bend = bend.scale(-1);
        int seg = 14;
        float R = s * (line ? 1.6f : 1.2f);
        float curve = line ? 0.08f : 0.42f;
        Vec3[] core = new Vec3[seg + 1];
        Vec3[] outer = new Vec3[seg + 1];
        for (int i = 0; i <= seg; i++) {
            float k = i / (float) seg;
            float along = (k - 0.5f) * 2;
            float bow = (1 - along * along);
            Vec3 p = d.scale(along * R).add(bend.scale(bow * R * curve));
            core[i] = p;
            outer[i] = p.add(bend.scale(bow * s * (line ? 0.12 : 0.32)));
        }
        int head = Math.round(seg * sweep);
        for (int i = 0; i < head; i++) {
            float k0 = i / (float) seg, k1 = (i + 1) / (float) seg;
            float b0 = 1 - (k0 * 2 - 1) * (k0 * 2 - 1), b1 = 1 - (k1 * 2 - 1) * (k1 * 2 - 1);
            int body = line ? Pal.lerp(GOLD, RED, 0.6f) : GOLD;
            c.quad(Layer.INK, core[i].subtract(bend.scale(0.04)), core[i + 1].subtract(bend.scale(0.04)), outer[i + 1].add(bend.scale(0.03)),
                    outer[i].add(bend.scale(0.03)), argb(a * 0.45f * Math.min(b0, b1), SOOT));
            c.quad(Layer.GLOW, core[i], core[i + 1], outer[i + 1], outer[i], argb(a * 0.55f * Math.min(b0, b1), body));
            c.ribbon(Layer.HOT, outer[i], outer[i + 1], 0.07f * b0 + 0.01f, 0.07f * b1 + 0.01f, argb(a * 0.85f, PALE), argb(a * 0.85f, PALE));
        }
        if (line) {
            glint(c, FxCanvas.ORIGIN, 0.6f * a, 0.1f, RED_HOT, a * 0.7f, 0);
        }
    }
}
