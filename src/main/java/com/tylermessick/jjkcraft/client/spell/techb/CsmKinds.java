package com.tylermessick.jjkcraft.client.spell.techb;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.client.techb.TechBClient;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.move.csm.SmFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;
import static com.tylermessick.jjkcraft.client.spell.techb.TbDraw.*;

/**
 * Cursed Spirit Manipulation shapes. Palette (technique JSON): ink #0E0A14, violet #4B2A63, lilac #B89BD9, curse green
 * #3FD18A. A curse in hand is a ball: a dark violet sphere with green veins turning in it, never a flat disc. Absorb
 * wrings the curse's mass down into that ball along a curve to the palm; Release opens a rising spiral the curse climbs
 * out of; Uzumaki pours every stored curse out of the palm into one vortex and drives it out as a spiral beam.
 */
public final class CsmKinds {
    private CsmKinds() {}

    static final int INK = 0x0E0A14, VIOLET = 0x4B2A63, LILAC = 0xB89BD9, GREEN = 0x3FD18A;

    public static void register() {
        SpellKinds.register(SmFx.ABSORB, CsmKinds::absorb);
        SpellKinds.register(SmFx.ORB, CsmKinds::orb);
        SpellKinds.register(SmFx.RELEASE, CsmKinds::release);
        SpellKinds.register(SmFx.BOUND, CsmKinds::bound);
        SpellKinds.register(SmFx.RECALL, CsmKinds::recall);
        SpellKinds.register(SmFx.CYCLE, CsmKinds::cycle);
        SpellKinds.register(SmFx.RAM, CsmKinds::ram);
        SpellKinds.register(SmFx.GATHER, CsmKinds::gather);
        SpellKinds.register(SmFx.BLAST, CsmKinds::blast);
    }

    static int tierColor(int tier) {
        return TechBClient.TIER[Mth.clamp(tier, 0, 4)];
    }

    /** A curse ball: ink shell, violet body with turning green veins, lilac limb. */
    static void ball(FxCanvas c, Vec3 at, float r, int vein, float a, float t, int seed) {
        if (r <= 0.01f || a <= 0.01f) return;
        globe(c, Layer.INK, at, r * 1.08f, g(INK, INK, 0.75f * a, 0.4f * a, 1.2f).noise(0.12f), t * 0.1f, seed);
        globe(c, Layer.GLOW, at, r, g(VIOLET, LILAC, 0.55f * a, 0.5f * a, 2.2f).bands(4, 3, 0.55f, 1.4f).noise(0.1f).axis(unit(seed), t * 0.05f), t, seed + 1);
        globe(c, Layer.HOT, at, r * 0.98f, g(vein, vein, 0.0f, 0.45f * a, 3f).bands(6, 4, 0.8f, -2.1f).axis(unit(seed + 3), t * 0.08f), t, seed + 2);
    }

    static Vec3 palm(Entity h, float partial, boolean fp) {
        Vec3 f = TbBody.fwd(TbBody.bodyYaw(h, partial));
        if (fp) return new Vec3(0, h.getEyeHeight() - 0.42, 0).add(TbBody.look(h, partial).scale(0.6)).add(TbBody.right(f).scale(0.18));
        return TbBody.at(f, -0.22, h.getBbHeight() * 0.68, 0.5);
    }

    // ---------------------------------------------------------------- Absorb

