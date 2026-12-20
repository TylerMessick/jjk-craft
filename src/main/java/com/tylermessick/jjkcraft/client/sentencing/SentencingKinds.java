package com.tylermessick.jjkcraft.client.sentencing;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.client.strawdoll.Painter;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.sentencing.SentencingMoves;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.GLOW;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.HOT;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.INK;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Deadly Sentencing's SpellFx kinds, in the technique palette: brass (mid) and parchment gold (light) on ink (dark),
 * indigo (accent) for cursed energy. A court's look: hard square seals, straight rays, stamped edges, robes of ink.
 * <ul>
 *   <li>ds_impact: the gavel's seal stamps where the blow lands: a square brass frame with depth that bursts outward
 *       across the face of the blow, straight indigo rays along it and parchment sparks; on the ground (style 1) it
 *       lies on the terrain.</li>
 *   <li>ds_sweep: the grown gavel's swing: a tall smear of ink and brass that follows the arc at waist height, the
 *       head's leading edge hot, dust scuffed along the ground under it.</li>
 *   <li>ds_judgeman: Judgeman rises (style 0) or sinks (style 1): parchment ribbons winding round the figure out of a
 *       pool of ink and brass light hugging the ground.</li>
 *   <li>ds_confiscate: the technique pulled out of the defendant's chest in indigo threads into a closing brass box.</li>
 *   <li>ds_execute: the sentence: one vertical cut of black with gold edges through the body, shards of ink.</li>
 * </ul>
 */
public final class SentencingKinds {
    private SentencingKinds() {}

