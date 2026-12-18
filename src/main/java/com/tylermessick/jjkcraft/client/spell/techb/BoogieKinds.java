package com.tylermessick.jjkcraft.client.spell.techb;

import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.boogie.BwFx;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;
import static com.tylermessick.jjkcraft.client.spell.techb.TbDraw.*;

/**
 * Boogie Woogie shapes. Palette (technique JSON): ink #1B1B24, clap blue #3FB0D8, pale #D6F4FF, gold #FFC24A.
 * The clap is a pair of pressure fans bursting sideways out of the meeting palms with a gold flash between them; a swap
 * pulls each body's after-image into a twisting thread at the spot it left, joined to the other end by a short arc.
 */
public final class BoogieKinds {
    private BoogieKinds() {}

    static final int INK = 0x1B1B24, BLUE = 0x3FB0D8, PALE = 0xD6F4FF, GOLD = 0xFFC24A;

    public static void register() {
        SpellKinds.register(BwFx.CLAP, BoogieKinds::clap);
        SpellKinds.register(BwFx.SWAP, BoogieKinds::swap);
        SpellKinds.register(BwFx.TAG, BoogieKinds::tag);
        SpellKinds.register(BwFx.PEBBLE, BoogieKinds::pebble);
        SpellKinds.register(BwFx.PUNCH, BoogieKinds::punch);
    }

