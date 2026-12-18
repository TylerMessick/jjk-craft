package com.tylermessick.jjkcraft.client.spell.techb;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.speech.CsFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;
import static com.tylermessick.jjkcraft.client.spell.techb.TbDraw.*;

/**
 * Cursed Speech shapes. Palette (technique JSON): ink #101820, teal #2F6F6A, pale teal #BDEBE4, seal gold #E0C060.
 * The voice is never a flat ring: it is a run of curved wavefronts (spherical caps clipped to the command's cone)
 * rolling out of the mouth, each a shell with a bright leading edge, a teal body and a dark trailing band, with gold
 * pressure lines down the cone's edges. The seal at the mouth is our own glyph (an eye ring and two fang hooks).
 */
public final class SpeechKinds {
    private SpeechKinds() {}

    static final int INK = 0x101820, TEAL = 0x2F6F6A, PALE = 0xBDEBE4, GOLD = 0xE0C060, BLOOD = 0x8A1418, BLOOD_HOT = 0xD8402E;

    public static void register() {
        SpellKinds.register(CsFx.SEAL, SpeechKinds::seal);
        SpellKinds.register(CsFx.VOICE, SpeechKinds::voice);
        SpellKinds.register(CsFx.BIND, SpeechKinds::bind);
        SpellKinds.register(CsFx.BLAST, SpeechKinds::blast);
        SpellKinds.register(CsFx.SLEEP, SpeechKinds::sleep);
        SpellKinds.register(CsFx.CRUSH, SpeechKinds::crush);
        SpellKinds.register(CsFx.EXPLODE, SpeechKinds::explode);
        SpellKinds.register(CsFx.COUGH, SpeechKinds::cough);
    }

    /** Right and up of a direction (right horizontal when it can be). */
    static Vec3[] frame(Vec3 dir) {
        Vec3 r = dir.cross(UP);
        if (r.lengthSqr() < 1e-4) r = new Vec3(1, 0, 0);
        r = r.normalize();
        Vec3 u = r.cross(dir).normalize();
        return new Vec3[]{r, u};
    }

    static Vec3 capDir(Vec3 dir, Vec3 r, Vec3 u, double a, double b) {
        return dir.scale(Math.cos(a) * Math.cos(b)).add(r.scale(Math.sin(a) * Math.cos(b))).add(u.scale(Math.sin(b))).normalize();
    }

    /**
     * One wavefront: a spherical cap of radius {@code R} round {@code o} through the cone (half-angles A across, B up),
     * a shell with a glow body, a hot leading edge along its middle and a dark band just behind it.
     */
    static void front(FxCanvas c, Vec3 o, Vec3 dir, float R, float A, float B, float alpha, int body, int edge) {
        if (alpha <= 0.01f || R <= 0.05f) return;
        Vec3[] f = frame(dir);
        int na = 12, nb = 4;
        Vec3[][] P = new Vec3[na + 1][nb + 1];
        Vec3[][] Q = new Vec3[na + 1][nb + 1];
        float back = Math.min(0.35f, R * 0.08f);
        for (int i = 0; i <= na; i++) {
            double a = -A + 2 * A * i / na;
            for (int j = 0; j <= nb; j++) {
                double b = -B + 2 * B * j / nb;
                Vec3 d = capDir(dir, f[0], f[1], a, b);
                P[i][j] = o.add(d.scale(R));
                Q[i][j] = o.add(d.scale(R - back));
            }
        }
        for (int i = 0; i < na; i++) {
            float wa = 1 - (float) Math.pow(Math.abs((i + 0.5f) / na * 2 - 1), 2);
            for (int j = 0; j < nb; j++) {
                float wb = 1 - (float) Math.pow(Math.abs((j + 0.5f) / nb * 2 - 1), 2);
                float w = wa * wb;
                c.quad(Layer.GLOW, P[i][j], P[i + 1][j], P[i + 1][j + 1], P[i][j + 1], argb(alpha * 0.34f * w, body));
                c.quad(Layer.INK, Q[i][j], Q[i + 1][j], Q[i + 1][j + 1], Q[i][j + 1], argb(alpha * 0.22f * w, INK));
            }
        }
        // the leading edge: the cap's middle arc, hot, thick in the middle and tapering to the cone's sides
        Vec3[] mid = new Vec3[na + 1];
        for (int i = 0; i <= na; i++) mid[i] = P[i][nb / 2];
        float w0 = Math.max(0.06f, R * 0.035f);
        for (int i = 0; i < na; i++) {
            float k0 = 1 - Math.abs(i / (float) na * 2 - 1), k1 = 1 - Math.abs((i + 1) / (float) na * 2 - 1);
            c.ribbon(Layer.HOT, mid[i], mid[i + 1], w0 * (0.3f + k0), w0 * (0.3f + k1), argb(alpha * 0.75f * k0, edge), argb(alpha * 0.75f * k1, edge));
        }
        // fainter top and bottom edges so the front reads as a curved band, not a line
        for (int j : new int[]{1, nb - 1}) {
            for (int i = 0; i < na; i++) {
                float k = 1 - Math.abs((i + 0.5f) / na * 2 - 1);
                c.ribbon(Layer.GLOW, P[i][j], P[i + 1][j], w0 * 0.6f, argb(alpha * 0.35f * k, body));
            }
        }
    }