    /** The curse's mass wrung down: a column of churning lumps the size of the curse shrinks into a ball on a curve to the palm. */
    static void absorb(SpellFx fx, FxCanvas c) {
        Vec3 hand = fx.target();
        if (hand == null) return;
        float h = Math.max(0.5f, c.size()), w = Math.max(0.4f, c.len());
        int vein = tierColor(CurseGrades.tier(c.style()));
        float life = Math.max(2, fx.life() - 2);
        float k = smooth(c.age / life);
        Vec3 to = hand.subtract(c.world);
        Vec3 side = new Vec3(-to.z, 0, to.x);
        if (side.lengthSqr() > 1e-4) side = side.normalize();
        Vec3 path = to.scale(k).add(0, Math.sin(k * Math.PI) * 0.8 + h * 0.5 * (1 - k), 0).add(side.scale(Math.sin(k * Math.PI) * 0.6));
        float squeeze = 1 - k;
        int seed = fx.getId();
        // the lumps: a body-high stack collapsing into one
        for (int i = 0; i < 3; i++) {
            float yi = (i - 1) * h * 0.32f * squeeze;
            float r = Math.max(0.16f, w * (0.55f - i * 0.08f) * squeeze + 0.16f * k);
            ball(c, path.add(0, yi, 0), r, vein, c.fade(), c.age, seed + i * 5);
        }
        // tendrils trailing back to where it stood, spiralling in
        for (int j = 0; j < 6; j++) {
            Vec3[] pts = new Vec3[7];
            for (int i = 0; i < 7; i++) {
                float s = i / 6f;
                double ang = j * Math.PI / 3 + s * 2.5 + c.age * 0.3;
                float rad = w * 0.6f * (1 - s) * squeeze + 0.05f;
                pts[i] = path.lerp(new Vec3(0, h * (0.2 + 0.12 * j), 0), s * squeeze).add(Math.cos(ang) * rad, 0, Math.sin(ang) * rad);
            }
            line(c, Layer.GLOW, pts, 0.09f, 0.0f, VIOLET, vein, 0.6f * c.fade(), 0f);
        }
    }

    /** The ball in the palm, lifted to the mouth and swallowed. */
    static void orb(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        boolean fp = TbBody.ownFirstPerson(h);
        float life = Math.max(1, fx.life());
        float k = smooth((c.age - 2) / (life - 8));
        Vec3 p = palm(h, c.partial, fp);
        Vec3 mouth = fp ? new Vec3(0, h.getEyeHeight() - 0.3, 0).add(TbBody.look(h, c.partial).scale(0.35))
                : new Vec3(0, h.getEyeHeight() - 0.15, 0).add(TbBody.fwd(TbBody.headYaw(h, c.partial)).scale(0.25));
        Vec3 at = p.lerp(mouth, k);
        float r = 0.2f * (1 - smooth((k - 0.75f) / 0.25f));
        ball(c, at, r * (fp ? 0.6f : 1f), tierColor(CurseGrades.tier(c.style())), c.fade(), c.age, fx.getId());
    }

    // ---------------------------------------------------------------- Release and the bond

