package com.tylermessick.jjkcraft.client.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.Random;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Shapes for the hub: the examiner's techniques (slate-blue cursed energy and paper talismans), the Detention Center's
 * shifting doorways, and the Finger Bearer (ichor, bile, claw rakes, the landing slam). Every shape is built from layered
 * ribbons and quads following the body or the move; ground shapes hug the terrain.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HubFx {
    private HubFx() {}

    // examiner cursed energy (slate blue) and talisman paper
    static final int CE_DARK = 0x1C2A3A, CE_MID = 0x4F7EA8, CE_LIGHT = 0x9FC2E0, CE_HOT = 0x7FAAD6;
    static final int PAPER = 0xE6DAB8, PAPER_SHADE = 0xB9A880, SIGIL = 0x9E1F2B;
    // curse body: ichor, crimson, flesh, bone, bile
    static final int ICHOR = 0x14070A, CRIMSON = 0x7A1426, FLESH = 0xB0505C, BONE = 0xD2C3A4, BILE = 0x6F7A20, BILE_DARK = 0x262B0C,
            SICK = 0xC9C25A;

    @SubscribeEvent
    static void setup(FMLClientSetupEvent e) {
        SpellKinds.register("hub_palm", HubFx::palm);
        SpellKinds.register("hub_dash", HubFx::dash);
        SpellKinds.register("hub_talisman", HubFx::talisman);
        SpellKinds.register("hub_bind", HubFx::bind);
        SpellKinds.register("hub_shock", HubFx::shock);
        SpellKinds.register("hub_flash", HubFx::flash);
        SpellKinds.register("hub_shift", HubFx::shift);
        SpellKinds.register("fb_claw", HubFx::claw);
        SpellKinds.register("fb_slam", HubFx::slam);
        SpellKinds.register("fb_ichor", HubFx::ichor);
        SpellKinds.register("fb_regrow", HubFx::regrow);
        SpellKinds.register("fb_bile", HubFx::bile);
        SpellKinds.register("fb_spit", HubFx::spit);
        SpellKinds.register("fb_scream", HubFx::scream);
    }

    static Random rnd(SpellFx fx, int salt) {
        return new Random(fx.getId() * 9973L + salt);
    }

    // ================================================================ examiner

    /** Palm strike: a cone of pressure spikes bursting forward from the palm, two lagging shells, a compact hot core. */
    static void palm(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade() * (1 - p * 0.6f);
        float big = c.style() == 1 ? 1.5f : 1f;
        Random r = rnd(fx, 1);
        int n = 14;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + r.nextFloat() * 0.3;
            float spread = (0.55f + r.nextFloat() * 0.5f) * big;
            float reach = (0.5f + 0.9f * Mth.sqrt(p)) * big * (0.7f + r.nextFloat() * 0.6f);
            Vec3 out = c.local(Math.cos(a) * spread, Math.sin(a) * spread, 0.6).normalize();
            Vec3 s = out.scale(0.15 * big), e = out.scale(reach);
            c.ribbon(Layer.GLOW, s, e, 0.14f * big, 0.0f, argb(0.55f * f, CE_MID), argb(0f, CE_MID));
            c.ribbon(Layer.HOT, s, e.scale(0.7), 0.05f * big, 0.0f, argb(0.6f * f, CE_HOT), argb(0f, CE_HOT));
        }
        // two shells: rings of short arcs perpendicular to the strike, pushed forward as they open
        for (int k = 0; k < 2; k++) {
            float pk = Mth.clamp(p * 1.4f - k * 0.25f, 0, 1);
            float rad = (0.3f + 1.1f * pk) * big, fwd = 0.2f + 0.9f * pk;
            int seg = 20;
            for (int i = 0; i < seg; i++) {
                if (((i + k) & 3) == 3) continue;
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 0.8) / seg;
                Vec3 A = c.local(Math.cos(a0) * rad, Math.sin(a0) * rad, fwd), B = c.local(Math.cos(a1) * rad, Math.sin(a1) * rad, fwd);
                c.ribbon(Layer.GLOW, A, B, 0.09f * big, argb(0.45f * f * (1 - pk), CE_LIGHT));
            }
        }
        c.billboard(Layer.INK, Vec3.ZERO, 0.32f * big * (1 - p), c.age * 9, argb(0.45f * f, CE_DARK));
        c.billboard(Layer.HOT, Vec3.ZERO, 0.22f * big * (1 - p * 0.7f), c.age * -7, argb(0.75f * f, CE_HOT));
    }

    /** Dash: after-image streaks at foot, hip and shoulder height along the path, dust kicked up along the ground. */
    static void dash(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        float len = c.size();
        Vec3 dir = c.fwd();
        for (int k = 0; k < 3; k++) {
            double h = 0.35 + k * 0.6;
            float tail = Mth.clamp(p * 2.2f, 0, 1);
            Vec3 a = dir.scale(len * tail).add(0, h, 0), b = dir.scale(len).add(0, h, 0);
            c.ribbon(Layer.INK, a, b, 0.42f - k * 0.08f, 0.2f, argb(0.25f * f, CE_DARK), argb(0.45f * f, CE_DARK));
            c.ribbon(Layer.GLOW, a, b, 0.3f - k * 0.05f, 0.12f, argb(0.05f * f, CE_MID), argb(0.5f * f, CE_MID));
            c.ribbon(Layer.HOT, a.add(dir.scale(len * 0.3)), b, 0.02f, 0.06f, argb(0f, CE_HOT), argb(0.55f * f, CE_HOT));
        }
        Random r = rnd(fx, 2);
        for (int i = 0; i < 10; i++) {
            float u = r.nextFloat();
            Vec3 at = c.onGround(dir.scale(len * u).add(c.right().scale(r.nextGaussian() * 0.35)), 0.15f + p * 0.5f * r.nextFloat());
            c.billboard(Layer.GLOW, at, 0.18f + 0.25f * p, r.nextFloat() * 360, argb(0.35f * f * (1 - p), 0x7A7166));
        }
    }

    /** A paper talisman in flight: a fluttering strip with a red sigil, trailing a thin thread of cursed energy. */
    static void talisman(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        Vec3 d = fx.getDeltaMovement().lengthSqr() > 1e-4 ? fx.getDeltaMovement().normalize() : c.fwd();
        Vec3 side = d.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = c.right();
        side = side.normalize();
        float flutter = Mth.sin(c.age * 1.7f + c.style() * 2f) * 0.5f;
        Vec3 up = side.cross(d).normalize().scale(Math.cos(flutter)).add(side.scale(Math.sin(flutter)));
        Vec3 w = up.scale(0.11), l = d.scale(0.26);
        paperQuad(c, Vec3.ZERO, l, w, f);
        c.ribbon(Layer.GLOW, d.scale(-0.25), d.scale(-1.6), 0.08f, 0f, argb(0.45f * f, CE_MID), argb(0f, CE_MID));
        c.ribbon(Layer.HOT, d.scale(-0.25), d.scale(-0.9), 0.025f, 0f, argb(0.5f * f, CE_HOT), argb(0f, CE_HOT));
    }

    /** A paper strip centred at {@code at}: half-length vector l, half-width vector w; red sigil bars on it. */
    static void paperQuad(FxCanvas c, Vec3 at, Vec3 l, Vec3 w, float f) {
        c.quad(Layer.GLOW, at.subtract(l).subtract(w), at.add(l).subtract(w), at.add(l).add(w), at.subtract(l).add(w), argb(0.92f * f, PAPER));
        Vec3 n = l.cross(w).normalize().scale(0.004);
        for (int k = -1; k <= 1; k++) {
            Vec3 m = at.add(l.scale(k * 0.45)).add(n);
            Vec3 ll = l.scale(0.12), ww = w.scale(k == 0 ? 0.65 : 0.4);
            c.quad(Layer.INK, m.subtract(ll).subtract(ww), m.add(ll).subtract(ww), m.add(ll).add(ww), m.subtract(ll).add(ww), argb(0.85f * f, SIGIL));
        }
        Vec3 e = at.subtract(l).add(n);
        c.quad(Layer.INK, e.subtract(w), e.add(l.scale(0.1)).subtract(w), e.add(l.scale(0.1)).add(w), e.add(w), argb(0.6f * f, PAPER_SHADE));
    }

    /** Bind: talismans wrapped round the bound body in three tilted bands, turning slowly, the seal glowing at each strip. */
    static void bind(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        Entity e = fx.follow();
        float hgt = e != null ? e.getBbHeight() : 1.8f, rad = (e != null ? e.getBbWidth() : 0.6f) * 0.5f + 0.18f;
        float wrap = Mth.clamp(c.age / 6f, 0, 1);
        for (int band = 0; band < 3; band++) {
            double y = hgt * (0.25 + band * 0.28);
            double tilt = (band - 1) * 0.18;
            int strips = 7;
            for (int i = 0; i < strips; i++) {
                double a = Math.PI * 2 * i / strips + c.age * 0.04 * (band == 1 ? -1 : 1);
                if (i / (double) strips > wrap) continue;
                Vec3 at = new Vec3(Math.cos(a) * rad, y + Math.sin(a) * tilt, Math.sin(a) * rad);
                Vec3 tan = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.13);
                Vec3 w = new Vec3(0, 0.09, 0);
                paperQuad(c, at, tan, w, f);
                c.billboard(Layer.HOT, at.scale(1.05), 0.06f, 0, argb(0.4f * f * (0.6f + 0.4f * Mth.sin(c.age * 0.5f + i)), CE_HOT));
            }
        }
        c.ring(Layer.GLOW, Vec3.ZERO, rad + 0.3f, 0.12f, 24, argb(0.35f * f * (1 - p), CE_MID), true);
    }

    /** Stomp: two shock rings running out over the ground, radial cracks and shards popping up behind the front. */
    static void shock(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        float R = c.size();
        float front = R * (1 - (1 - p) * (1 - p));
        c.ring(Layer.GLOW, Vec3.ZERO, front, 0.55f, 48, argb(0.5f * f * (1 - p), CE_MID), true);
        c.ring(Layer.HOT, Vec3.ZERO, front, 0.16f, 48, argb(0.6f * f * (1 - p), CE_HOT), true);
        c.ring(Layer.GLOW, Vec3.ZERO, front * 0.62f, 0.3f, 40, argb(0.3f * f * (1 - p), CE_LIGHT), true);
        Random r = rnd(fx, 3);
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12 + r.nextFloat() * 0.25;
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            double len = Math.min(front, R * (0.45 + r.nextFloat() * 0.5));
            Vec3 prev = c.onGround(dir.scale(0.4), 0.03f);
            int segs = 4;
            for (int s = 1; s <= segs; s++) {
                Vec3 q = dir.scale(0.4 + (len - 0.4) * s / segs).add(c.right().scale((r.nextFloat() - 0.5) * 0.25));
                Vec3 g = c.onGround(q, 0.03f);
                c.ribbon(Layer.INK, prev, g, 0.12f * (1 - s / (float) (segs + 1)), argb(0.7f * f, CE_DARK));
                c.ribbon(Layer.HOT, prev.add(0, 0.01, 0), g.add(0, 0.01, 0), 0.03f, argb(0.4f * f * (1 - p), CE_HOT));
                prev = g;
            }
            // a shard lifted where the front passed
            float lift = Mth.clamp((front - (float) len * 0.7f) / 1.5f, 0, 1);
            Vec3 sh = c.onGround(dir.scale(len * 0.7), 0).add(0, 0.6 * lift * (1 - p) + 0.05, 0);
            c.cube(Layer.INK, sh.add(-0.1, -0.1, -0.1), sh.add(0.1, 0.12, 0.1), argb(0.8f * f * lift, 0x3A3A40));
        }
    }

    /** Flash step: a tall slit of light that collapses to a line, motes pulled into it. */
    static void flash(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        float h = 2.1f * (1 - p * 0.5f), w = 0.5f * (1 - p);
        Vec3 bot = new Vec3(0, 0.05, 0), top = new Vec3(0, h, 0);
        c.ribbon(Layer.INK, bot, top, w * 1.6f, argb(0.5f * f, CE_DARK));
        c.ribbon(Layer.GLOW, bot, top, w, argb(0.55f * f, CE_MID));
        c.ribbon(Layer.HOT, bot.add(0, 0.2, 0), top.subtract(0, 0.2, 0), w * 0.25f + 0.02f, argb(0.7f * f, CE_HOT));
        Random r = rnd(fx, 4);
        for (int i = 0; i < 12; i++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextFloat() * 2, r.nextGaussian()).multiply(0.9, 1, 0.9);
            Vec3 at = new Vec3(d.x * (1 - p), d.y, d.z * (1 - p));
            c.billboard(Layer.HOT, at, 0.05f, 0, argb(0.6f * f, CE_HOT));
        }
    }

    // ================================================================ detention

    /** The doorway as its room shifts: a dark membrane across the opening, rippling along the way through. */
    static void shift(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade() * (1 - p);
        Vec3 n = c.fwd(), side = new Vec3(-n.z, 0, n.x);
        int nx = 6, ny = 8;
        for (int i = 0; i < nx; i++) {
            for (int j = 0; j < ny; j++) {
                double u0 = -1.5 + 3.0 * i / nx, u1 = -1.5 + 3.0 * (i + 1) / nx, v0 = -1.6 + 4.0 * j / ny, v1 = -1.6 + 4.0 * (j + 1) / ny;
                Vec3 a = pt(c, side, n, u0, v0, p), b = pt(c, side, n, u1, v0, p), d = pt(c, side, n, u1, v1, p), e = pt(c, side, n, u0, v1, p);
                float edge = (float) Math.max(Math.abs(u0 + u1) / 3.0, Math.abs(v0 + v1 + 0.8) / 4.0);
                c.quad(Layer.INK, a, b, d, e, argb(0.55f * f * (1 - edge * 0.5f), 0x0B0306));
                if (edge > 0.7f) c.quad(Layer.GLOW, a, b, d, e, argb(0.35f * f, CRIMSON));
            }
        }
    }

    private static Vec3 pt(FxCanvas c, Vec3 side, Vec3 n, double u, double v, float p) {
        double wave = Math.sin(u * 2.2 + c.age * 0.6) * Math.cos(v * 1.4 - c.age * 0.4) * 0.25 * (1 - p);
        return side.scale(u).add(0, v, 0).add(n.scale(wave));
    }

    // ================================================================ finger bearer

    /** Claw rake: four curved gashes sweeping across the front, black ichor edge over a crimson body and a sick yellow rim. */
    static void claw(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        int dirSign = c.style() == 0 ? 1 : -1;
        float sweep = Mth.clamp(p * 2.2f, 0, 1);
        for (int k = 0; k < 4; k++) {
            double y = -0.55 + k * 0.36;
            int seg = 10;
            Vec3 prev = null;
            for (int s = 0; s <= seg; s++) {
                float u = s / (float) seg;
                if (u > sweep) break;
                double a = (u - 0.5) * 2.2 * dirSign;
                Vec3 q = c.local(Math.sin(a) * c.size(), y + (u - 0.5) * 0.5 * dirSign, Math.cos(a) * c.size() * 0.55 - 0.5);
                if (prev != null) {
                    float wd = 0.16f * Mth.sin(u * Mth.PI);
                    float fa = f * (1 - Mth.clamp((sweep - u) * 2.5f, 0, 1) * p);
                    c.ribbon(Layer.INK, prev, q, wd * 1.5f, argb(0.75f * fa, ICHOR));
                    c.ribbon(Layer.GLOW, prev, q, wd, argb(0.7f * fa, CRIMSON));
                    c.ribbon(Layer.HOT, prev, q, wd * 0.3f, argb(0.45f * fa, SICK));
                }
                prev = q;
            }
        }
    }

    /** Landing slam: cracks run out over the ground, a ring of ichor splashes, dust and flung bone chips. */
    static void slam(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        float R = c.size();
        Random r = rnd(fx, 5);
        float front = R * Mth.sqrt(Mth.clamp(p * 2.5f, 0, 1));
        for (int i = 0; i < 16; i++) {
            double a = Math.PI * 2 * i / 16 + r.nextFloat() * 0.3;
            Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
            double len = front * (0.5 + r.nextFloat() * 0.5);
            Vec3 prev = c.onGround(Vec3.ZERO, 0.03f);
            for (int s = 1; s <= 5; s++) {
                Vec3 q = dir.scale(len * s / 5).add(new Vec3(-dir.z, 0, dir.x).scale((r.nextFloat() - 0.5) * 0.3));
                Vec3 g = c.onGround(q, 0.03f);
                c.ribbon(Layer.INK, prev, g, 0.16f * (1 - s / 6f), argb(0.85f * f, ICHOR));
                c.ribbon(Layer.GLOW, prev.add(0, 0.01, 0), g.add(0, 0.01, 0), 0.05f * (1 - s / 6f), argb(0.5f * f * (1 - p), CRIMSON));
                prev = g;
            }
        }
        c.ring(Layer.INK, Vec3.ZERO, front * 0.8f, 0.35f, 40, argb(0.45f * f * (1 - p), ICHOR), true);
        c.ring(Layer.GLOW, Vec3.ZERO, front, 0.25f, 40, argb(0.35f * f * (1 - p), CRIMSON), true);
        for (int i = 0; i < 14; i++) {
            double a = r.nextFloat() * Math.PI * 2;
            float sp = 1.2f + r.nextFloat() * 2f, tt = c.age / 20f;
            Vec3 at = c.onGround(new Vec3(Math.cos(a) * sp * tt, 0, Math.sin(a) * sp * tt), 0)
                    .add(0, Math.max(0, (2.5 + r.nextFloat()) * tt - 4.9 * tt * tt), 0);
            boolean bone = (i & 1) == 0;
            float s = bone ? 0.07f : 0.11f;
            c.cube(bone ? Layer.GLOW : Layer.INK, at.subtract(s, s, s), at.add(s, s, s), argb(0.9f * f, bone ? BONE : ICHOR));
        }
        for (int i = 0; i < 8; i++) {
            double a = Math.PI * 2 * i / 8 + r.nextFloat();
            Vec3 at = c.onGround(new Vec3(Math.cos(a) * front * 0.7, 0, Math.sin(a) * front * 0.7), 0.25f + p * 0.6f);
            c.billboard(Layer.GLOW, at, 0.35f + p * 0.5f, r.nextFloat() * 360, argb(0.28f * f * (1 - p), 0x5A4A44));
        }
    }

    /** Torn limb: gouts of black ichor thrown out and falling, a crimson mist at the wound. */
    static void ichor(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        Random r = rnd(fx, 6 + c.style());
        float tt = c.age / 20f;
        for (int i = 0; i < 18; i++) {
            Vec3 v = new Vec3(r.nextGaussian() * 1.4, 1.2 + r.nextFloat() * 2.2, r.nextGaussian() * 1.4).scale(c.size());
            Vec3 at = new Vec3(v.x * tt, v.y * tt - 4.9 * tt * tt, v.z * tt);
            double floor = c.groundDy(at);
            if (at.y < floor) at = new Vec3(at.x, floor + 0.02, at.z);
            float s = 0.06f + r.nextFloat() * 0.08f;
            Vec3 tail = at.subtract(new Vec3(v.x, v.y - 9.8 * tt, v.z).scale(0.035));
            c.ribbon(Layer.INK, tail, at, s * 0.5f, s * 2f, argb(0f, ICHOR), argb(0.9f * f, ICHOR));
            if ((i & 3) == 0) c.billboard(Layer.GLOW, at, s * 1.2f, 0, argb(0.5f * f, CRIMSON));
        }
        c.billboard(Layer.GLOW, Vec3.ZERO, 0.4f + p * 0.6f, c.age * 4, argb(0.35f * f * (1 - p), CRIMSON));
        c.billboard(Layer.INK, Vec3.ZERO, 0.25f + p * 0.3f, -c.age * 6, argb(0.45f * f * (1 - p), ICHOR));
    }

    /** Regrowth: sinew tendrils grow out of the stump, curl and knot into the new limb, pulsing. */
    static void regrow(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        Random r = rnd(fx, 7 + c.style());
        float grow = Mth.clamp(p * 1.6f, 0, 1);
        for (int k = 0; k < 7; k++) {
            Vec3 d = new Vec3(r.nextGaussian(), r.nextGaussian() * 0.6 - 0.4, r.nextGaussian()).normalize();
            Vec3 bend = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).scale(0.5);
            Vec3 prev = Vec3.ZERO;
            int seg = 8;
            for (int s = 1; s <= seg; s++) {
                float u = s / (float) seg;
                if (u > grow) break;
                Vec3 q = d.scale(u * 1.1).add(bend.scale(Mth.sin(u * Mth.PI))).add(0, Mth.sin(c.age * 0.4f + k + u * 4) * 0.05, 0);
                float w = 0.12f * (1 - u * 0.7f);
                c.ribbon(Layer.INK, prev, q, w * 1.4f, argb(0.7f * f, 0x3A0A14));
                c.ribbon(Layer.GLOW, prev, q, w, argb(0.8f * f, FLESH));
                prev = q;
            }
        }
        float pulse = 0.5f + 0.5f * Mth.sin(c.age * 0.8f);
        c.billboard(Layer.GLOW, Vec3.ZERO, 0.45f * grow, 0, argb(0.4f * f * pulse, CRIMSON));
    }

    /** Bile trail on a spat curse: a dripping streak behind it along its flight, gobs falling off. */
    static void bile(SpellFx fx, FxCanvas c) {
        float f = c.fade();
        Entity e = fx.follow();
        Vec3 v = e != null ? e.getDeltaMovement() : c.fwd().scale(0.5);
        if (v.lengthSqr() < 1e-4) v = new Vec3(0, -0.05, 0);
        Vec3 mid = new Vec3(0, e != null ? e.getBbHeight() * 0.5 : 0.8, 0);
        Vec3 prev = mid;
        for (int k = 1; k <= 7; k++) {
            Vec3 q = mid.subtract(v.scale(k * 0.9)).add(0, 0.02 * k * k, 0);
            float w = 0.5f * (1 - k / 8f) + 0.08f;
            c.ribbon(Layer.INK, prev, q, w * 1.25f, argb(0.55f * f * (1 - k / 8f), BILE_DARK));
            c.ribbon(Layer.GLOW, prev, q, w, argb(0.6f * f * (1 - k / 8f), BILE));
            prev = q;
        }
        Random r = rnd(fx, 8);
        for (int i = 0; i < 6; i++) {
            float tt = ((c.age + i * 3.3f) % 10f) / 10f;
            Vec3 at = mid.subtract(v.scale(r.nextFloat() * 3)).add(0, -tt * 1.6, 0);
            c.billboard(Layer.GLOW, at, 0.07f + 0.04f * r.nextFloat(), 0, argb(0.7f * f * (1 - tt), BILE));
        }
    }

    /** Spit burst at the chest mouth: a cone of bile spray, streaks and gobs, a sick glow at the lips. */
    static void spit(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        Random r = rnd(fx, 9);
        for (int i = 0; i < 16; i++) {
            Vec3 d = c.local(r.nextGaussian() * 0.35, r.nextGaussian() * 0.25 + 0.1, 1).normalize();
            float reach = (0.6f + r.nextFloat() * 1.6f) * Mth.sqrt(p);
            Vec3 a = d.scale(reach * 0.4), b = d.scale(reach).add(0, -p * p * 0.6, 0);
            c.ribbon(Layer.GLOW, a, b, 0.12f, 0.03f, argb(0.75f * f * (1 - p), BILE), argb(0.2f * f, BILE));
            c.billboard(Layer.INK, b, 0.07f, 0, argb(0.6f * f * (1 - p), BILE_DARK));
        }
        c.billboard(Layer.GLOW, Vec3.ZERO, 0.45f * (1 - p * 0.5f), c.age * 5, argb(0.5f * f, SICK));
    }

    /** The second mouth's first scream: three pressure rings at shin, chest and crown height, opening fast, and a ground ring. */
    static void scream(SpellFx fx, FxCanvas c) {
        float p = c.progress(), f = c.fade();
        float R = c.size() * (1 - (1 - p) * (1 - p));
        for (int k = 0; k < 3; k++) {
            float rk = R * (0.7f + 0.15f * k);
            Vec3 ctr = new Vec3(0, -1.1 + k * 1.0, 0);
            int seg = 36;
            for (int i = 0; i < seg; i++) {
                if (((i + k * 2) % 6) == 5) continue;
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 0.85) / seg;
                Vec3 A = ctr.add(Math.cos(a0) * rk, 0, Math.sin(a0) * rk), B = ctr.add(Math.cos(a1) * rk, 0, Math.sin(a1) * rk);
                c.ribbon(Layer.GLOW, A, B, 0.22f, argb(0.4f * f * (1 - p), k == 1 ? SICK : CRIMSON));
                c.ribbon(Layer.INK, A.scale(0.97), B.scale(0.97), 0.1f, argb(0.4f * f * (1 - p), ICHOR));
            }
        }
        c.ring(Layer.GLOW, new Vec3(0, -1.6, 0), R, 0.5f, 48, argb(0.35f * f * (1 - p), CRIMSON), true);
    }
}
