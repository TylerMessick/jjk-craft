package com.tylermessick.jjkcraft.client.spell.strawdoll;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.client.strawdoll.Painter;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.strawdoll.Nails;
import com.tylermessick.jjkcraft.move.strawdoll.SdFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.GLOW;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.HOT;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Straw Doll technique: client drawing for its SpellFx kinds, registered in client setup. Palette from the technique
 * JSON: straw-gold cursed energy (mid, light) with brown ink (dark) and nail steel (accent). Every shape follows the
 * nail, the swing or the body it belongs to; nothing is a flat ring or a random scatter.
 */
public final class StrawDollKinds {
    private StrawDollKinds() {}

    public static final int STEEL_DARK = 0x5E5E6C;

    public static void register() {
        SpellKinds.register(SdFx.NAIL, StrawDollKinds::nail);
        SpellKinds.register(SdFx.LAUNCH, StrawDollKinds::launch);
        SpellKinds.register(SdFx.HAIRPIN, StrawDollKinds::hairpin);
        SpellKinds.register(SdFx.SLAM, StrawDollKinds::slam);
        SpellKinds.register(SdFx.TRAIL, StrawDollKinds::trail);
        SpellKinds.register(SdFx.LIGHT_NAIL, StrawDollKinds::lightNail);
        SpellKinds.register(SdFx.REMNANT, StrawDollKinds::remnant);
        SpellKinds.register(SdFx.PROP, (fx, c) -> {}); // the hand props are drawn on the player (StrawDollProps)
    }

    // ---------------------------------------------------------------- shared

    /** Cursed-energy glow: a warm gold between the palette's mid and light. */
    public static int glowOf(Pal p) {
        return Pal.lerp(p.mid(), p.light(), 0.35f);
    }

    public static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    static float body(Entity e, float partial) {
        return e instanceof LivingEntity le ? Mth.rotLerp(partial, le.yBodyRotO, le.yBodyRot) : e.getViewYRot(partial);
    }

    /** Tip and direction of a nail-framed shape: world-fixed, or riding its host's body (style NAIL_IN_ENTITY). */
    static Vec3[] frame(SpellFx fx, FxCanvas c) {
        if ((fx.style() & SdFx.NAIL_IN_ENTITY) != 0) {
            Entity host = fx.follow();
            Vec3 off = fx.target();
            if (host == null || off == null) return null;
            float yaw = body(host, c.partial);
            return new Vec3[]{Nails.rotY(off, yaw), Nails.rotY(fx.aimDir(), yaw)};
        }
        return new Vec3[]{FxCanvas.ORIGIN, fx.aimDir()};
    }

    // ---------------------------------------------------------------- nail

    /**
     * How much a nail's glow grows with camera distance, so a nail still reads at 20 blocks: 1 up to 7 blocks, then
     * linear (about 2.9 at 20 blocks, capped at 3.4), and shrunk under 2.2 blocks so a nail right at the lens (first
     * person, a nail in a close target) never bloats. Only the cursed-energy glow scales; the steel nail stays its size.
     */
    static float distScale(double dist) {
        return (float) (Mth.clamp(dist / 7.0, 1.0, 3.4) * Mth.clamp(dist / 2.2, 0.5, 1.0));
    }

