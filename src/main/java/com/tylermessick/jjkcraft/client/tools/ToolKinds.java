package com.tylermessick.jjkcraft.client.tools;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.client.strawdoll.Painter;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.GLOW;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.HOT;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.INK;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Cursed tool effects. Tools are not techniques, so each draws in its own colours: Kamutoke's white-blue lightning,
 * the chain's steel, Black Rope's black coils, the Prison Realm's bone cube, the spear's violet nullification, the
 * Dragon-Bone's blue jets, the Split Soul Katana's pale soul cut, the nunchaku's violet clack.
 */
public final class ToolKinds {
    private ToolKinds() {}

    static final int BOLT = 0xEAF6FF, BOLT_GLOW = 0x7AB8FF, BOLT_INK = 0x0A1030, STEEL = 0xB8BCC8, STEEL_D = 0x4A4C58, ROPE = 0x141218,
            VIOLET = 0x8A5CFF, VIOLET_L = 0xE4D8FF, INK_V = 0x0E0A18, SOUL = 0xD8ECFF, JET = 0x9AD8FF, BONE = 0xCFC6B0, BONE_D = 0x5A5448;

    public static void register() {
        SpellKinds.register("tool_lightning", ToolKinds::lightning);
        SpellKinds.register("tool_chain", ToolKinds::chain);
        SpellKinds.register("tool_rope", ToolKinds::rope);
        SpellKinds.register("tool_prison", ToolKinds::prison);
        SpellKinds.register("tool_nullify", ToolKinds::nullify);
        SpellKinds.register("tool_jet", ToolKinds::jet);
        SpellKinds.register("tool_soul_cut", ToolKinds::soulCut);
        SpellKinds.register("tool_nunchaku", ToolKinds::nunchaku);
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    static float far(FxCanvas c) {
        double d = c.cam.length();
        return (float) (Mth.clamp(d / 8.0, 1.0, 2.4) * Mth.clamp(d / 2.0, 0.55, 1.0));
    }

    /** A jagged bolt from a to b: midpoint displacement, seeded so every client draws the same bolt each tick. */
    static void bolt(Painter p, Vec3 a, Vec3 b, double width, float alpha, RandomSource r, int depth) {
        java.util.List<Vec3> pts = new java.util.ArrayList<>();
        pts.add(a);
        pts.add(b);
        double amp = a.distanceTo(b) * 0.18;
        for (int d = 0; d < depth; d++) {
            java.util.List<Vec3> next = new java.util.ArrayList<>();
            for (int i = 0; i < pts.size() - 1; i++) {
                Vec3 p0 = pts.get(i), p1 = pts.get(i + 1);
                next.add(p0);
                next.add(p0.add(p1).scale(0.5).add((r.nextDouble() - 0.5) * amp, (r.nextDouble() - 0.5) * amp * 0.4, (r.nextDouble() - 0.5) * amp));
            }
            next.add(pts.get(pts.size() - 1));
            pts = next;
            amp *= 0.55;
        }
        for (int i = 0; i < pts.size() - 1; i++) {
            Vec3 p0 = pts.get(i), p1 = pts.get(i + 1);
            p.ribbon(INK, p0, p1, width * 2.6, width * 2.6, argb(0.45f * alpha, BOLT_INK), argb(0.45f * alpha, BOLT_INK));
            p.ribbon(GLOW, p0, p1, width * 1.8, width * 1.8, argb(0.55f * alpha, BOLT_GLOW), argb(0.55f * alpha, BOLT_GLOW));
            p.ribbon(HOT, p0, p1, width * 0.6, width * 0.6, argb(0.95f * alpha, BOLT), argb(0.95f * alpha, BOLT));
            if (depth > 2 && i % 5 == 2 && r.nextFloat() < 0.6f) { // forks
                Vec3 dir = p1.subtract(p0).normalize().add((r.nextDouble() - 0.5) * 1.6, -0.3, (r.nextDouble() - 0.5) * 1.6);
                bolt(p, p0, p0.add(dir.scale(1.5 + r.nextDouble() * 2)), width * 0.5, alpha * 0.8f, r, 2);
            }
        }
    }

    /** Kamutoke: the strike from the sky onto the spot (len = height), a branch from the staff, a scorch on the ground. */
    static void lightning(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        float fade = c.fade();
        int tick = (int) c.age;
        float flick = (tick % 3 == 1) ? 0.55f : 1f;
        RandomSource r = RandomSource.create(fx.style() * 31L + tick / 2);
        Vec3 ground = c.onGround(Vec3.ZERO, 0.02f);
        if (c.age < 9) {
            bolt(p, ground.add(r.nextDouble() * 2 - 1, c.len(), r.nextDouble() * 2 - 1), ground.add(0, 0.2, 0), 0.22 * far(c), fade * flick, r, 5);
            Vec3 src = fx.target();
            if (src != null && c.age < 5) bolt(p, src.subtract(c.world), ground.add(0, 1.0, 0), 0.08 * far(c), fade * flick * 0.8f, r, 3);
        }
        if (c.age < 4) p.glow(ground.add(0, 0.8, 0), 3.0 * far(c), argb(0.6f * (1 - c.age / 4f), BOLT_GLOW));
        // the scorch: a star of short dark streaks lying on the ground
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2 / 10 + fx.style() * 0.3;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 g0 = c.onGround(d.scale(0.2), 0.03f), g1 = c.onGround(d.scale(1.1 + (i % 3) * 0.35), 0.03f);
            p.ribbon(INK, g0, g1, 0.28, 0.04, argb(0.6f * fade, 0x101018), argb(0f, 0x101018));
        }
        for (int i = 0; i < 6; i++) { // sparks
            double a = r.nextDouble() * Math.PI * 2;
            Vec3 at = ground.add(Math.cos(a) * (0.3 + c.age * 0.15), 0.2 + r.nextDouble() * 1.2, Math.sin(a) * (0.3 + c.age * 0.15));
            p.star(HOT, at, 0.12 * far(c), 0.02, c.age * 40 + i * 50, argb(0.8f * fade, BOLT));
        }
    }