    // ---------------------------------------------------------------- the speech mark

    /** The seal at the mouth: closed until the word (tick 4), then the fang hooks part and the eye ring opens and fades. */
    static void seal(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null || TbBody.ownFirstPerson(h)) return;
        float t = c.age;
        float yaw = TbBody.headYaw(h, c.partial);
        Vec3 f = TbBody.fwd(yaw), r = TbBody.right(f);
        Vec3 mouth = new Vec3(0, h.getEyeHeight() - 0.17, 0).add(f.scale(0.3));
        float open = smooth((t - 3) / 3f);
        float fade = c.fade();
        int cmd = c.style();
        int edge = cmd == CsFx.EXPLODE_CMD || cmd == CsFx.BLAST_AWAY ? GOLD : PALE;
        // eye ring: two concentric strokes in the face plane, opening out
        float rr = 0.075f + 0.09f * open;
        int seg = 18;
        for (int ring = 0; ring < 2; ring++) {
            float rad = rr * (ring == 0 ? 1f : 0.62f);
            int col = ring == 0 ? GOLD : TEAL;
            Vec3 prev = null;
            for (int i = 0; i <= seg; i++) {
                double a = i * Math.PI * 2 / seg;
                Vec3 p = mouth.add(r.scale(Math.cos(a) * rad)).add(0, Math.sin(a) * rad, 0);
                if (prev != null) c.ribbon(ring == 0 ? Layer.HOT : Layer.GLOW, prev, p, ring == 0 ? 0.018f : 0.03f, argb(fade * (ring == 0 ? 0.8f : 0.6f) * (1 - 0.5f * open), col));
                prev = p;
            }
        }
        // the pupil: a vertical gold lens
        c.ribbon(Layer.HOT, mouth.add(0, -rr * 0.55, 0), mouth.add(0, rr * 0.55, 0), 0.03f * (1 - open * 0.5f), argb(fade * 0.8f, GOLD));
        // fang hooks either side of the mouth: closed they meet under the lip, open they sweep out and down
        for (int s = -1; s <= 1; s += 2) {
            Vec3 base = mouth.add(r.scale(s * (0.05 + 0.04 * open)));
            Vec3[] pts = new Vec3[6];
            for (int i = 0; i < 6; i++) {
                float k = i / 5f;
                double sweep = (0.04 + 0.16 * open) * k;
                pts[i] = base.add(r.scale(s * sweep)).add(0, -0.22 * k * (0.6 + 0.4 * open) + 0.05 * k * k, 0).add(f.scale(-0.02 * k));
            }
            line(c, Layer.HOT, pts, 0.035f, 0.004f, GOLD, edge, fade * 0.85f, fade * 0.3f);
        }
        // as the word leaves, a short burst of pale lines out of the open seal along the look
        if (open > 0 && t < 10) {
            Vec3 look = TbBody.look(h, c.partial);
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI * 2 / 6;
                Vec3 off = r.scale(Math.cos(a) * rr * 0.8).add(0, Math.sin(a) * rr * 0.8, 0);
                float k = smooth((t - 3) / 5f);
                c.ribbon(Layer.HOT, mouth.add(off), mouth.add(off.scale(1.8)).add(look.scale(0.15 + 0.5 * k)), 0.02f, 0.0f,
                        argb(fade * 0.6f * (1 - k), edge), argb(0f, edge));
            }
        }
    }

    // ---------------------------------------------------------------- the voice

    static void voice(SpellFx fx, FxCanvas c) {
        Vec3 dir = fx.aimDir();
        float len = Math.max(1f, c.len());
        float half = Mth.clamp(c.size(), 4f, 60f) * Mth.DEG_TO_RAD;
        int cmd = c.style();
        boolean area = cmd == CsFx.GET_CRUSHED || cmd == CsFx.EXPLODE_CMD;
        int life = Math.max(1, fx.life());
        float travel = Math.max(3, life - 10);
        int fronts = area ? 4 : cmd == CsFx.SLEEP_CMD ? 3 : 4;
        float gap = cmd == CsFx.SLEEP_CMD ? 2.2f : 1.5f;
        int body = cmd == CsFx.BLAST_AWAY ? Pal.lerp(TEAL, GOLD, 0.35f) : cmd == CsFx.SLEEP_CMD ? Pal.lerp(TEAL, PALE, 0.3f) : TEAL;
        int edge = area || cmd == CsFx.BLAST_AWAY ? Pal.lerp(PALE, GOLD, 0.6f) : PALE;
        float vHalf = area ? half : half * 0.55f;
        for (int i = 0; i < fronts; i++) {
            float tt = (c.age - i * gap) / travel;
            if (tt <= 0 || tt > 1.25f) continue;
            float R = 0.4f + (len - 0.4f) * easeOut(Math.min(1, tt));
            float a = (1 - smooth((tt - 0.75f) / 0.5f)) * (1 - i * 0.14f) * Mth.clamp(c.age / 2f, 0, 1);
            if (cmd == CsFx.SLEEP_CMD) a *= 0.75f;
            // keep the first front out of the caster's own face
            if (R < 0.9f && c.cam.length() < 0.8) continue;
            front(c, FxCanvas.ORIGIN, dir, R, half, vHalf, a, body, edge);
        }
        // pressure lines down the cone's edges, gold, out to the leading front
        float lead = 0.4f + (len - 0.4f) * easeOut(Mth.clamp(c.age / travel, 0, 1));
        float la = c.fade() * (1 - smooth((c.age - travel) / 8f));
        Vec3[] f = frame(dir);
        int lines = area ? 4 : 6;
        for (int i = 0; i < lines; i++) {
            double ang = i * Math.PI * 2 / lines + Math.PI / lines;
            double a = Math.cos(ang) * half, b = Math.sin(ang) * vHalf;
            Vec3 d = capDir(dir, f[0], f[1], a, b);
            Vec3 p0 = d.scale(0.5), p1 = d.scale(lead * 0.92);
            c.ribbon(Layer.HOT, p0, p1, 0.015f, 0.05f, argb(0f, GOLD), argb(la * 0.5f, GOLD));
        }
    }

    // ---------------------------------------------------------------- Don't Move

    /** Pressure bands clamp the body at three heights, staked to the ground. */
    static void bind(SpellFx fx, FxCanvas c) {
        float w = Math.max(0.4f, c.size()), h = Math.max(0.6f, c.len());
        float t = c.age;
        float clamp = easeOut3(t / 4f);
        float fade = c.fade();
        float pulse = 0.85f + 0.15f * Mth.sin(t * 0.6f);
        for (int b = 0; b < 3; b++) {
            float y = h * (0.22f + 0.3f * b);
            float rad = w * Mth.lerp(clamp, 1.7f, 0.62f) * (b == 2 ? 0.8f : 1f);
            int seg = 22;
            Vec3 pl = null, ph = null;
            for (int i = 0; i <= seg; i++) {
                double a = i * Math.PI * 2 / seg + b * 0.4;
                Vec3 lo = new Vec3(Math.cos(a) * rad, y - 0.05, Math.sin(a) * rad), hi = lo.add(0, 0.1, 0);
                if (pl != null) {
                    c.quad(Layer.GLOW, pl, lo, hi, ph, argb(fade * 0.45f * pulse, TEAL));
                    c.ribbon(Layer.HOT, ph, hi, 0.025f, argb(fade * 0.55f * pulse, PALE));
                }
                pl = lo;
                ph = hi;
            }
            // gold seams: short ticks round the band
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + b * 0.4 + t * 0.02;
                Vec3 p = new Vec3(Math.cos(a) * rad * 1.02, y, Math.sin(a) * rad * 1.02);
                c.ribbon(Layer.HOT, p.add(0, -0.08, 0), p.add(0, 0.08, 0), 0.03f, argb(fade * 0.7f, GOLD));
            }
        }
        // four stakes from the low band down into the ground
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + Math.PI / 4;
            float rad = w * Mth.lerp(clamp, 1.7f, 0.62f);
            Vec3 top = new Vec3(Math.cos(a) * rad, h * 0.22f, Math.sin(a) * rad);
            Vec3 bot = c.onGround(new Vec3(Math.cos(a) * rad * 1.35, 0, Math.sin(a) * rad * 1.35), 0.0f);
            c.ribbon(Layer.HOT, top, bot, 0.04f, 0.01f, argb(fade * 0.6f, PALE), argb(fade * 0.4f, GOLD));
        }
    }

    // ---------------------------------------------------------------- Blast Away

    static void blast(SpellFx fx, FxCanvas c) {
        Vec3 dir = fx.aimDir();
        float s = Math.max(0.6f, c.size());
        float k = easeOut(c.age / 6f);
        float a = c.fade() * (1 - smooth((c.age - 4) / 8f));
        // the word's last fronts crumpling on the body, then flattening past it
        for (int i = 0; i < 3; i++) {
            float kk = Mth.clamp(k - i * 0.15f, 0, 1);
            front(c, dir.scale(-s * 1.2f), dir, s * (0.9f + 1.4f * kk), 0.7f, 0.5f, a * (1 - i * 0.25f), Pal.lerp(TEAL, GOLD, 0.3f), GOLD);
        }
        // speed lines peeling back off the body along the push
        Vec3[] f = frame(dir);
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4;
            Vec3 off = f[0].scale(Math.cos(ang) * s * 0.55).add(f[1].scale(Math.sin(ang) * s * 0.7));
            Vec3 p0 = off.add(dir.scale(-0.2 - 2.2 * k)), p1 = off.add(dir.scale(0.1 - 0.6 * k));
            c.ribbon(Layer.HOT, p0, p1, 0.0f, 0.05f, argb(0f, PALE), argb(a * 0.6f, PALE));
        }
    }

    // ---------------------------------------------------------------- Sleep

    /** Three closed-eye crescents drift up off the head on slow teal curls; the face dims under a faint hood. */
    static void sleep(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        float hh = Math.max(0.6f, c.len());
        float fade = c.fade();
        Vec3 head = new Vec3(0, hh * 0.92, 0);
        float yaw = h == null ? 0 : TbBody.bodyYaw(h, c.partial);
        Vec3 f = TbBody.fwd(yaw), r = TbBody.right(f);
        if (h == null || !TbBody.ownFirstPerson(h)) {
            globe(c, Layer.INK, head.add(0, 0.05, 0), Math.max(0.3f, c.size() * 0.6f), g(INK, TEAL, 0.0f, 0.22f * fade, 1.5f).noise(0.1f), c.age * 0.05f, fx.getId());
        }
        for (int i = 0; i < 3; i++) {
            float cyc = ((c.age * 0.035f + i / 3f) % 1f);
            float y = hh * 1.05f + cyc * 1.0f;
            float sway = Mth.sin(c.age * 0.12f + i * 2.1f) * 0.22f;
            Vec3 at = r.scale(sway + (i - 1) * 0.18f).add(0, y, 0).add(f.scale(0.05));
            float a = fade * Mth.sin(cyc * Mth.PI) * 0.85f;
            float sz = 0.11f + cyc * 0.12f;
            // a closed eye: a downward crescent with a lash line
            Vec3[] arc = new Vec3[9];
            for (int j = 0; j < 9; j++) {
                double t = Math.PI * j / 8;
                arc[j] = at.add(r.scale(Math.cos(t) * sz)).add(0, -Math.sin(t) * sz * 0.5, 0);
            }
            line(c, Layer.HOT, arc, 0.035f, 0.035f, PALE, PALE, a, a);
            for (int j = 2; j <= 6; j += 2) c.ribbon(Layer.GLOW, arc[j], arc[j].add(0, -sz * 0.35, 0), 0.02f, argb(a * 0.7f, TEAL));
            // the curl it rides
            Vec3[] curl = new Vec3[7];
            for (int j = 0; j < 7; j++) {
                float k = j / 6f;
                curl[j] = at.add(0, -k * 0.35f, 0).add(r.scale(Mth.sin(k * 5 + c.age * 0.1f + i) * 0.06f));
            }
            line(c, Layer.GLOW, curl, 0.05f, 0.0f, TEAL, PALE, a * 0.5f, 0f);
        }
    }

    // ---------------------------------------------------------------- Get Crushed

    /** The word falls on the area as a weight: concave shells slam down, the ground buckles and cracks. */
    static void crush(SpellFx fx, FxCanvas c) {
        float R = Math.max(1f, c.size());
        float t = c.age;
        float fall = easeIn(t / 6f);
        float fade = c.fade();
        if (t < 8) {
            for (int i = 0; i < 3; i++) {
                float y = Mth.lerp(fall, 3.4f + i * 0.5f, 0.15f + i * 0.08f);
                float a = fade * (0.55f - i * 0.12f) * (1 - smooth((t - 6) / 2f));
                front(c, new Vec3(0, y + R * 1.1f, 0), new Vec3(0, -1, 0), R * 1.1f + 0.01f, 0.95f, 0.95f, a, TEAL, PALE);
            }
        }
        // impact: the ground pressed into a shallow bowl (terrain-hugging ink, darkest at the middle)
        float hit = smooth((t - 5) / 3f) * fade;
        if (hit > 0) {
            int rings = 6, seg = 28;
            for (int ri = 0; ri < rings; ri++) {
                float r0 = R * ri / rings, r1 = R * (ri + 1) / rings;
                float a = hit * 0.45f * (1 - ri / (float) rings);
                for (int s = 0; s < seg; s++) {
                    double a0 = s * Math.PI * 2 / seg, a1 = (s + 1) * Math.PI * 2 / seg;
                    Vec3 p00 = c.onGround(new Vec3(Math.cos(a0) * r0, 0, Math.sin(a0) * r0), 0.03f), p01 = c.onGround(new Vec3(Math.cos(a1) * r0, 0, Math.sin(a1) * r0), 0.03f);
                    Vec3 p10 = c.onGround(new Vec3(Math.cos(a0) * r1, 0, Math.sin(a0) * r1), 0.03f), p11 = c.onGround(new Vec3(Math.cos(a1) * r1, 0, Math.sin(a1) * r1), 0.03f);
                    c.quad(Layer.INK, p00, p10, p11, p01, argb(a, INK));
                }
            }
            // cracks: ten jagged lines radiating, gold-lit, hugging the ground
            for (int i = 0; i < 10; i++) {
                double base = i * Math.PI * 2 / 10 + hash(fx.getId(), i) * 0.3;
                Vec3[] pts = new Vec3[6];
                for (int j = 0; j < 6; j++) {
                    float k = j / 5f * Mth.clamp((t - 5) / 4f, 0, 1);
                    double ang = base + (hash(fx.getId() * 7 + i, j) - 0.5) * 0.35;
                    pts[j] = c.onGround(new Vec3(Math.cos(ang) * R * 1.05 * k, 0, Math.sin(ang) * R * 1.05 * k), 0.05f);
                }
                line(c, Layer.HOT, pts, 0.09f, 0.02f, GOLD, PALE, hit * 0.7f, hit * 0.2f);
            }
        }
    }

    // ---------------------------------------------------------------- Explode

    /** The word detonates: a hot core, a churning teal shell over a dark smoke shell, a ground shock skirt, a plume. */
    static void explode(SpellFx fx, FxCanvas c) {
        float R = Math.max(1.5f, c.size());
        float t = c.age;
        float k = easeOut3(t / 9f);
        float fade = c.fade();
        Vec3 core = new Vec3(0, 1.0, 0);
        int seed = fx.getId();
        // core flash
        float flash = 1 - smooth((t - 1) / 5f);
        if (flash > 0) globe(c, Layer.HOT, core, 0.5f + 1.3f * easeOut(t / 3f), g(PALE, GOLD, 0.75f * flash, 0.2f * flash, 1.4f).noise(0.15f), t * 0.3f, seed);
        // smoke shell (dark), the teal shell and its bright limb
        float shellA = fade * (1 - smooth((t - 10) / 18f));
        globe(c, Layer.INK, core, R * 0.92f * k, g(INK, TEAL, 0.05f * shellA, 0.55f * shellA, 1.2f).noise(0.22f).bands(5, 2, 0.3f, 0.4f), t * 0.1f, seed + 1);
        globe(c, Layer.GLOW, core, R * k, g(TEAL, PALE, 0.04f * shellA, 0.5f * shellA, 2.4f).noise(0.18f), t * 0.15f, seed + 2);
        globe(c, Layer.HOT, core, R * 1.02f * k, g(PALE, GOLD, 0f, 0.35f * shellA * (1 - k * 0.5f), 4f).noise(0.18f), t * 0.15f, seed + 2);
        // ground shock skirt: a short wall of light running out along the ground
        float gk = easeOut(t / 7f) * R * 1.25f;
        float ga = fade * (1 - smooth((t - 6) / 12f));
        int seg = 36;
        Vec3 pl = null, ph = null;
        for (int i = 0; i <= seg; i++) {
            double a = i * Math.PI * 2 / seg;
            Vec3 lo = c.onGround(new Vec3(Math.cos(a) * gk, 0, Math.sin(a) * gk), 0.02f);
            Vec3 hi = lo.add(0, 0.25 + 0.6 * (1 - gk / (R * 1.25f + 0.01f)), 0).add(new Vec3(Math.cos(a), 0, Math.sin(a)).scale(-0.25));
            if (pl != null) {
                c.quad(Layer.GLOW, pl, lo, hi, ph, argb(ga * 0.5f, TEAL));
                c.ribbon(Layer.HOT, pl, lo, 0.12f, argb(ga * 0.6f, GOLD));
            }
            pl = lo;
            ph = hi;
        }
        // twelve evenly spaced streaks thrown up and out
        for (int i = 0; i < 12; i++) {
            double az = i * Math.PI * 2 / 12;
            double el = 0.25 + 0.55 * (i % 3) / 2.0;
            Vec3 d = new Vec3(Math.cos(az) * Math.cos(el), Math.sin(el), Math.sin(az) * Math.cos(el));
            Vec3 a0 = core.add(d.scale(R * 0.5f * k)), a1 = core.add(d.scale(R * (0.6f + 0.6f * k)));
            c.ribbon(Layer.HOT, a0, a1, 0.12f, 0.0f, argb(shellA * 0.7f, GOLD), argb(0f, PALE));
        }
        // plume
        for (int i = 0; i < 4; i++) {
            float y = 1 + i * R * 0.35f * easeOut((t - 2) / 14f);
            float pr = R * (0.45f - i * 0.07f) * easeOut((t - 2) / 10f);
            if (pr > 0.05f) globe(c, Layer.INK, new Vec3(0, y, 0), pr, g(INK, TEAL, 0.25f * shellA, 0.05f * shellA, 1.5f).noise(0.25f), t * 0.08f, seed + 10 + i);
        }
    }

    // ---------------------------------------------------------------- strain overflow

    /** The throat gives out: blood sprays from the mouth and drips; a crack runs through the seal. */
    static void cough(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        float t = c.age;
        float yaw = TbBody.headYaw(h, c.partial);
        Vec3 f = TbBody.fwd(yaw), r = TbBody.right(f);
        Vec3 mouth = new Vec3(0, h.getEyeHeight() - 0.18, 0).add(f.scale(0.28));
        float fade = c.fade();
        boolean fp = TbBody.ownFirstPerson(h);
        // three coughs: a fan of droplets each, thrown forward and falling
        for (int burst = 0; burst < 3; burst++) {
            float bt = t - burst * 7;
            if (bt < 0 || bt > 18) continue;
            for (int i = 0; i < 7; i++) {
                double side = (i - 3) * 0.12 + (hash(fx.getId() + burst, i) - 0.5) * 0.05;
                Vec3 v = f.scale(0.11 + 0.03 * (i % 2)).add(r.scale(side * 0.12)).add(0, 0.03, 0);
                Vec3 p = mouth.add(v.scale(bt)).add(0, -0.012 * bt * bt, 0);
                Vec3 pv = mouth.add(v.scale(Math.max(0, bt - 1.2))).add(0, -0.012 * Math.max(0, bt - 1.2) * Math.max(0, bt - 1.2), 0);
                if (fp && p.distanceTo(c.cam) < 0.6) continue;
                float a = fade * (1 - smooth((bt - 10) / 8f));
                c.ribbon(Layer.GLOW, pv, p, 0.05f, 0.03f, argb(a * 0.8f, BLOOD), argb(a, BLOOD_HOT));
            }
        }
        if (fp) return;
        // the cracked seal: a jagged red line across where the eye ring was
        Vec3[] crack = new Vec3[5];
        for (int i = 0; i < 5; i++) crack[i] = mouth.add(r.scale(-0.12 + 0.06 * i)).add(0, (i % 2 == 0 ? 0.03 : -0.03) + 0.02 * (2 - i), 0);
        line(c, Layer.HOT, crack, 0.03f, 0.02f, BLOOD_HOT, GOLD, fade * 0.8f, fade * 0.5f);
        // a drip down the chin
        float drip = Mth.clamp(t / 20f, 0, 1);
        c.ribbon(Layer.GLOW, mouth.add(r.scale(0.04)), mouth.add(r.scale(0.05)).add(0, -0.25 * drip, 0), 0.035f, 0.02f, argb(fade * 0.8f, BLOOD), argb(fade * 0.8f, BLOOD));
    }
}