    static void nail(SpellFx fx, FxCanvas c) {
        Vec3[] f = frame(fx, c);
        if (f == null) return;
        Painter p = Painter.of(c);
        Vec3 tip = f[0], d = f[1].normalize();
        float size = fx.size();
        double len = SdFx.NAIL_LEN * size;
        int glow = glowOf(c.pal), hot = c.pal.light();
        float fade = fx.life() > 0 ? c.fade() : Mth.clamp(c.age / 2f, 0f, 1f);
        Vec3 head = tip.subtract(d.scale(len));
        int style = fx.style();
        boolean flying = (style & (SdFx.NAIL_IN_ENTITY | SdFx.NAIL_IN_BLOCK)) == 0;
        float k = distScale(c.cam.subtract(tip.subtract(d.scale(len * 0.5))).length());
        if (flying) {
            double speed = fx.getDeltaMovement().length();
            // the streak: about one tick of travel behind the head, longer the farther away, never back past the
            // strike point the nail left from
            double flown = (c.age + 0.6) * Math.max(speed, 1.2);
            double trail = Math.min(Math.min(3.0, 0.4 + speed * 1.15) * size * (0.8 + 0.3 * k), flown);
            Vec3 end = head.subtract(d.scale(trail));
            double w = 0.2 * size * k;
            // a sheath of cursed energy round the shaft, a broad gold streak behind it and a hot core down its middle
            p.ribbon(GLOW, tip.add(d.scale(0.05 * k)), head, w * 0.85, w * 1.1, argb(0.5f * fade, glow), argb(0.45f * fade, glow));
            p.ribbon(GLOW, head, end, w * 1.15, 0.0, argb(0.5f * fade, Pal.lerp(c.pal.mid(), glow, 0.5f)), argb(0f, c.pal.mid()));
            p.ribbon(HOT, tip, end.add(d.scale(trail * 0.25)), w * 0.38, 0.0, argb(0.8f * fade, hot), argb(0f, hot));
            Vec3 side = Painter.basis(d)[0].scale(0.1 * size * Math.min(k, 2f));
            for (int s = -1; s <= 1; s += 2) {
                Vec3 a = head.add(side.scale(s)).subtract(d.scale(0.15));
                p.ribbon(HOT, a, a.subtract(d.scale(trail * 0.65)), 0.03 * size * k, 0.0, argb(0.45f * fade, hot), argb(0f, hot));
            }
            // the glint: a turning four-point star on the steel, flickering as the nail spins
            float flick = 0.75f + 0.25f * Mth.sin(c.age * 2.1f + fx.getId());
            Vec3 at = tip.subtract(d.scale(len * 0.35));
            p.glow(at, 0.26 * size * k, argb(0.32f * fade, glow));
            p.star(HOT, at, 0.24 * size * k * flick, 0.022 * size * k, 45 + c.age * 38, argb(0.8f * fade, hot));
        } else {
            boolean primed = (style & SdFx.NAIL_PRIMED) != 0;
            float pulse = 0.5f + 0.5f * Mth.sin(c.age * 0.32f + fx.getId());
            float a = primed ? 0.85f : 0.24f + 0.16f * pulse;
            float kw = Math.min(k, 1.8f);
            Vec3 knot = head.subtract(d.scale(0.04));
            p.ribbon(primed ? HOT : GLOW, tip, knot, (primed ? 0.2 : 0.11) * size * kw, (primed ? 0.26 : 0.15) * size * kw,
                    argb(a * fade, primed ? hot : glow), argb(a * 0.8f * fade, glow));
            // the pulse: a soft glow round the head breathing with the nail's own rhythm, a hot core in it (so it
            // still shows on dark stone far off) and the glint
            p.glow(knot, ((primed ? 0.42 : 0.19 + 0.1 * pulse) * size) * k, argb((primed ? 0.32f : 0.34f + 0.18f * pulse) * fade, glow));
            if (!primed) p.star(HOT, knot, 0.07 * size * k, 0.035 * size * k, 0, argb((0.45f + 0.3f * pulse) * fade, hot));
            p.star(HOT, knot, (primed ? 0.34 : 0.13 + 0.07 * pulse) * size * k, 0.016 * size * k, 45 + c.age * (primed ? 9 : 1),
                    argb((primed ? 0.8f : 0.6f) * fade, hot));
            if (primed) p.glow(tip.subtract(d.scale(len * 0.5)), 0.42 * size * kw, argb(0.28f, glow));
            else wisp(p, c, knot, size * (0.5f + 0.5f * k), fx.getId(), pulse, fade, glow, hot);
        }
        p.nail(tip, d, len, size, c.pal.accent(), STEEL_DARK, fade);
    }