    /** The chain: links fly from the hand to the target over len ticks and draw back. */
    static void chain(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        Entity owner = fx.follow();
        Vec3 end = fx.target();
        if (owner == null || end == null) return;
        Vec3 hand = owner.getEyePosition(c.partial).add(owner.getViewVector(c.partial).scale(0.4)).add(0, -0.35, 0).subtract(c.world);
        Vec3 to = end.subtract(c.world);
        float travel = Math.max(1, c.len());
        float out = ease(c.age / travel), back = Mth.clamp((c.age - travel - 3) / 6f, 0f, 1f);
        float reach = out * (1 - back);
        Vec3 tip = hand.lerp(to, reach);
        double len = hand.distanceTo(tip);
        int links = Math.max(2, (int) (len / 0.28));
        Vec3 dir = tip.subtract(hand).normalize();
        Vec3[] bs = Painter.basis(dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir);
        for (int i = 0; i < links; i++) {
            double t = (i + 0.5) / links;
            Vec3 at = hand.lerp(tip, t).add(0, -Math.sin(Math.PI * t) * 0.25 * len / 30.0 * (1 - out), 0);
            Vec3 side = (i % 2 == 0 ? bs[0] : bs[1]).scale(0.08);
            p.ribbon(GLOW, at.subtract(dir.scale(0.13)).add(side), at.add(dir.scale(0.13)).add(side), 0.07, 0.07, argb(0.95f, STEEL), argb(0.95f, STEEL_D));
            p.ribbon(GLOW, at.subtract(dir.scale(0.13)).subtract(side), at.add(dir.scale(0.13)).subtract(side), 0.07, 0.07, argb(0.95f, STEEL_D), argb(0.95f, STEEL));
        }
        boolean spear = fx.size() > 0;
        if (spear) {
            p.spike(GLOW, tip, dir, 0.7, 0.07, 45, argb(0.95f, SOUL), argb(0.95f, 0xFFFFFF), false);
            p.glow(tip, 0.4 * far(c), argb(0.4f * (1 - back), VIOLET));
        } else p.prism(GLOW, tip.subtract(dir.scale(0.15)), tip.add(dir.scale(0.15)), 0.08, 0xD8C080, 0.95f);
        if (reach > 0.95f && c.age < travel + 3) p.star(HOT, tip, 0.5 * far(c), 0.05, c.age * 30, argb(0.8f, 0xFFFFFF));
    }

