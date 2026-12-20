package com.tylermessick.jjkcraft.client.spell.shrine;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.shrine.Sr;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Shrine's SpellFx kinds. Palette (Design tab: Shrine and Sukuna): blood #8B0000, near-black #1A0000, bone #E8DCC4,
 * accent #FF2A3D; Fuga's fire runs from that blood red through ember orange to a bone-white core. Rules kept here:
 * a cut is invisible except a 1-2 frame line (bone over a dark outline, so it reads on bright ground too) and what it
 * leaves: grooves carved exactly where its plane meets block faces ({@link Grooves}), and wound lines wrapped round the
 * bodies it went through. Every shape is placed by the move's geometry (planes, lattices, meridians, a hex field), never
 * scattered at random.
 */
public final class ShrineKinds {
    private ShrineKinds() {}

    static final int BLOOD = 0x8B0000, DARK = 0x1A0000, BONE = 0xE8DCC4, ACC = 0xFF2A3D, INKC = 0x080000;
    static final int FIRE = 0xFF6A1A, EMBER = 0xC21A10, FLAME_HOT = 0xFFD9A8, SCORCH = 0x140604;
    static final Vec3 UP = new Vec3(0, 1, 0);

    public static void register() {
        SpellKinds.register(Sr.CUT, ShrineKinds::cut);
        SpellKinds.register(Sr.BODY_CUT, ShrineKinds::bodyCut);
        SpellKinds.register(Sr.CLEAVE, ShrineKinds::cleave);
        SpellKinds.register(Sr.WEB, ShrineKinds::web);
        SpellKinds.register(Sr.FUGA_DRAW, FugaDraw::draw);
        SpellKinds.register(Sr.FUGA_BLAST, FugaDraw::blast);
        SpellKinds.register(Sr.FIRE_FIELD, FugaDraw::field);
        SpellKinds.register(Sr.WORLD_DRAW, ShrineKinds::worldDraw);
        SpellKinds.register(Sr.WORLD_CUT, ShrineKinds::worldCut);
        SpellKinds.register(Sr.DOMAIN, ShrineKinds::domain);
        SpellKinds.register(Sr.TAKEOVER, ShrineKinds::takeover);
    }

    // ---------------------------------------------------------------- helpers

    static float clamp01(float t) { return Mth.clamp(t, 0f, 1f); }
    static float smooth(float t) { t = clamp01(t); return t * t * (3 - 2 * t); }
    static float easeOut(float t) { t = clamp01(t); return 1 - (1 - t) * (1 - t); }

    static Sr.Cut cutOf(FxCanvas c) {
        Vec3 t = c.fx.target();
        double t0 = t == null ? 0 : t.x;
        return Sr.Cut.of(c.world, c.fwd(), Sr.roll(c.style()), c.size(), t0, c.len());
    }

    /** The colour of a fresh cut as it cools: bone, then accent, then blood (k 0..1). */
    static int cool(float k) {
        return k < 0.35f ? com.tylermessick.jjkcraft.client.spell.Pal.lerp(BONE, ACC, k / 0.35f)
                : com.tylermessick.jjkcraft.client.spell.Pal.lerp(ACC, BLOOD, (k - 0.35f) / 0.65f);
    }