    /** A small cursed-energy wisp curling up off an embedded nail's head, swaying and tapering as it rises. */
    static void wisp(Painter p, FxCanvas c, Vec3 base, float s, int seed, float pulse, float fade, int glow, int hot) {
        Vec3 view = p.eye.subtract(base);
        Vec3 side = new Vec3(view.z, 0, -view.x);
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        double h = 0.42 * s * (0.85 + 0.15 * pulse);
        int n = 6;
        Vec3 prev = base;
        for (int i = 1; i <= n; i++) {
            float u = i / (float) n;
            double sway = Mth.sin(c.age * 0.21f + u * 4.2f + seed * 0.7f) * 0.07 * s * u;
            Vec3 at = base.add(0, h * u, 0).add(side.scale(sway));
            float a0 = 0.42f * (1 - (u - 1f / n)), a1 = 0.42f * (1 - u);
            p.ribbon(GLOW, prev, at, 0.09 * s * (1.15 - u + 1f / n), 0.09 * s * (1.15 - u), argb(a0 * 1.3f * fade, glow), argb(a1 * 1.3f * fade, glow));
            p.ribbon(HOT, prev, at, 0.025 * s, 0.02 * s, argb(a0 * 0.8f * fade, hot), argb(a1 * 0.8f * fade, hot));
            prev = at;
        }
    }

    // ---------------------------------------------------------------- launch flash and embed sparks

    static void launch(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        Vec3 d = fx.aimDir().normalize();
        int glow = glowOf(c.pal);
        float t = c.age;
        float e = ease(t / 1.6f), f = 1f - Mth.clamp((t - 1.5f) / Math.max(1f, fx.life() - 1.5f), 0f, 1f);
        if (fx.style() == 1) { // a nail biting in: four short sparks thrown back out of the hole
            Vec3[] b = Painter.basis(d);
            for (int i = 0; i < 4; i++) {
                double ang = Math.toRadians(i * 90 + 20);
                Vec3 radial = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
                p.thorn(FxCanvas.ORIGIN, Painter.tilt(d, radial, 58), 0.38 * e, 0.03, 45, glow, c.pal.light(), c.pal.dark(), f);
            }
            if (t < 2) p.star(HOT, FxCanvas.ORIGIN, 0.3, 0.03, 20, argb(0.8f, c.pal.light()));
            return;
        }
        // the hammer meets the nails: three forward streaks (one per nail), a cross of sparks, a hot core. In front of the
        // caster's own eyes (first person, the strike point is under a block away) it is drawn smaller so it reads as a
        // flash at the hammer, not beams across the screen.
        double near = Mth.clamp(c.cam.length() / 1.6, 0.45, 1.0);
        Vec3 right = d.cross(new Vec3(0, 1, 0));
        right = right.lengthSqr() < 1e-6 ? new Vec3(-1, 0, 0) : right.normalize();
        Vec3 up = right.cross(d).normalize();
        for (int k = -1; k <= 1; k++) {
            Vec3 base = right.scale(k * 0.2);
            p.thorn(base, Painter.tilt(d, right, k * 6), (k == 0 ? 1.4 : 1.05) * e * near, 0.05 * near, 45, glow, c.pal.light(), c.pal.dark(), f);
        }
        if (t < 4) {
            float g = 1 - t / 4f;
            for (Vec3 s : new Vec3[]{up, up.scale(-1), right, right.scale(-1)}) {
                p.thorn(FxCanvas.ORIGIN, Painter.tilt(s, d.scale(-1), 25), 0.42 * g * near, 0.04 * near, 45, glow, c.pal.light(), c.pal.dark(), g);
            }
            p.star(HOT, FxCanvas.ORIGIN, (0.6 * g + 0.1) * near, 0.05 * near, 45, argb(0.85f * g, c.pal.light()));
            p.diamond(HOT, FxCanvas.ORIGIN, d, 0.35 * near, 0.1 * g * near, argb(0.8f * g, c.pal.light()));
        }
    }