    /** Black Rope: black coils that wind tight round the body for 2 s; a violet flare when it dispelled something. */
    static void rope(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        Entity host = fx.follow();
        float h = c.size() <= 0 ? 1.8f : c.size(), w = Math.max(0.4f, c.len());
        float fade = c.fade();
        float wind = ease(c.age / 6f);
        Vec3 prev = null;
        int turns = 5, steps = 60;
        for (int i = 0; i <= steps; i++) {
            float u = i / (float) steps;
            if (u > wind) break;
            double a = u * turns * Math.PI * 2 + c.age * 0.05;
            double r = w * 0.62 + 0.04 * Math.sin(u * 40);
            Vec3 at = new Vec3(Math.cos(a) * r, h * (0.12 + 0.75 * u), Math.sin(a) * r);
            if (prev != null) {
                p.ribbon(INK, prev, at, 0.13, 0.13, argb(0.95f * fade, ROPE), argb(0.95f * fade, ROPE));
                p.ribbon(GLOW, prev.add(0, 0.03, 0), at.add(0, 0.03, 0), 0.03, 0.03, argb(0.3f * fade, 0x4A4458), argb(0.3f * fade, 0x4A4458));
            }
            prev = at;
        }
        if (c.style() == 1 && c.age < 12) {
            float a = 1 - c.age / 12f;
            p.glow(new Vec3(0, h * 0.55, 0), 1.2 * far(c), argb(0.5f * a, VIOLET));
            for (int i = 0; i < 6; i++) {
                double ang = i * Math.PI / 3;
                p.thorn(new Vec3(Math.cos(ang) * 0.3, h * 0.55, Math.sin(ang) * 0.3), new Vec3(Math.cos(ang), 0.3, Math.sin(ang)), 0.6 * ease(c.age / 5f), 0.05, 45,
                        VIOLET, VIOLET_L, INK_V, a);
            }
        }
    }