    /** The clap: palms converge (style 0: they meet on tick 3; style 1: at once), then the pressure fans and the flash. */
    static void clap(SpellFx fx, FxCanvas c) {
        Entity h = TbBody.host(c);
        if (h == null) return;
        float meet = c.style() == 1 ? 0 : 3;
        float t = c.age - meet;
        float yaw = TbBody.bodyYaw(h, c.partial);
        Vec3 f = TbBody.fwd(yaw), r = TbBody.right(f);
        boolean fp = TbBody.ownFirstPerson(h);
        Vec3 hands = TbBody.at(f, 0, h.getBbHeight() * 0.7, 0.42);
        if (fp) hands = new Vec3(0, h.getEyeHeight() - 0.35, 0).add(TbBody.look(h, c.partial).scale(0.55));
        if (t < 0) {
            // palms closing in: two small blue glows sliding together
            float k = smooth((c.age) / meet);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 p = hands.add(r.scale(s * 0.28 * (1 - k)));
                globe(c, Layer.GLOW, p, 0.06f, g(PALE, BLUE, 0.5f * k, 0.2f * k, 1.5f), c.age, fx.getId() + s);
            }
            return;
        }
        float k = easeOut3(t / 4f);
        float a = 1 - smooth((t - 1) / 5f);
        if (a <= 0) return;
        float scale = fp ? 0.45f : 1f;
        // the flash where the palms meet: a small hot core, gold-rimmed
        globe(c, Layer.HOT, hands, (0.08f + 0.14f * k) * scale, g(PALE, GOLD, 0.8f * a, 0.25f * a, 1.6f), t, fx.getId());
        if (!fp) glint(c, hands, 0.55f * a, 0.06f, PALE, a * 0.8f, 0);
        // pressure fans: five strokes each side, curved slightly back, bursting outward
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 5; i++) {
                float ang = (i - 2) * 0.32f;
                Vec3 out = r.scale(s * Math.cos(ang)).add(0, Math.sin(ang), 0).add(f.scale(-0.15));
                Vec3 p0 = hands.add(out.scale((0.08 + 0.35 * k) * scale));
                Vec3 p1 = hands.add(out.scale((0.25 + 0.9 * k) * scale));
                c.ribbon(Layer.HOT, p0, p1, 0.06f * scale, 0.0f, argb(a * 0.75f, i == 2 ? GOLD : PALE), argb(0f, BLUE));
            }
            // a curved shell on each side: the air thrown off the clap
            Vec3 o = hands.add(r.scale(s * (0.15 + 0.55 * k) * scale));
            Vec3[] arc = new Vec3[7];
            for (int j = 0; j < 7; j++) {
                double th = (j / 6.0 - 0.5) * 1.6;
                arc[j] = o.add(0, Math.sin(th) * 0.45 * scale * (0.6 + 0.4 * k), 0).add(f.scale(Math.cos(th) * 0.12 * scale - 0.1 * scale))
                        .add(r.scale(s * (Math.cos(th) - 1) * -0.12 * scale));
            }
            line(c, Layer.GLOW, arc, 0.08f * scale, 0.08f * scale, BLUE, BLUE, a * 0.5f, a * 0.5f);
        }
    }

    /** One end of a swap: the after-image of what stood here pulled into a twisting thread, an arc toward the other end. */
    static void swap(SpellFx fx, FxCanvas c) {
        float h = Math.max(0.3f, c.size()), w = Math.max(0.2f, c.len());
        float t = c.age;
        float fade = c.fade();
        float k = easeOut3(t / 4f);
        float a = fade * (1 - smooth((t - 3) / 9f));
        // the after-image: vertical strands outlining the body, drawn in to the axis
        int strands = 8;
        for (int i = 0; i < strands; i++) {
            double ang = i * Math.PI * 2 / strands;
            float rad = w * 0.6f * (1 - k);
            Vec3 b0 = new Vec3(Math.cos(ang) * rad, h * 0.05, Math.sin(ang) * rad);
            Vec3 b1 = new Vec3(Math.cos(ang + 0.6 * k) * rad * 0.9, h * (0.95 - 0.2 * k), Math.sin(ang + 0.6 * k) * rad * 0.9);
            c.ribbon(Layer.GLOW, b0, b1, 0.07f, 0.03f, argb(a * 0.5f, BLUE), argb(a * 0.3f, PALE));
        }
        // the twisting thread: a double helix up the body's height, spinning fast as it closes
        for (int s = 0; s < 2; s++) {
            Vec3[] pts = new Vec3[12];
            for (int i = 0; i < 12; i++) {
                float y = i / 11f;
                double ang = y * Math.PI * 3 + s * Math.PI + t * 1.2;
                float rad = w * 0.55f * (1 - 0.7f * k) * (0.6f + 0.4f * Mth.sin(y * Mth.PI));
                pts[i] = new Vec3(Math.cos(ang) * rad, y * h, Math.sin(ang) * rad);
            }
            line(c, Layer.HOT, pts, 0.05f, 0.05f, s == 0 ? PALE : GOLD, BLUE, a * 0.8f, a * 0.5f);
        }
        // a pale core line that snaps at the end
        c.ribbon(Layer.HOT, new Vec3(0, 0, 0), new Vec3(0, h, 0), 0.04f * (1 - k) + 0.01f, argb(a * 0.7f, PALE));
        // footprints: two soft glows on the ground where it stood
        Vec3 fl = c.onGround(new Vec3(-w * 0.2, 0, 0), 0.03f), fr = c.onGround(new Vec3(w * 0.2, 0, 0), 0.03f);
        c.billboard(Layer.GLOW, fl, 0.12f, 0, argb(a * 0.4f, BLUE));
        c.billboard(Layer.GLOW, fr, 0.12f, 0, argb(a * 0.4f, BLUE));
        // half of the arc to the other end (the other end draws its half)
        Vec3 other = fx.target();
        if (other != null && t < 6) {
            Vec3 to = other.subtract(c.world);
            double dist = to.length();
            float ak = (1 - t / 6f) * fade;
            Vec3[] arc = new Vec3[8];
            for (int i = 0; i < 8; i++) {
                float s = i / 7f * 0.5f;
                arc[i] = to.scale(s).add(0, h * 0.6 + Math.sin(s * Math.PI) * Math.min(4, dist * 0.18), 0);
            }
            line(c, Layer.HOT, arc, 0.08f, 0.02f, GOLD, PALE, ak * 0.7f, ak * 0.2f);
        }
    }

    /** A tagged body: gold chevrons over its head (two for the newest tag, one for the older). */
    static void tag(SpellFx fx, FxCanvas c) {
        float h = Math.max(0.3f, c.len());
        float t = c.age;
        float a = c.fade() * Mth.clamp(t / 6f, 0, 1) * (c.style() == 1 ? 0.85f : 0.5f);
        if (c.cam.length() > 48) return;
        float bob = Mth.sin(t * 0.15f) * 0.05f;
        Vec3 top = new Vec3(0, h + 0.35 + bob, 0);
        Vec3[] v = view(c, top);
        int n = c.style() == 1 ? 2 : 1;
        float sz = Mth.clamp((float) c.cam.length() / 14f, 0.18f, 0.5f);
        for (int i = 0; i < n; i++) {
            Vec3 o = top.add(0, i * sz * 0.55, 0);
            Vec3 l = o.add(v[0].scale(sz * 0.6)).add(0, sz * 0.4, 0), rr = o.subtract(v[0].scale(sz * 0.6)).add(0, sz * 0.4, 0);
            c.ribbon(Layer.HOT, l, o, 0.06f * sz / 0.3f, argb(a, GOLD));
            c.ribbon(Layer.HOT, o, rr, 0.06f * sz / 0.3f, argb(a, GOLD));
        }
    }

    /** Brother Rush's pebble: a small stone with a blue sheen thrown on an arc, resting where it lands. */
    static void pebble(SpellFx fx, FxCanvas c) {
        Vec3 end = fx.target();
        if (end == null) return;
        Vec3 to = end.subtract(c.world);
        float life = Math.max(1, fx.life());
        float k = Mth.clamp(c.age / Math.max(1, life - 1), 0, 1);
        Vec3 p = to.scale(k).add(0, Math.sin(k * Math.PI) * 0.6, 0);
        float s = 0.09f;
        c.cube(Layer.INK, p.subtract(s, s, s), p.add(s, s, s), argb(0.9f, 0x3A3A44));
        globe(c, Layer.GLOW, p, 0.16f, g(PALE, BLUE, 0.45f, 0.1f, 1.5f), c.age, fx.getId());
        Vec3 prev = to.scale(Math.max(0, k - 0.25f)).add(0, Math.sin(Math.max(0, k - 0.25f) * Math.PI) * 0.6, 0);
        c.ribbon(Layer.HOT, prev, p, 0.0f, 0.06f, argb(0f, BLUE), argb(0.6f, PALE));
    }

    /** A reinforced punch landing: an impact cap on the struck side, pressure lines out of the far side, gold flash. */
    static void punch(SpellFx fx, FxCanvas c) {
        Vec3 d = fx.aimDir();
        float s = Math.max(0.6f, c.size());
        boolean big = c.style() == 1;
        float t = c.age;
        float k = easeOut3(t / 3f);
        float a = 1 - smooth((t - 2) / (big ? 9f : 6f));
        globe(c, Layer.HOT, FxCanvas.ORIGIN, (0.12f + 0.25f * k) * s, g(PALE, GOLD, 0.75f * a, 0.2f * a, 1.6f), t, fx.getId());
        SpeechKinds.front(c, d.scale(-0.6f * s), d, 0.7f * s * (0.8f + 0.6f * k), 0.9f, 0.9f, a * 0.7f, BLUE, PALE);
        Vec3[] fr = SpeechKinds.frame(d);
        int n = big ? 10 : 6;
        for (int i = 0; i < n; i++) {
            double ang = i * Math.PI * 2 / n;
            Vec3 off = fr[0].scale(Math.cos(ang) * 0.35 * s).add(fr[1].scale(Math.sin(ang) * 0.35 * s));
            Vec3 p0 = off.add(d.scale(0.3 * s + 0.5 * k * s)), p1 = off.scale(1.4).add(d.scale((0.8 + 1.6 * k) * s));
            c.ribbon(Layer.HOT, p0, p1, 0.07f, 0.0f, argb(a * 0.7f, i % 2 == 0 ? GOLD : PALE), argb(0f, BLUE));
        }
    }
}