    /**
     * Carved grooves: each segment lies on its block face; a dark groove, a blood rim and a hot hairline that cools.
     * {@code age} is ticks since the cut, {@code life} when it is gone, {@code w} the groove width.
     */
    static void grooves(FxCanvas c, float[] segs, float age, float life, float w) {
        if (segs.length == 0) return;
        float fade = clamp01((life - age) / Math.max(1f, life * 0.35f)) * clamp01(age / 0.6f + 0.4f);
        float heat = clamp01(1 - age / 14f);
        for (int i = 0; i + 8 < segs.length; i += 9) {
            Vec3 a = new Vec3(segs[i] - c.world.x, segs[i + 1] - c.world.y, segs[i + 2] - c.world.z);
            Vec3 b = new Vec3(segs[i + 3] - c.world.x, segs[i + 4] - c.world.y, segs[i + 5] - c.world.z);
            Vec3 n = new Vec3(segs[i + 6], segs[i + 7], segs[i + 8]);
            Vec3 e = b.subtract(a);
            if (e.lengthSqr() < 1e-6) continue;
            Vec3 side = n.cross(e).normalize();
            Vec3 lift = n.scale(0.006);
            flat(c, Layer.INK, a.add(lift), b.add(lift), side, w, argb(0.85f * fade, INKC));
            flat(c, Layer.GLOW, a.add(n.scale(0.008)), b.add(n.scale(0.008)), side, w * 0.5f, argb((0.45f + 0.45f * heat) * fade, cool(1 - heat)));
            if (heat > 0) flat(c, Layer.HOT, a.add(n.scale(0.01)), b.add(n.scale(0.01)), side, w * 0.22f, argb(0.9f * heat * fade, cool(1 - heat)));
        }
    }

    /** A strip from a to b lying in a plane (side = across it). */
    static void flat(FxCanvas c, Layer l, Vec3 a, Vec3 b, Vec3 side, float w, int col) {
        Vec3 s = side.scale(w / 2);
        c.quad(l, a.subtract(s), a.add(s), b.add(s), b.subtract(s), col);
    }

    /** A crisp line: a dark outline under a bright core (reads on bright ground and sky alike). */
    static void line(FxCanvas c, Vec3 a, Vec3 b, float w, int core, float alpha) {
        c.ribbon(Layer.INK, a, b, w * 2.4f, argb(0.55f * alpha, INKC));
        c.ribbon(Layer.GLOW, a, b, w * 1.6f, argb(0.7f * alpha, ACC));
        c.ribbon(Layer.HOT, a, b, w, argb(alpha, core));
    }

    /** A line with tapered ends, as a cut's flash. */
    static void slashLine(FxCanvas c, Vec3 a, Vec3 b, float w, int core, float alpha, float bow, Vec3 bowDir) {
        int n = 10;
        Vec3 prev = null;
        for (int i = 0; i <= n; i++) {
            float t = i / (float) n;
            Vec3 p = a.add(b.subtract(a).scale(t)).add(bowDir.scale(bow * 4 * t * (1 - t)));
            if (prev != null) {
                float taper = (float) Math.sin(Math.PI * (t - 0.5f / n));
                line(c, prev, p, w * (0.25f + 0.75f * taper), core, alpha);
            }
            prev = p;
        }
    }