    public static void register() {
        SpellKinds.register(SentencingMoves.FX_IMPACT, SentencingKinds::impact);
        SpellKinds.register(SentencingMoves.FX_SWEEP, SentencingKinds::sweep);
        SpellKinds.register(SentencingMoves.FX_JUDGEMAN, SentencingKinds::judgeman);
        SpellKinds.register(SentencingMoves.FX_CONFISCATE, SentencingKinds::confiscate);
        SpellKinds.register(SentencingMoves.FX_EXECUTE, SentencingKinds::execute);
        SpellKinds.register(SentencingMoves.FX_PROP, (fx, c) -> {}); // drawn on the player (GavelProps)
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    static Vec3[] basis(Vec3 d) {
        return Painter.basis(d.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : d.normalize());
    }

    /** Distance-aware scale so a shape still reads at 20 blocks without bloating at the lens. */
    static float far(FxCanvas c) {
        double d = c.cam.length();
        return (float) (Mth.clamp(d / 8.0, 1.0, 2.2) * Mth.clamp(d / 2.0, 0.55, 1.0));
    }

    // ------------------------------------------------------------------ impact

    static void impact(SpellFx fx, FxCanvas c) {
        Pal p = c.pal;
        Painter pt = Painter.of(c);
        boolean ground = c.style() == 1;
        float k = ease(c.age / 5f), fade = c.fade();
        float s = c.size() * (c.style() == 2 ? 0.75f : 1f);
        Vec3 n = ground ? new Vec3(0, 1, 0) : fx.aimDir().normalize();
        Vec3[] bs = ground ? new Vec3[]{new Vec3(1, 0, 0), new Vec3(0, 0, 1)} : basis(n);
        Vec3 o = ground ? c.onGround(Vec3.ZERO, 0.04f) : Vec3.ZERO;
        // the seal: a square frame with depth, bursting from 0.3 to 1.3 blocks (x size) and thinning as it goes
        float half = (0.3f + 1.0f * k) * s, bar = (0.16f - 0.08f * k) * s, depth = 0.12f * s;
        float a = fade * (1 - 0.5f * k);
        double roll = Math.toRadians(45 * (1 - k) + (fx.getId() % 4) * 7);
        Vec3 u = bs[0].scale(Math.cos(roll)).add(bs[1].scale(Math.sin(roll))), v = n.cross(u).normalize();
        for (int side = 0; side < 4; side++) {
            Vec3 du = side % 2 == 0 ? u : v, dv = side % 2 == 0 ? v : u;
            double sg = side < 2 ? 1 : -1;
            Vec3 mid = o.add(du.scale(sg * half));
            Vec3 a0 = mid.subtract(dv.scale(half + bar)), a1 = mid.add(dv.scale(half + bar));
            pt.prism(GLOW, a0, a1, bar, p.mid(), 0.95f * a);
            pt.prism(INK, a0.add(n.scale(-depth)), a1.add(n.scale(-depth)), bar * 1.3, p.dark(), 0.7f * a);
            pt.ribbon(HOT, a0.add(n.scale(depth * 0.6)), a1.add(n.scale(depth * 0.6)), bar * 0.5, bar * 0.5,
                    argb(0.8f * a, p.light()), argb(0.8f * a, p.light()));
        }
        // straight rays of indigo along the face of the blow, eight of them, ink-lined
        float rays = (0.4f + 1.6f * ease(c.age / 4f)) * s * far(c) * 0.8f;
        for (int i = 0; i < 8; i++) {
            double t = Math.PI * 2 * i / 8 + roll;
            Vec3 d = u.scale(Math.cos(t)).add(v.scale(Math.sin(t)));
            Vec3 base = o.add(d.scale(half * 0.6));
            double len = rays * (i % 2 == 0 ? 1.0 : 0.6);
            pt.thorn(base, ground ? d.add(0, 0.18, 0) : d.add(n.scale(0.25)), len, 0.07 * s, 45, p.accent(), p.light(), p.dark(), fade * (1 - k * 0.6f));
        }
        // the flash at the moment of contact and parchment sparks thrown straight out
        if (c.age < 3) pt.glow(o.add(n.scale(0.1)), 0.9 * s * far(c), argb(0.55f * (1 - c.age / 3f), p.light()));
        for (int i = 0; i < 6; i++) {
            double t = Math.PI * 2 * (i + 0.5) / 6 + roll * 1.7;
            Vec3 d = u.scale(Math.cos(t)).add(v.scale(Math.sin(t))).add(n.scale(0.5)).normalize();
            Vec3 at = o.add(d.scale((0.5 + 2.2 * ease(c.age / 8f)) * s));
            pt.star(HOT, at, 0.16 * s * far(c), 0.03 * s, c.age * 20 + i * 30, argb(0.8f * fade, p.light()));
        }
    }

    // ------------------------------------------------------------------ sweep

    static void sweep(SpellFx fx, FxCanvas c) {
        Pal p = c.pal;
        Painter pt = Painter.of(c);
        float r = c.size(), arc = c.len() <= 0 ? 150 : c.len();
        Vec3 fwd = fx.aimDir();
        fwd = new Vec3(fwd.x, 0, fwd.z).normalize();
        Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
        // the swing travels from the caster's right to the left over 4 ticks, the smear trails 1.6 ticks behind
        float head = Mth.clamp(c.age / 4f, 0f, 1f), tail = Mth.clamp((c.age - 1.6f) / 4f, 0f, 1f);
        float fade = c.fade() * (1 - Mth.clamp((c.age - 6f) / 8f, 0f, 1f));
        int steps = 18;
        Vec3 prevLo = null, prevHi = null, prevMid = null;
        float prevT = 0;
        for (int i = 0; i <= steps; i++) {
            float t = tail + (head - tail) * i / steps;
            double ang = Math.toRadians(arc / 2 - arc * t);       // +arc/2 is the right side
            Vec3 d = fwd.scale(Math.cos(ang)).add(right.scale(Math.sin(ang)));
            Vec3 lo = d.scale(r * 0.55).add(0, 0.55, 0), hi = d.scale(r).add(0, 1.65, 0), mid = d.scale(r * 0.92).add(0, 1.15, 0);
            if (prevLo != null) {
                float a0 = fade * (0.25f + 0.75f * (i - 1f) / steps), a1 = fade * (0.25f + 0.75f * (float) i / steps);
                pt.quad(INK, prevLo, prevHi, hi, lo, argb(0.0f, p.dark()), argb(0.75f * a0, p.dark()), argb(0.75f * a1, p.dark()), argb(0.0f, p.dark()));
                pt.quad(GLOW, prevMid, prevHi.add(0, 0.12, 0), hi.add(0, 0.12, 0), mid, argb(0.15f * a0, p.mid()), argb(0.6f * a0, p.mid()),
                        argb(0.6f * a1, p.mid()), argb(0.15f * a1, p.mid()));
                pt.ribbon(HOT, prevHi, hi, 0.1, 0.16, argb(0.7f * a0, p.light()), argb(0.8f * a1, p.light()));
            }
            prevLo = lo; prevHi = hi; prevMid = mid; prevT = t;
        }
        // the giant head's leading face: a brass block at the head of the arc while it travels
        if (c.age < 5) {
            double ang = Math.toRadians(arc / 2 - arc * head);
            Vec3 d = fwd.scale(Math.cos(ang)).add(right.scale(Math.sin(ang)));
            Vec3 tan = d.cross(new Vec3(0, 1, 0)).normalize();
            Vec3 at = d.scale(r * 0.96).add(0, 1.15, 0);
            pt.prism(GLOW, at.subtract(tan.scale(0.55)), at.add(tan.scale(0.55)), 0.42, p.mid(), 0.5f * fade);
            pt.glow(at, 0.9 * far(c), argb(0.35f * fade, p.light()));
        }
        // dust scuffed along the ground under the arc, terrain-hugging strokes
        for (int i = 0; i < 9; i++) {
            float t = (i + 0.5f) / 9f;
            if (t > head) break;
            double ang = Math.toRadians(arc / 2 - arc * t);
            Vec3 d = fwd.scale(Math.cos(ang)).add(right.scale(Math.sin(ang)));
            Vec3 tan = d.cross(new Vec3(0, 1, 0)).normalize().scale(-1);
            Vec3 g0 = c.onGround(d.scale(r * 0.8), 0.06f), g1 = c.onGround(d.scale(r * 0.8).add(tan.scale(0.9)), 0.06f);
            float a = fade * (1 - Mth.clamp((c.age - t * 4f) / 10f, 0f, 1f));
            pt.ribbon(INK, g0, g1, 0.35, 0.05, argb(0.45f * a, Pal.lerp(p.dark(), p.mid(), 0.3f)), argb(0f, p.dark()));
        }
    }

    // ------------------------------------------------------------------ Judgeman rising / sinking

    static void judgeman(SpellFx fx, FxCanvas c) {
        Pal p = c.pal;
        Painter pt = Painter.of(c);
        boolean sink = c.style() == 1;
        float life = Math.max(1, fx.life());
        float k = Mth.clamp(c.age / life, 0f, 1f), fade = c.fade();
        float pool = (sink ? 1 - k * 0.6f : ease(c.age / 6f)) * 1.3f;
        Vec3 g = c.onGround(Vec3.ZERO, 0.05f);
        // the pool: a filled disc of ink with a brass edge that hugs the ground
        int seg = 20;
        Vec3 prevIn = null, prevOut = null;
        for (int i = 0; i <= seg; i++) {
            double t = Math.PI * 2 * i / seg;
            Vec3 dIn = new Vec3(Math.cos(t), 0, Math.sin(t)).scale(pool * 0.75), dOut = dIn.scale(1.0 / 0.75);
            Vec3 in = c.onGround(dIn, 0.05f), out = c.onGround(dOut, 0.05f);
            if (prevIn != null) {
                pt.quad(INK, g, prevIn, in, g, argb(0.8f * fade, p.dark()), argb(0.7f * fade, p.dark()), argb(0.7f * fade, p.dark()), argb(0.8f * fade, p.dark()));
                pt.quad(GLOW, prevIn, prevOut, out, in, argb(0.6f * fade, p.mid()), argb(0f, p.light()), argb(0f, p.light()), argb(0.6f * fade, p.mid()));
            }
            prevIn = in; prevOut = out;
        }
        // parchment ribbons winding up round the figure (or down when it sinks), six strands, each a tapered strip
        float h = 3.0f;
        for (int s = 0; s < 6; s++) {
            Vec3 prev = null;
            for (int i = 0; i <= 14; i++) {
                float u = i / 14f;
                float rise = sink ? 1 - k : ease(c.age / (life * 0.7f));
                if (u > rise) break;
                double ang = s * Math.PI / 3 + u * 5.5 + c.age * (sink ? -0.25 : 0.25);
                double rad = 0.75 - 0.25 * u;
                Vec3 at = g.add(Math.cos(ang) * rad, u * h, Math.sin(ang) * rad);
                if (prev != null) {
                    float a = fade * (1 - u * 0.6f);
                    pt.ribbon(GLOW, prev, at, 0.14, 0.12, argb(0.7f * a, p.light()), argb(0.6f * a, p.light()));
                    pt.ribbon(INK, prev.add(0, -0.04, 0), at.add(0, -0.04, 0), 0.2, 0.17, argb(0.35f * a, p.dark()), argb(0.3f * a, p.dark()));
                }
                prev = at;
            }
        }
        if (!sink && c.age < 6) pt.glow(g.add(0, 1.2, 0), 1.6 * far(c), argb(0.4f * (1 - c.age / 6f), p.light()));
    }

    // ------------------------------------------------------------------ confiscation

    static void confiscate(SpellFx fx, FxCanvas c) {
        Pal p = c.pal;
        Painter pt = Painter.of(c);
        Entity host = fx.follow();
        float h = c.size() <= 0 ? 1.8f : c.size();
        float fade = c.fade();
        float k = ease(c.age / 24f);
        Vec3 chest = new Vec3(0, h * 0.62, 0), box = new Vec3(0, h + 1.2, 0);
        // threads of indigo drawn out of the chest, curving up into the box
        for (int s = 0; s < 7; s++) {
            double ang = s * Math.PI * 2 / 7 + c.age * 0.05;
            Vec3 out = new Vec3(Math.cos(ang) * 0.9, 0.3, Math.sin(ang) * 0.9);
            Vec3 prev = chest;
            for (int i = 1; i <= 10; i++) {
                float u = i / 10f;
                if (u > k + 0.15f) break;
                Vec3 q = quad(chest, chest.add(out).add(0, 0.6, 0), box, u);
                float a = fade * (1 - 0.5f * u);
                pt.ribbon(GLOW, prev, q, 0.08, 0.05, argb(0.75f * a, p.accent()), argb(0.6f * a, p.accent()));
                pt.ribbon(HOT, prev, q, 0.025, 0.02, argb(0.6f * a, Pal.lerp(p.accent(), p.light(), 0.5f)), argb(0.5f * a, p.light()));
                prev = q;
            }
        }
        // the box: a brass cube whose lid closes once the threads are in
        float bs = 0.32f;
        float lid = Mth.clamp((c.age - 18f) / 6f, 0f, 1f);
        pt.prism(GLOW, box.add(0, -bs, 0), box.add(0, bs * (1 - 0.0f), 0), bs, p.mid(), 0.95f * fade);
        pt.prism(GLOW, box.add(0, bs + 0.02 + 0.3 * (1 - lid), 0), box.add(0, bs + 0.12 + 0.3 * (1 - lid), 0), bs * 1.08, Pal.lerp(p.mid(), p.light(), 0.3f), 0.95f * fade);
        if (lid >= 1 && c.age < 30) pt.glow(box, 0.8 * far(c), argb(0.5f * (1 - (c.age - 24f) / 6f), p.light()));
    }

    static Vec3 quad(Vec3 a, Vec3 b, Vec3 c, float t) {
        Vec3 ab = a.lerp(b, t), bc = b.lerp(c, t);
        return ab.lerp(bc, t);
    }

    // ------------------------------------------------------------------ the execution

    static void execute(SpellFx fx, FxCanvas c) {
        Pal p = c.pal;
        Painter pt = Painter.of(c);
        float s = c.size(), fade = c.fade();
        boolean miss = c.style() == 1;
        Vec3 d = fx.aimDir();
        Vec3 flat = new Vec3(d.x, 0, d.z).lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : new Vec3(d.x, 0, d.z).normalize();
        Vec3 side = new Vec3(-flat.z, 0, flat.x);
        float k = ease(c.age / 3f);
        float len = 1.6f * s * (miss ? 0.8f : 1.2f);
        Vec3 top = new Vec3(0, len, 0).add(flat.scale(-0.3 * s)), bot = new Vec3(0, -len * k, 0).add(flat.scale(0.4 * s * k));
        // the cut: a black blade-line with gold edges, sharp at both ends
        float w = (miss ? 0.12f : 0.22f) * s * (1 - 0.6f * Mth.clamp((c.age - 4) / 10f, 0f, 1f));
        pt.ribbon(INK, top, bot, w * 2.2, w * 2.2, argb(0.85f * fade, p.dark()), argb(0.85f * fade, p.dark()));
        pt.ribbon(GLOW, top.add(side.scale(w)), bot.add(side.scale(w)), w * 0.5, w * 0.5, argb(0.9f * fade, p.mid()), argb(0.9f * fade, p.mid()));
        pt.ribbon(HOT, top, bot, w * 0.35, w * 0.35, argb(0.85f * fade, p.light()), argb(0.85f * fade, p.light()));
        if (miss) return;
        // shards of ink flung out sideways from the cut, and the gold flash
        for (int i = 0; i < 10; i++) {
            double t = (i - 4.5) / 4.5;
            Vec3 at = new Vec3(0, t * len * 0.7, 0);
            Vec3 dir = side.scale(i % 2 == 0 ? 1 : -1).add(0, 0.2 * t, 0).add(flat.scale(0.4));
            float a = fade * (1 - Mth.clamp(c.age / 18f, 0f, 1f));
            pt.thorn(at.add(dir.scale(0.2 + 1.2 * ease(c.age / 8f))), dir, 0.45 * s, 0.06 * s, 45, p.accent(), p.light(), p.dark(), a);
        }
        if (c.age < 4) pt.glow(Vec3.ZERO, 2.0 * s * far(c), argb(0.6f * (1 - c.age / 4f), p.light()));
    }
}