    /** Prison Realm: style 0 the cube unfolds round the target (opening), style 1 it is sealed inside the closed cube. */
    static void prison(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c).solid(true);
        float s = Math.max(1.2f, c.size() * 0.75f);
        boolean sealed = c.style() == 1;
        float k = sealed ? 1f : ease(c.age / 18f);
        float half = s * (sealed ? 1f : 2.2f - 1.2f * k);
        Vec3 mid = new Vec3(0, c.size() * 0.5, 0);
        // twelve edges of bone and six panels: the panels slide in as it closes, eyes open on the closed faces
        double e = 0.08 * s;
        int edge = BONE, panel = 0x3E3A34;
        for (int ax = 0; ax < 3; ax++) {
            for (int sa = -1; sa <= 1; sa += 2) for (int sb = -1; sb <= 1; sb += 2) {
                Vec3 a = corner(ax, -1, sa, sb, half).add(mid), b = corner(ax, 1, sa, sb, half).add(mid);
                p.prism(GLOW, a, b, e, edge, 1f);
            }
        }
        if (k > 0.6f) {
            float pk = (k - 0.6f) / 0.4f;
            Painter tr = Painter.of(c);
            for (int ax = 0; ax < 3; ax++) for (int sg = -1; sg <= 1; sg += 2) {
                Vec3 n = ax == 0 ? new Vec3(sg, 0, 0) : ax == 1 ? new Vec3(0, sg, 0) : new Vec3(0, 0, sg);
                Vec3 u = ax == 0 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0), v = ax == 2 ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1);
                if (ax == 0) v = new Vec3(0, 0, 1);
                Vec3 ctr = mid.add(n.scale(half));
                double hh = half * pk;
                tr.quad(INK, ctr.add(u.scale(hh)).add(v.scale(hh)), ctr.add(u.scale(-hh)).add(v.scale(hh)), ctr.add(u.scale(-hh)).add(v.scale(-hh)),
                        ctr.add(u.scale(hh)).add(v.scale(-hh)), argb(0.92f, panel));
                if (sealed) tr.glow(ctr.add(n.scale(0.02)), 0.18 * s, argb(0.9f, 0xB02A3A));
            }
        }
        if (!sealed) {
            Painter tr = Painter.of(c);
            tr.glow(mid, half * 0.9, argb(0.25f * k, 0x6E5A8A));
        }
    }

    static Vec3 corner(int ax, int along, int sa, int sb, double h) {
        return switch (ax) {
            case 0 -> new Vec3(along * h, sa * h, sb * h);
            case 1 -> new Vec3(sa * h, along * h, sb * h);
            default -> new Vec3(sa * h, sb * h, along * h);
        };
    }

    /** Inverted Spear: the target's cursed energy is cut away in violet shards that fall off the body. */
    static void nullify(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        float h = c.size() <= 0 ? 1.8f : c.size();
        float fade = c.fade(), k = ease(c.age / 10f);
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9 + fx.getId() * 0.7;
            double y = h * (0.15 + 0.8 * ((i * 0.37) % 1.0));
            Vec3 base = new Vec3(Math.cos(a) * 0.45, y - k * 0.6, Math.sin(a) * 0.45);
            Vec3 dir = new Vec3(Math.cos(a), -0.6 - k, Math.sin(a));
            p.thorn(base, dir, 0.35 * (1 - k * 0.5), 0.06, 45, VIOLET, VIOLET_L, INK_V, fade * (1 - k * 0.7f));
        }
        if (c.age < 5) p.glow(new Vec3(0, h * 0.5, 0), 1.0 * far(c), argb(0.4f * (1 - c.age / 5f), VIOLET_L));
    }

    /** Dragon-Bone: the stored damage bursts out as blue jets from the blade's vents, along the blow. */
    static void jet(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        Vec3 d = fx.aimDir().normalize();
        Vec3[] bs = Painter.basis(d);
        float s = c.size(), fade = c.fade(), k = ease(c.age / 6f);
        for (int i = 0; i < 7; i++) {
            double a = i * Math.PI * 2 / 7;
            Vec3 off = bs[0].scale(Math.cos(a) * 0.35 * s).add(bs[1].scale(Math.sin(a) * 0.35 * s));
            Vec3 base = off.subtract(d.scale(0.5 * s));
            double len = (0.6 + 1.8 * k) * s;
            p.spike(GLOW, base, d.add(off.scale(0.6)), len, 0.14 * s, 45, argb(0.7f * fade, JET), argb(0f, JET), false);
            p.spike(HOT, base, d.add(off.scale(0.6)), len * 0.7, 0.05 * s, 45, argb(0.8f * fade, 0xFFFFFF), argb(0f, 0xFFFFFF), false);
        }
        if (c.age < 4) p.glow(Vec3.ZERO, 1.2 * s * far(c), argb(0.5f * (1 - c.age / 4f), JET));
    }

    /** Split Soul Katana: a pale crescent cut that passes through the body and a soul-white afterimage. */
    static void soulCut(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        Vec3 d = fx.aimDir().normalize();
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(d).normalize();
        float s = c.size(), fade = c.fade(), k = ease(c.age / 4f);
        Vec3 prev = null;
        for (int i = 0; i <= 12; i++) {
            double t = -1 + 2.0 * i / 12;
            if ((t + 1) / 2 > k) break;
            Vec3 at = side.scale(t * 0.9 * s).add(up.scale((0.5 - t * t * 0.5) * 0.6 * s - 0.2 * s));
            if (prev != null) {
                float a = fade * (1 - (float) Math.abs(t) * 0.5f);
                p.ribbon(GLOW, prev, at, 0.22 * s, 0.22 * s, argb(0.45f * a, 0x9AB8D8), argb(0.45f * a, 0x9AB8D8));
                p.ribbon(HOT, prev, at, 0.06 * s, 0.06 * s, argb(0.9f * a, SOUL), argb(0.9f * a, SOUL));
            }
            prev = at;
        }
    }

    /** Nunchaku at four stacks: a violet clack ring of stars round the struck point. */
    static void nunchaku(SpellFx fx, FxCanvas c) {
        Painter p = Painter.of(c);
        float fade = c.fade(), k = ease(c.age / 6f);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + c.age * 0.2;
            Vec3 at = new Vec3(Math.cos(a) * (0.3 + 0.7 * k), Math.sin(a * 2) * 0.15, Math.sin(a) * (0.3 + 0.7 * k));
            p.star(HOT, at, 0.2 * far(c), 0.03, c.age * 25 + i * 45, argb(0.85f * fade, VIOLET_L));
        }
        p.glow(Vec3.ZERO, 0.8 * far(c), argb(0.35f * fade * (1 - k), VIOLET));
    }

    static LivingEntity living(Entity e) {
        return e instanceof LivingEntity l ? l : null;
    }

    static Minecraft mc() {
        return Minecraft.getInstance();
    }

    static int lerp(int a, int b, float t) {
        return Pal.lerp(a, b, t);
    }
}