    /**
     * A wound wrapped round a body: where the plane through {@code center} with normal {@code n} crosses the body's
     * cylinder (radius r, half height hh), as a loop on its surface.
     */
    static void wrap(FxCanvas c, Vec3 center, double r, double hh, Vec3 n, float w, int core, float alpha, boolean dark) {
        int seg = 28;
        Vec3 prev = null;
        boolean vertical = Math.abs(n.y) < 0.18;
        if (vertical) {
            Vec3 h = new Vec3(n.z, 0, -n.x);
            if (h.lengthSqr() < 1e-6) return;
            h = h.normalize();
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                Vec3 base = center.add(h.scale(r * sgn));
                Vec3 lean = UP.subtract(n.scale(UP.dot(n))).normalize();
                Vec3 a = base.subtract(lean.scale(hh)), b = base.add(lean.scale(hh));
                woundSeg(c, a, b, w, core, alpha, dark);
            }
            return;
        }
        for (int i = 0; i <= seg; i++) {
            double th = Math.PI * 2 * i / seg;
            Vec3 h = new Vec3(Math.cos(th), 0, Math.sin(th));
            double y = -r * h.dot(n) / n.y;
            if (Math.abs(y) > hh) { prev = null; continue; }
            Vec3 p = center.add(h.scale(r)).add(0, y, 0);
            if (prev != null) woundSeg(c, prev, p, w, core, alpha, dark);
            prev = p;
        }
    }

    static void woundSeg(FxCanvas c, Vec3 a, Vec3 b, float w, int core, float alpha, boolean dark) {
        if (dark) c.ribbon(Layer.INK, a, b, w * 2.2f, argb(0.7f * alpha, INKC));
        c.ribbon(Layer.GLOW, a, b, w * 1.3f, argb(0.8f * alpha, BLOOD));
        c.ribbon(Layer.HOT, a, b, w * 0.55f, argb(alpha, core));
    }

    // ---------------------------------------------------------------- Dismantle: the cut

    static void cut(SpellFx fx, FxCanvas c) {
        Sr.Cut cut = cutOf(c);
        float age = c.age, life = fx.life();
        int flags = Sr.flags(c.style());
        // the 1-frame line: the leading edge of the cut where it stopped, and a faint trace of its path
        if (age < 2.5f) {
            float a = age < 1.2f ? 1f : clamp01((2.5f - age) / 1.3f);
            Vec3 e0 = cut.at(-cut.halfW(), cut.t1()).subtract(c.world), e1 = cut.at(cut.halfW(), cut.t1()).subtract(c.world);
            slashLine(c, e0, e1, 0.07f, BONE, a, 0.35f, cut.f().scale(-1));
            // the path: the cut passes as one thin plane, seen as a line along its middle that is gone at once
            Vec3 p0 = cut.at(0, Math.max(cut.t0(), 1.2)).subtract(c.world), p1 = cut.at(0, cut.t1()).subtract(c.world);
            c.ribbon(Layer.HOT, p0, p1, 0.02f, 0.035f, argb(0f, BONE), argb(0.5f * a, BONE));
        }
        long key = ((long) fx.getId() << 8) | (age < 3 ? 0 : 1);
        // the grooves: a little past where the cut stopped, so the face it struck is carved too
        Sr.Cut carve = new Sr.Cut(cut.o(), cut.f(), cut.u(), cut.halfW(), cut.t0(), cut.t1() + 0.6);
        float[] segs = Grooves.of(key, carve, (flags & Sr.F_WORLD) != 0 ? 60000 : 9000);
        if (age >= 3) Grooves.forget(((long) fx.getId() << 8));
        grooves(c, segs, age, life, (flags & Sr.F_WORLD) != 0 ? 0.2f : 0.11f);
    }

    // ---------------------------------------------------------------- wounds on bodies

    static void bodyCut(SpellFx fx, FxCanvas c) {
        Entity e = fx.follow();
        if (e == null) return;
        float age = c.age, life = fx.life();
        int flags = Sr.flags(c.style());
        float r = Math.max(0.3f, e.getBbWidth() * 0.56f), hh = e.getBbHeight() * 0.5f;
        Vec3 center = new Vec3(0, hh, 0);
        float fade = clamp01((life - age) / 14f);
        float heat = clamp01(1 - age / 10f);
        int core = cool(1 - heat);
        Vec3[] fr = Sr.frame(c.fwd());
        if ((flags & Sr.F_WEB) != 0) {
            // the net's lattice across the body: two families of planes at +-45 degrees, three each
            for (int fam = -1; fam <= 1; fam += 2) {
                Vec3 line = Sr.cutLine(fr, 45 * fam);
                Vec3 n = fr[2].cross(line).normalize();
                for (int k = -1; k <= 1; k++) {
                    float t0 = (k + 1) * 2f + (fam > 0 ? 1 : 0);
                    if (age < t0) continue;
                    float a = fade * (age - t0 < 1.5f ? 1f : 0.8f);
                    wrap(c, center.add(n.scale(k * r * 0.55)), r, hh, n, 0.05f, age - t0 < 1.5f ? BONE : core, a, true);
                }
            }
            return;
        }
        Vec3 line = Sr.cutLine(fr, Sr.roll(c.style()));
        Vec3 n = fr[2].cross(line).normalize();
        boolean deep = (flags & Sr.F_DEEP) != 0;
        wrap(c, center, r, hh, n, deep ? 0.09f : 0.055f, age < 1.5f ? BONE : core, fade, true);
        // blood leaving the wound along the cut, evenly spaced on its front half
        if (age > 0.5f && age < 12) {
            float k = (age - 0.5f) / 11.5f;
            Vec3 toCam = c.cam.subtract(center).normalize();
            for (int i = 0; i < 6; i++) {
                double s = (i - 2.5) / 2.5 * r * 1.1;
                Vec3 p = center.add(line.scale(s));
                if (p.subtract(center).dot(toCam) < -0.2) continue;
                Vec3 out = line.scale(Math.signum(s) * 0.6).add(n.scale(i % 2 == 0 ? 0.5 : -0.5)).normalize();
                Vec3 a = p.add(out.scale(0.15 + k * 0.7)).add(0, -k * k * 0.6, 0);
                Vec3 b = a.add(out.scale(0.18 * (1 - k)));
                c.ribbon(Layer.GLOW, a, b, 0.05f * (1 - k), 0.01f, argb(0.85f * (1 - k), BLOOD), argb(0.4f * (1 - k), DARK));
            }
        }
    }

    // ---------------------------------------------------------------- Cleave

    static void cleave(SpellFx fx, FxCanvas c) {
        Entity e = fx.follow();
        if (e == null) return;
        float age = c.age, life = fx.life();
        int cuts = Math.max(3, Math.min(6, c.style()));
        float r = Math.max(0.3f, e.getBbWidth() * 0.58f), hh = e.getBbHeight() * 0.5f;
        Vec3 center = new Vec3(0, hh, 0);
        Vec3 dir = c.fwd();
        Vec3[] fr = Sr.frame(dir);
        float fade = clamp01((life - age) / 16f);
        // the palm's touch: where the body faces the caster, a short crimson bloom of five spokes
        Vec3 touch = center.subtract(new Vec3(dir.x, 0, dir.z).normalize().scale(r));
        if (age < 6) {
            float k = age / 6f;
            for (int i = 0; i < 5; i++) {
                double ang = Math.PI * 2 * i / 5 + 0.3;
                Vec3 spoke = fr[0].scale(Math.cos(ang)).add(fr[1].scale(Math.sin(ang)));
                c.ribbon(Layer.HOT, touch.add(spoke.scale(0.05 + 0.3 * k)), touch.add(spoke.scale(0.15 + 0.6 * k)),
                        0.06f * (1 - k), 0.01f, argb(0.8f * (1 - k), BONE), argb(0f, ACC));
            }
            c.billboard(Layer.GLOW, touch, 0.25f + 0.35f * k, 0, argb(0.5f * (1 - k), ACC));
        }
        // the star of chops through the body, one a tick, evenly turned about the line to the caster
        for (int i = 0; i < cuts; i++) {
            float t0 = i * 1.0f;
            if (age < t0) continue;
            float roll = 90f * i * 2 / cuts + 17;
            Vec3 line = Sr.cutLine(fr, roll);
            Vec3 n = fr[2].cross(line).normalize();
            float a = fade;
            boolean fresh = age - t0 < 1.6f;
            wrap(c, center, r, hh, n, fresh ? 0.06f : 0.05f, fresh ? BONE : cool(clamp01((age - t0) / 10f)), a, true);
            if (fresh) {
                Vec3 x0 = center.add(line.scale(-r * 2.2)), x1 = center.add(line.scale(r * 2.2));
                slashLine(c, x0.subtract(dir.scale(0.3)), x1.subtract(dir.scale(0.3)), 0.05f, BONE, 1f, 0.12f, dir.scale(-1));
            }
        }
        // the wounds open: deep slits along the chops once they are all through
        if (age > cuts + 1 && age < life) {
            float k = clamp01((age - cuts - 1) / 6f);
            for (int i = 0; i < cuts; i++) {
                float roll = 90f * i * 2 / cuts + 17;
                Vec3 line = Sr.cutLine(fr, roll);
                Vec3 a = touch.add(line.scale(-r * 0.9)), b = touch.add(line.scale(r * 0.9));
                c.ribbon(Layer.INK, a, b, 0.09f * k, argb(0.75f * fade, INKC));
                c.ribbon(Layer.GLOW, a, b, 0.05f * k, argb(0.85f * fade, BLOOD));
            }
        }
    }

    // ---------------------------------------------------------------- Dismantle Web

    static void web(SpellFx fx, FxCanvas c) {
        float age = c.age, life = fx.life();
        int style = c.style();
        int lines = Math.max(3, style & 255);
        float speed = ((style >> 8) & 255) / 10f;
        int cuts = Math.max(1, (style >> 16) & 15), every = Math.max(1, (style >> 20) & 15);
        float half = c.size(), depth = c.len();
        Vec3 start = fx.target() == null ? c.world : fx.target();
        Vec3 f = new Vec3(c.fwd().x, 0, c.fwd().z).normalize();
        Vec3 side = new Vec3(-f.z, 0, f.x);
        float dist = (float) start.distanceTo(c.world);
        int arrive = (int) Math.ceil(dist / Math.max(0.5f, speed));
        // a and b: the lattice's two directions, 45 degrees off level, in the net's plane
        Vec3 a = side.add(UP).normalize(), b = side.subtract(UP).normalize();
        double diag = half * Math.sqrt(2);
        if (age < arrive) {
            float k = age / Math.max(1, arrive);
            Vec3 at = start.subtract(c.world).add(c.world.subtract(start).scale(easeOut(k)));
            float sc = 0.25f + 0.75f * smooth(k * 1.4f);
            netLines(c, at, a, b, half * sc, lines, 0.03f, BONE, 0.55f + 0.35f * k, diag * sc);
        } else {
            for (int i = 0; i < cuts; i++) {
                float t0 = arrive + i * every;
                if (age < t0 || age > t0 + 3) continue;
                double d = cuts <= 1 ? 0 : depth * i / (cuts - 1.0);
                float al = age - t0 < 1.5f ? 1f : clamp01((t0 + 3 - age) / 1.5f);
                netLines(c, f.scale(d), a, b, half, lines, 0.05f, BONE, al, diag);
            }
        }
        // the lattice carved into whatever the net passed through (after the blocks it severed are gone)
        if (age >= arrive + 1) {
            float since = age - arrive - 1;
            double sp = 2 * diag / (lines + 1);
            for (int fam = 0; fam < 2; fam++) {
                Vec3 dirL = fam == 0 ? a : b, across = fam == 0 ? b : a;
                for (int i = 0; i < lines; i++) {
                    double q = (i - (lines - 1) / 2.0) * sp;
                    // the swept plane of this line: along the line, through the net's depth
                    Sr.Cut cut = new Sr.Cut(c.world.add(across.scale(q)), f, dirL, Math.max(0.1, diag - Math.abs(q)), -0.3, depth + 0.6);
                    float[] segs = Grooves.of(((long) fx.getId() << 8) | (fam * 32 + i), cut, 4000);
                    grooves(c, segs, since, life - arrive - 1, 0.09f);
                }
            }
        }
    }

    /** The diamond net: lines along a and along b, clipped to the square of half-size {@code half} (diag = half * sqrt 2). */
    static void netLines(FxCanvas c, Vec3 at, Vec3 a, Vec3 b, double half, int lines, float w, int col, float alpha, double diag) {
        double sp = 2 * diag / (lines + 1);
        for (int fam = 0; fam < 2; fam++) {
            Vec3 dirL = fam == 0 ? a : b, across = fam == 0 ? b : a;
            for (int i = 0; i < lines; i++) {
                double q = (i - (lines - 1) / 2.0) * sp;
                double len = Math.max(0.05, diag - Math.abs(q));
                Vec3 m = at.add(across.scale(q));
                line(c, m.subtract(dirL.scale(len)), m.add(dirL.scale(len)), w, col, alpha);
            }
        }
        // the square's frame: where the net's edges are, faint
        Vec3 sx = a.add(b).normalize().scale(half), sy = a.subtract(b).normalize().scale(half);
        Vec3[] k = {at.add(sx).add(sy), at.add(sx).subtract(sy), at.subtract(sx).subtract(sy), at.subtract(sx).add(sy)};
        for (int i = 0; i < 4; i++) c.ribbon(Layer.GLOW, k[i], k[(i + 1) % 4], w * 0.8f, argb(0.35f * alpha, ACC));
    }
    // ---------------------------------------------------------------- World-Cutting Slash

    /** The tell before the cut: lines of the coming cut drawn in toward the hands, then the hairline across space. */
    static void worldDraw(SpellFx fx, FxCanvas c) {
        Entity e = fx.follow();
        if (e == null) return;
        float age = c.age, impact = Math.max(10, c.size());
        Vec3[] fr = Sr.frame(c.fwd());
        Vec3 line = Sr.cutLine(fr, Sr.roll(c.style()));
        Vec3 hands = new Vec3(0, e.getBbHeight() * 0.68, 0).add(fr[2].scale(0.42));
        float build = smooth(age / (impact * 0.75f));
        // gathered space: parallel strands of the cut line, evenly spaced, converging on the hands as the chant goes on
        for (int i = 0; i < 9; i++) {
            float lane = (i - 4) / 4f;
            Vec3 off = fr[2].cross(line).normalize().scale(lane * (1.6 - 1.4 * build));
            double len = 0.4 + 2.6 * build;
            float a = 0.25f + 0.45f * build;
            c.ribbon(Layer.INK, hands.add(off).subtract(line.scale(len)), hands.add(off).add(line.scale(len)), 0.035f, argb(0.5f * a, INKC));
            c.ribbon(Layer.GLOW, hands.add(off).subtract(line.scale(len)), hands.add(off).add(line.scale(len)), 0.02f, argb(a, ACC));
        }
        // the tell: from 70% of the way, the hairline of the cut appears across the view, growing out of the hands
        if (age > impact * 0.7f) {
            float k = smooth((age - impact * 0.7f) / (impact * 0.3f));
            Vec3 a = hands.subtract(line.scale(14 * k)), b = hands.add(line.scale(14 * k));
            line(c, a, b, 0.018f, BONE, 0.9f);
        }
    }

    static void worldCut(SpellFx fx, FxCanvas c) {
        Sr.Cut cut = cutOf(c);
        float age = c.age, life = fx.life();
        // the cut through space: 4 frames of the sheet's edges and evenly spaced streaks running along it
        if (age < 5) {
            float a = age < 3 ? 1f : clamp01((5 - age) / 2f);
            Vec3 near0 = cut.at(-cut.halfW(), cut.t0()).subtract(c.world), near1 = cut.at(cut.halfW(), cut.t0()).subtract(c.world);
            Vec3 far0 = cut.at(-cut.halfW(), cut.t1()).subtract(c.world), far1 = cut.at(cut.halfW(), cut.t1()).subtract(c.world);
            line(c, near0, near1, 0.06f, BONE, a);
            line(c, far0, far1, 0.08f, BONE, a * 0.8f);
            for (int i = -9; i <= 9; i++) {
                double s = cut.halfW() * i / 9.5;
                float run = clamp01(age / 2.5f);
                Vec3 p0 = cut.at(s, cut.t0()).subtract(c.world);
                Vec3 p1 = cut.at(s, cut.t0() + (cut.t1() - cut.t0()) * run).subtract(c.world);
                c.ribbon(Layer.HOT, p0, p1, 0.012f, 0.03f, argb(0.15f * a, BONE), argb(0.75f * a, BONE));
            }
            // a black sliver of erased space along the centre of the sheet
            Vec3 m0 = cut.at(-cut.halfW() * 0.9, cut.t0() + 2).subtract(c.world), m1 = cut.at(cut.halfW() * 0.9, cut.t1() * 0.6).subtract(c.world);
            c.ribbon(Layer.INK, m0, m1, 0.16f * a, argb(0.9f * a, 0x000000));
            c.ribbon(Layer.HOT, m0, m1, 0.03f, argb(0.8f * a, BONE));
        }
        long key = ((long) fx.getId() << 8) | (age < 3 ? 0 : 1);
        float[] segs = Grooves.of(key, cut, 60000);
        if (age >= 3) Grooves.forget(((long) fx.getId() << 8));
        grooves(c, segs, age, life, 0.22f);
    }

    // ---------------------------------------------------------------- Malevolent Shrine: storm and carved ground

    static void domain(SpellFx fx, FxCanvas c) {
        float age = c.age;
        float R = c.size();
        int storm = c.style() - 1;
        float collapse = c.len();
        float fade = collapse > 0 ? clamp01(1 - (age - collapse) / 20f) : 1f;
        if (storm < 0 || fade <= 0) return;
        float sAge = age - storm;
        int kNow = (int) Math.floor(sAge / Sr.STORM_EVERY);
        int keep = 22; // chords alive at once (66 ticks of grooves)
        for (int k = Math.max(0, kNow - keep); k <= kNow; k++) {
            float ka = sAge - k * Sr.STORM_EVERY; // age of chord k
            if (ka < 0) continue;
            Vec3[] ch = Sr.stormChord(k, R);
            double off = ch[1].length();
            double halfLen = Math.sqrt(Math.max(1, R * R - off * off)) * 0.98;
            Vec3 mid = ch[1];
            Vec3 d = ch[0];
            // the flash: one long cut along the ground and its echoes through the air above it, 1-2 frames
            if (ka < 2.2f) {
                float a = (ka < 1.2f ? 1f : clamp01((2.2f - ka) / 1f)) * fade;
                Vec3 prev = null;
                int n = Math.max(4, (int) (halfLen / 2));
                for (int i = 0; i <= n; i++) {
                    double s = -halfLen + 2 * halfLen * i / n;
                    Vec3 p = c.onGround(mid.add(d.scale(s)), 0.06f);
                    if (prev != null) line(c, prev, p, 0.05f, BONE, a);
                    prev = p;
                }
                for (int h = 1; h <= 3; h++) {
                    double y = h * 1.15;
                    double hl = halfLen * (0.55 - 0.1 * h);
                    Vec3 base = c.onGround(mid, 0f);
                    Vec3 a0 = base.add(d.scale(-hl)).add(0, y, 0).add(d.cross(UP).scale(0.35 * h)), a1 = base.add(d.scale(hl)).add(0, y, 0).add(d.cross(UP).scale(0.35 * h));
                    slashLine(c, a0, a1, 0.035f, BONE, a * (0.9f - 0.2f * h), 0.25f, UP.scale(-1));
                }
            }
            // the groove it leaves in the ground (computed once the shredded blocks are gone)
            if (ka >= 2) {
                Vec3 g = c.onGround(mid, 0f);
                Vec3 o = c.world.add(g).add(0, -1.2, 0);
                Sr.Cut cut = new Sr.Cut(o, UP, d, halfLen, 0, 4.2);
                float[] segs = Grooves.of(((long) fx.getId() << 16) | k, cut, 6000);
                grooves(c, segs, ka - 2, keep * Sr.STORM_EVERY - 2, 0.1f);
            }
        }
        // everyone inside is cut without pause: an X turning on each body every 5 ticks
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        AABB box = new AABB(c.world, c.world).inflate(R, 8, R);
        for (Entity e : mc.level.getEntities((Entity) null, box, x -> x instanceof LivingEntity && x.isAlive() && x.getId() != fx.ownerId())) {
            if (e.position().distanceToSqr(c.world) > R * R) continue;
            Vec3 p = e.getPosition(c.partial).subtract(c.world);
            float r = Math.max(0.3f, e.getBbWidth() * 0.58f), hh = e.getBbHeight() * 0.5f;
            Vec3 center = p.add(0, hh, 0);
            Vec3 toCam = c.cam.subtract(center);
            Vec3 f = new Vec3(toCam.x, 0, toCam.z).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : new Vec3(toCam.x, 0, toCam.z).normalize();
            Vec3[] fr = Sr.frame(f);
            int beat = (int) Math.floor(sAge / 5f);
            float bAge = sAge - beat * 5;
            for (int j = 0; j < 2; j++) {
                float roll = (j == 0 ? 35 : -35) + 14 * Mth.sin(beat * 1.7f + e.getId());
                Vec3 line = Sr.cutLine(fr, roll);
                Vec3 n = fr[2].cross(line).normalize();
                float a = (bAge < 1.4f ? 1f : clamp01((5 - bAge) / 3.6f)) * fade;
                wrap(c, center, r, hh, n, 0.05f, bAge < 1.4f ? BONE : cool(clamp01(bAge / 5f)), a, true);
                if (bAge < 1.4f) {
                    slashLine(c, center.add(line.scale(-r * 2.4)), center.add(line.scale(r * 2.4)), 0.04f, BONE, a, 0.1f, f);
                }
            }
        }
    }

    // ---------------------------------------------------------------- Takeover / a finger's power waking

    static void takeover(SpellFx fx, FxCanvas c) {
        Entity e = fx.follow();
        if (e == null) return;
        float age = c.age, life = fx.life();
        boolean flare = c.style() == 1;
        float fade = clamp01(age / 6f) * clamp01((life - age) / 10f);
        float r = Math.max(0.3f, e.getBbWidth() * 0.62f), h = e.getBbHeight();
        // pressure rising off the body: twelve columns evenly round it, each a tapered streak climbing on its own beat
        int cols = 12;
        for (int i = 0; i < cols; i++) {
            double th = Math.PI * 2 * i / cols + age * 0.02;
            Vec3 base = new Vec3(Math.cos(th) * r, 0, Math.sin(th) * r);
            float ph = ((age * (flare ? 0.09f : 0.05f) + i * 0.37f) % 1f);
            float y0 = (float) (h * (0.05 + 0.9 * ph)), y1 = y0 + 0.35f + 0.35f * (1 - ph);
            float a = (float) Math.sin(Math.PI * ph) * fade * (flare ? 0.9f : 0.7f);
            Vec3 p0 = base.add(0, y0, 0), p1 = base.scale(0.85).add(0, y1, 0);
            c.ribbon(Layer.INK, p0, p1, 0.12f, 0.02f, argb(0.5f * a, INKC), argb(0f, INKC));
            c.ribbon(Layer.GLOW, p0, p1, 0.07f, 0.01f, argb(a, BLOOD), argb(0.2f * a, ACC));
        }
        // two slit eyes under the brow, facing the way the body looks
        if (e instanceof LivingEntity le) {
            float yaw = le.getViewYRot(c.partial);
            Vec3 fwd = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
            Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
            Vec3 eye = new Vec3(0, le.getEyeHeight() + 0.02, 0).add(fwd.scale(0.27));
            for (int s = -1; s <= 1; s += 2) {
                Vec3 m = eye.add(right.scale(0.11 * s));
                Vec3 a = m.add(right.scale(-0.05)).add(0, 0.012 * s, 0), b = m.add(right.scale(0.05)).add(0, -0.012 * s, 0);
                c.ribbon(Layer.HOT, a, b, 0.025f, argb(0.9f * fade, ACC));
                c.billboard(Layer.GLOW, m, 0.07f, 0, argb(0.35f * fade, ACC));
            }
        }
    }
}