    // ---------------------------------------------------------------- hairpin

    static void hairpin(SpellFx fx, FxCanvas c) {
        Vec3[] fr = frame(fx, c);
        if (fr == null) return;
        Painter p = Painter.of(c);
        Vec3 tip = fr[0], d = fr[1].normalize(), back = d.scale(-1);
        // the burst is laid along the nail that was there: its length rides in len (NAIL_LEN * nail_size)
        double len = fx.len() > 0.05f ? fx.len() : SdFx.NAIL_LEN;
        Vec3 head = tip.subtract(d.scale(len)), mid = tip.subtract(d.scale(len * 0.5));
        int glow = glowOf(c.pal), hot = c.pal.light(), ink = c.pal.dark();
        float t = c.age;
        float e = ease(t / 2.2f) * fx.size(), f = 1f - Mth.clamp((t - 3f) / 9f, 0f, 1f);
        Vec3[] b = Painter.basis(d);
        // the spine: out of the head along the nail, and on through the point
        p.thorn(head, back, 1.9 * e, 0.12 * (0.4 + 0.6 * f), 45, glow, hot, ink, f);
        p.thorn(tip.subtract(d.scale(0.1)), d, 0.85 * e, 0.09 * (0.4 + 0.6 * f), 45, glow, hot, ink, f);
        // a crown of thorns opening back along the nail, and a lower ring standing off the shaft
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(i * 60 + 15);
            Vec3 radial = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
            p.thorn(head, Painter.tilt(back, radial, 42), (i % 2 == 0 ? 1.2 : 0.75) * e, 0.075 * (0.4 + 0.6 * f), 45 + i * 15, glow, hot, ink, f);
            double ang2 = Math.toRadians(i * 60 + 45);
            Vec3 radial2 = b[0].scale(Math.cos(ang2)).add(b[1].scale(Math.sin(ang2)));
            p.thorn(mid, Painter.tilt(back, radial2, 78), 0.5 * e, 0.05 * (0.4 + 0.6 * f), 45, glow, hot, ink, f * 0.9f);
        }
        if (t < 4) {
            float g = 1 - t / 4f;
            p.diamond(HOT, mid, d, 0.6 * g + 0.15, 0.17 * g, argb(0.85f * g, hot));
            p.star(HOT, mid, 0.9 * g + 0.2, 0.06, 45, argb(0.8f * g, hot));
            p.glow(mid, 0.9 * g + 0.2, argb(0.3f * g, glow));
        }
        // the nail itself breaks into four steel shards that fly off around the shaft
        float s = (float) Math.pow(Mth.clamp(t / 12f, 0f, 1f), 0.6);
        for (int i = 0; i < 4; i++) {
            double ang = Math.toRadians(i * 90 + 30);
            Vec3 radial = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
            Vec3 dir = Painter.tilt(back, radial, 64);
            Vec3 at = mid.add(dir.scale(0.2 + 1.3 * s)).add(0, -0.03 * t * t * 0.25, 0);
            Vec3 along = Painter.tilt(d, radial, 30 + t * 25);
            p.prism(GLOW, at, at.add(along.scale(0.13)), 0.018, c.pal.accent(), f);
        }
    }

    // ---------------------------------------------------------------- hammer slam

    static void slam(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        Vec3 d = fx.aimDir().normalize();
        Vec3 flat = new Vec3(d.x, 0, d.z);
        flat = flat.lengthSqr() < 1e-4 ? c.fwd() : flat.normalize();
        Vec3 up = new Vec3(0, 1, 0), right = flat.cross(up).normalize();
        float s = fx.size(), t = c.age;
        float e = ease(t / 2f), f = 1f - Mth.clamp((t - 3f) / 9f, 0f, 1f);
        int glow = glowOf(c.pal), hot = c.pal.light(), ink = c.pal.dark();
        Vec3 o = up.scale(0.1 * t);
        // the blow goes up through the body: a fan of thorns opening upward across the swing
        double[] ang = {-50, -25, 0, 25, 50};
        double[] len = {1.2, 1.75, 2.4, 1.75, 1.2};
        for (int i = 0; i < 5; i++) {
            p.thorn(o, Painter.tilt(d, right, ang[i]), len[i] * s * e, 0.12 * s * (0.35 + 0.65 * f), 45, glow, hot, ink, f);
        }
        if (t < 4) {
            float g = 1 - t / 4f;
            // the impact frame: a flat cross of short sparks at the contact
            for (Vec3 v : new Vec3[]{right, right.scale(-1), Painter.tilt(up.scale(-1), flat, 30)}) {
                p.thorn(FxCanvas.ORIGIN, v, 0.75 * s * g, 0.07 * s, 45, glow, hot, ink, g);
            }
            p.star(HOT, FxCanvas.ORIGIN, 1.1 * s * g + 0.2, 0.08, 0, argb(0.85f * g, hot));
            p.diamond(HOT, FxCanvas.ORIGIN, d, 0.6 * s * g, 0.14 * s * g, argb(0.85f * g, hot));
            p.glow(FxCanvas.ORIGIN, 1.0 * s * g + 0.2, argb(0.32f * g, glow));
        }
    }

    /** Speed lines under a launched body, from the launch point up to its feet. */
    static void trail(SpellFx fx, FxCanvas c) {
        Vec3 start = fx.target();
        if (start == null) return;
        Painter p = Painter.of(c);
        float w = fx.size(), h = fx.len(), fade = c.fade() * (1f - 0.6f * c.progress());
        Vec3 feet = FxCanvas.ORIGIN;
        double drop = Math.min(4.5, Math.max(0, c.world.y - start.y));
        if (drop < 0.2) return;
        Vec3 view = p.eye.subtract(feet.add(0, h * 0.5, 0));
        Vec3 side = new Vec3(view.z, 0, -view.x);
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        int glow = glowOf(c.pal);
        for (int i = -1; i <= 1; i++) {
            Vec3 top = feet.add(side.scale(i * w * 0.55)).add(0, h * (i == 0 ? 0.35 : 0.15), 0);
            Vec3 bottom = top.add(0, -drop * (i == 0 ? 1.0 : 0.75), 0);
            p.ribbon(HOT, top, bottom, 0.05, 0.01, argb(0.65f * fade, c.pal.light()), argb(0f, c.pal.light()));
        }
        p.ribbon(GLOW, feet.add(0, h * 0.4, 0), feet.add(0, -drop, 0), w * 0.9, w * 0.2, argb(0.2f * fade, glow), argb(0f, glow));
    }

    // ---------------------------------------------------------------- resonance

    static void lightNail(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        float s = fx.size(), t = c.age;
        Vec3 d = fx.aimDir().normalize();
        Vec3 chest = new Vec3(0, fx.len() * 0.62, 0);
        int glow = glowOf(c.pal), hot = c.pal.light(), ink = c.pal.dark();
        float e = ease(t / 3f), f = 1f - Mth.clamp((t - 10f) / 16f, 0f, 1f);
        Vec3[] b = Painter.basis(d);
        // the nail of light, point first out of the chest
        double nailLen = 1.7 * s;
        Vec3 tip = chest.add(d.scale(nailLen * e - 0.25 * s));
        Vec3 headIn = tip.subtract(d.scale(nailLen));
        p.ribbon(GLOW, headIn, tip, 0.5 * s * f, 0.3 * s * f, argb(0.35f * f, glow), argb(0.3f * f, glow));
        p.prism(HOT, headIn, tip.subtract(d.scale(0.4 * s)), 0.05 * s, hot, 0.9f * f);
        p.thorn(tip.subtract(d.scale(0.42 * s)), d, 0.42 * s, 0.085 * s, 45, glow, hot, ink, f);
        // a starburst where it breaks out, leaning the way the nail goes, and a thorn out of the back
        for (int i = 0; i < 8; i++) {
            double ang = Math.toRadians(i * 45 + 22.5);
            Vec3 radial = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang)));
            p.thorn(chest.add(d.scale(0.12 * s)), Painter.tilt(radial, d, 24), (i % 2 == 0 ? 1.0 : 0.6) * s * e, 0.065 * s * (0.4 + 0.6 * f),
                    45, glow, hot, ink, f);
        }
        p.thorn(chest, d.scale(-1), 0.65 * s * e, 0.08 * s, 45, glow, hot, ink, f * 0.85f);
        if (t < 8) {
            float g = 1 - t / 8f;
            for (int i = 0; i < 4; i++) {
                double ang = Math.toRadians(i * 90 + 45);
                Vec3 radial = b[0].scale(Math.cos(ang)).add(b[1].scale(Math.sin(ang))).scale(0.2 * s);
                Vec3 a = chest.add(radial).add(d.scale(0.3 * s));
                p.ribbon(HOT, a, a.add(d.scale(2.4 * s * e)), 0.035, 0.0, argb(0.6f * g, hot), argb(0f, hot));
            }
        }
        if (t < 5) {
            float g = 1 - t / 5f;
            p.star(HOT, chest, 1.4 * s * g + 0.2, 0.08 * s, 45, argb(0.85f * g, hot));
            p.glow(chest, 1.0 * s * g + 0.3, argb(0.35f * g, glow));
        }
    }

    // ---------------------------------------------------------------- remnant

    static void remnant(SpellFx fx, FxCanvas c) {
        Entity owner = fx.ownerId() < 0 ? null : fx.level().getEntity(fx.ownerId());
        if (owner == null) return;
        Painter p = Painter.of(c);
        Vec3 to = owner.getPosition(c.partial).add(0, owner.getBbHeight() * 0.55, 0).subtract(c.world);
        float u = Mth.clamp(c.age / Math.max(1f, fx.life()), 0f, 1f);
        Vec3 at = bezier(FxCanvas.ORIGIN, to, ease(u));
        Vec3 prev = bezier(FxCanvas.ORIGIN, to, ease(Math.max(0, u - 0.22f)));
        int glow = glowOf(c.pal);
        float fade = 1f - Mth.clamp((u - 0.8f) / 0.2f, 0f, 1f);
        p.ribbon(GLOW, prev, at, 0.0, 0.12, argb(0f, glow), argb(0.45f * fade, glow));
        // the scrap: a torn little patch of cloth with a dark stain, tumbling
        double spin = c.age * 0.9;
        Vec3 a = new Vec3(Math.cos(spin), 0.35, Math.sin(spin)).normalize().scale(0.11);
        Vec3 bb = new Vec3(0, 1, 0).cross(a).normalize().scale(0.08).add(0, 0.06, 0);
        int cloth = Pal.shade(0xB9B2A4, p.lit), stain = 0x6A1418;
        p.quad(GLOW, at.subtract(a).subtract(bb), at.add(a.scale(0.8)).subtract(bb), at.add(a).add(bb), at.subtract(a.scale(0.7)).add(bb.scale(1.2)),
                argb(fade, cloth));
        p.quad(GLOW, at.subtract(a.scale(0.25)).subtract(bb.scale(0.3)), at.add(a.scale(0.3)).subtract(bb.scale(0.25)),
                at.add(a.scale(0.25)).add(bb.scale(0.35)), at.subtract(a.scale(0.3)).add(bb.scale(0.3)), argb(fade, stain));
    }

    static Vec3 bezier(Vec3 a, Vec3 b, float t) {
        Vec3 m = a.add(b).scale(0.5).add(0, 1.2, 0);
        Vec3 p = a.lerp(m, t), q = m.lerp(b, t);
        return p.lerp(q, t);
    }
}