    /** A rising spiral the curse climbs out of, over a cracked, green-lit patch of ground. */
    static void release(SpellFx fx, FxCanvas c) {
        float h = Math.max(0.8f, c.size()), w = Math.max(0.5f, c.len());
        float t = c.age;
        float fade = c.fade();
        float rise = easeOut(t / 10f);
        int vein = tierColor(CurseGrades.tier(c.style()));
        // the cracked ground: jagged lines out from the centre, lit green
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI / 4 + hash(fx.getId(), i) * 0.4;
            Vec3[] pts = new Vec3[5];
            for (int j = 0; j < 5; j++) {
                float k = j / 4f * easeOut(t / 5f);
                double aj = ang + (hash(fx.getId() * 3 + i, j) - 0.5) * 0.5;
                pts[j] = c.onGround(new Vec3(Math.cos(aj) * w * 1.6 * k, 0, Math.sin(aj) * w * 1.6 * k), 0.04f);
            }
            line(c, Layer.HOT, pts, 0.1f, 0.02f, vein, LILAC, fade * 0.6f, fade * 0.2f);
        }
        // four arms spiralling up the curse's height
        for (int arm = 0; arm < 4; arm++) {
            Vec3[] pts = new Vec3[12];
            for (int i = 0; i < 12; i++) {
                float s = i / 11f;
                double ang = arm * Math.PI / 2 + s * Math.PI * 2.2 - t * 0.35;
                float rad = w * (0.95f - 0.4f * s);
                pts[i] = new Vec3(Math.cos(ang) * rad, s * h * 1.1f * rise, Math.sin(ang) * rad);
            }
            line(c, Layer.GLOW, pts, 0.16f, 0.03f, VIOLET, LILAC, fade * 0.55f, fade * 0.1f);
            line(c, Layer.HOT, pts, 0.04f, 0.01f, arm % 2 == 0 ? vein : LILAC, LILAC, fade * 0.5f, 0f);
        }
        globe(c, Layer.INK, new Vec3(0, 0.1, 0), w * 0.9f * (1 - smooth((t - 10) / 10f)), g(INK, VIOLET, 0.6f * fade, 0.1f, 1.4f).noise(0.2f), t * 0.1f, fx.getId());
    }

    /** A released curse is bound: two small wisps circle its neck, one violet, one curse green, and a faint stain under it. */
    static void bound(SpellFx fx, FxCanvas c) {
        float w = Math.max(0.4f, c.size()), h = Math.max(0.5f, c.len());
        float t = c.age;
        float a = c.fade() * Mth.clamp(t / 10f, 0, 1);
        for (int s = 0; s < 2; s++) {
            double ang = t * 0.12 + s * Math.PI;
            Vec3 p = new Vec3(Math.cos(ang) * w * 0.7, h * 0.82 + Math.sin(t * 0.2 + s) * 0.06, Math.sin(ang) * w * 0.7);
            Vec3 q = new Vec3(Math.cos(ang - 0.6) * w * 0.7, h * 0.82, Math.sin(ang - 0.6) * w * 0.7);
            c.ribbon(Layer.HOT, q, p, 0.0f, 0.08f, argb(0f, s == 0 ? LILAC : GREEN), argb(a * 0.7f, s == 0 ? LILAC : GREEN));
            globe(c, Layer.GLOW, p, 0.06f, g(s == 0 ? LILAC : GREEN, VIOLET, 0.6f * a, 0.2f * a, 1.5f), t, fx.getId() + s);
        }
        Vec3 stain = c.onGround(Vec3.ZERO, 0.03f);
        globe(c, Layer.INK, stain, w * 0.7f, g(INK, VIOLET, 0.0f, 0.18f * a, 1.2f).grid(3, 12), t * 0.05f, fx.getId() + 9);
    }

    /** A curse going home: its mass unravels into a stream that runs off toward its master. */
    static void recall(SpellFx fx, FxCanvas c) {
        float h = Math.max(0.5f, c.size()), w = Math.max(0.4f, c.len());
        Vec3 to = fx.target() == null ? new Vec3(0, h, 0) : fx.target().subtract(c.world);
        float k = smooth(c.age / Math.max(1, fx.life() - 2));
        for (int i = 0; i < 3; i++) {
            float r = w * (0.5f - i * 0.08f) * (1 - k);
            ball(c, new Vec3(0, h * (0.25 + 0.3 * i) * (1 - k * 0.5), 0), r, GREEN, c.fade(), c.age, fx.getId() + i);
        }
        Vec3[] pts = new Vec3[9];
        for (int i = 0; i < 9; i++) {
            float s = i / 8f * k;
            pts[i] = new Vec3(0, h * 0.5, 0).lerp(to, s).add(0, Math.sin(s * Math.PI) * 1.2, 0);
        }
        line(c, Layer.GLOW, pts, 0.14f, 0.04f, VIOLET, LILAC, 0.6f * c.fade(), 0.2f * c.fade());
    }

    /** Roster cycle: the selected curse's ball rolls over in the palm. */
    static void cycle(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        boolean fp = TbBody.ownFirstPerson(h);
        Vec3 p = palm(h, c.partial, fp).add(0, 0.05 * Mth.sin(c.age * 0.5f), 0);
        float r = (fp ? 0.09f : 0.14f) * easeOut(c.age / 3f);
        ball(c, p, r, tierColor(CurseGrades.tier(c.style())), c.fade(), c.age * 3, fx.getId());
    }

    // ---------------------------------------------------------------- Prism Serpent

    /** The ram: stacked bow shocks ahead of the serpent's head and wake streamers off its flanks. */
    static void ram(SpellFx fx, FxCanvas c) {
        Entity s = TbBody.host(c);
        if (s == null) return;
        Vec3 d = fx.aimDir();
        float w = Math.max(1f, c.size());
        float t = c.age;
        float in = Mth.clamp(t / 4f, 0, 1);
        Vec3 head = new Vec3(0, s.getBbHeight() * 0.5, 0).add(d.scale(s.getBbWidth() * 0.6 + 0.4));
        for (int i = 0; i < 3; i++) {
            float pulse = (t * 0.25f + i / 3f) % 1f;
            SpeechKinds.front(c, head.subtract(d.scale(w * (0.9 + pulse * 0.4))), d, w * (0.8f + 0.5f * pulse), 1.0f, 0.8f, in * 0.6f * (1 - pulse), VIOLET, LILAC);
        }
        Vec3[] fr = SpeechKinds.frame(d);
        for (int i = 0; i < 4; i++) {
            Vec3 off = fr[0].scale((i < 2 ? -1 : 1) * w * 0.55).add(fr[1].scale((i % 2 == 0 ? 0.3 : -0.2) * w));
            Vec3[] pts = new Vec3[7];
            for (int j = 0; j < 7; j++) {
                float k = j / 6f;
                pts[j] = head.add(off.scale(0.6 + 0.4 * k)).subtract(d.scale(k * 4.5)).add(0, Mth.sin(t * 0.6f + j + i) * 0.08, 0);
            }
            line(c, Layer.GLOW, pts, 0.18f, 0.0f, i % 2 == 0 ? GREEN : LILAC, VIOLET, in * 0.6f, 0f);
        }
    }

    // ---------------------------------------------------------------- Uzumaki

    static int tierOf(int packed, int i) {
        return (packed >> (3 * i)) & 7;
    }

    /** Every stored curse pours out of the raised palm in its own stream and winds into one vortex ahead of the caster. */
    static void gather(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        boolean fp = TbBody.ownFirstPerson(h);
        float t = c.age;
        int n = Mth.clamp(Math.round(c.len()), 1, 8);
        float life = Math.max(1, fx.life() - 6);
        float g = smooth(t / life);
        Vec3 look = TbBody.look(h, c.partial);
        Vec3 palm = fp ? new Vec3(0, h.getEyeHeight() - 0.3, 0).add(look.scale(0.6)) : new Vec3(0, h.getEyeHeight() - 0.2, 0).add(look.scale(0.5));
        Vec3 core = palm.add(look.scale(fp ? 1.6 : 1.1));
        Vec3[] fr = SpeechKinds.frame(look);
        float R = 0.35f + 0.9f * g * (0.6f + 0.05f * n);
        float spin = t * (0.2f + 0.35f * g);
        // the streams: each curse leaves the palm and spirals in to the core
        for (int i = 0; i < n; i++) {
            int col = tierColor(tierOf(fx.style(), i));
            float start = i * life / (n + 2f) * 0.6f;
            float k = Mth.clamp((t - start) / 10f, 0, 1);
            if (k <= 0) continue;
            Vec3[] pts = new Vec3[10];
            for (int j = 0; j < 10; j++) {
                float s = j / 9f * k;
                double ang = i * Math.PI * 2 / n + s * Math.PI * 2.5 + spin;
                float rad = R * 1.3f * (1 - s) + 0.05f;
                pts[j] = palm.lerp(core, s).add(fr[0].scale(Math.cos(ang) * rad * s * 2)).add(fr[1].scale(Math.sin(ang) * rad * s * 2));
            }
            line(c, Layer.GLOW, pts, 0.16f, 0.06f, VIOLET, col, 0.55f, 0.75f);
            line(c, Layer.HOT, pts, 0.04f, 0.03f, col, LILAC, 0.4f, 0.6f);
        }
        // the vortex: spiral arms in the plane facing the aim, a core ball, all turning faster as it fills
        for (int arm = 0; arm < 4; arm++) {
            Vec3[] pts = new Vec3[14];
            for (int j = 0; j < 14; j++) {
                float s = j / 13f;
                double ang = arm * Math.PI / 2 + s * Math.PI * 1.6 + spin * 1.5;
                pts[j] = core.add(fr[0].scale(Math.cos(ang) * R * s)).add(fr[1].scale(Math.sin(ang) * R * s)).add(look.scale(-0.1 * s));
            }
            line(c, Layer.GLOW, pts, 0.05f, 0.22f * g + 0.04f, LILAC, VIOLET, 0.7f * g, 0.25f * g);
            line(c, Layer.HOT, pts, 0.03f, 0.06f, GREEN, LILAC, 0.5f * g, 0f);
        }
        ball(c, core, (0.15f + 0.35f * g) * (fp ? 0.7f : 1f), GREEN, Mth.clamp(t / 4f, 0, 1), t * 2, fx.getId());
    }

    /** The blast: a spiral beam driven straight out, a dark core wrapped in three turning helices, a burst at its end. */
    static void blast(SpellFx fx, FxCanvas c) {
        Vec3 d = fx.aimDir();
        float len = Math.max(2f, c.len()), r = Math.max(0.8f, c.size());
        float t = c.age;
        float reach = len * easeOut3(t / 4f);
        float a = 1 - smooth((t - 8) / 10f);
        Vec3[] fr = SpeechKinds.frame(d);
        Vec3 end = d.scale(reach);
        // the core: dark violet body, lilac limb, a hot green heart line
        c.ribbon(Layer.INK, FxCanvas.ORIGIN, end, r * 1.1f, r * 0.8f, argb(a * 0.6f, INK), argb(a * 0.4f, INK));
        c.ribbon(Layer.GLOW, FxCanvas.ORIGIN, end, r * 0.9f, r * 0.7f, argb(a * 0.45f, VIOLET), argb(a * 0.35f, VIOLET));
        c.ribbon(Layer.HOT, FxCanvas.ORIGIN, end, r * 0.22f, r * 0.12f, argb(a * 0.7f, LILAC), argb(a * 0.5f, GREEN));
        // three helices round it, widening as they run
        for (int hx = 0; hx < 3; hx++) {
            int steps = Math.max(8, (int) (reach * 2.5f));
            Vec3[] pts = new Vec3[steps + 1];
            for (int i = 0; i <= steps; i++) {
                float s = i / (float) steps;
                double ang = hx * Math.PI * 2 / 3 + s * reach * 0.9 - t * 0.8;
                float rad = r * (0.55f + 0.35f * s) * (1 + 0.15f * smooth((t - 4) / 8f));
                pts[i] = d.scale(s * reach).add(fr[0].scale(Math.cos(ang) * rad)).add(fr[1].scale(Math.sin(ang) * rad));
            }
            line(c, Layer.GLOW, pts, 0.24f, 0.18f, hx == 0 ? GREEN : LILAC, VIOLET, a * 0.65f, a * 0.4f);
            line(c, Layer.HOT, pts, 0.06f, 0.04f, hx == 0 ? GREEN : LILAC, LILAC, a * 0.6f, a * 0.3f);
        }
        // the muzzle spiral and the burst at the far end
        ball(c, FxCanvas.ORIGIN, r * 0.55f * (1 - smooth((t - 3) / 8f)), GREEN, a, t * 2, fx.getId());
        if (reach > len * 0.95f) {
            float bk = smooth((t - 4) / 6f);
            globe(c, Layer.GLOW, end, r * (0.8f + 1.4f * bk), g(VIOLET, LILAC, 0.2f * a, 0.5f * a * (1 - bk), 2f).noise(0.25f), t * 0.2f, fx.getId() + 5);
            globe(c, Layer.INK, end, r * (0.6f + 1.0f * bk), g(INK, VIOLET, 0.4f * a * (1 - bk), 0.1f, 1.4f).noise(0.3f), t * 0.1f, fx.getId() + 6);
        }
    }
}
