package com.tylermessick.jjkcraft.client.counters;

import com.tylermessick.jjkcraft.client.counters.Draw3.L;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static com.tylermessick.jjkcraft.client.counters.CounterFx.*;

/** The counters' one-shot SpellFx shapes (spawned by the server), drawn by {@link CounterFx}. */
final class CounterShapes {
    private CounterShapes() {}

    static void draw(Minecraft mc, SpellFx fx, float partial, float time, Camera cam) {
        float age = fx.tickCount + partial;
        int life = fx.life();
        if (life > 0 && age > life) return;
        // shapes riding your own body stay out of your own first-person view (they would fill it)
        boolean onSelf = fx.followId() >= 0 && mc.player != null && fx.followId() == mc.player.getId() && !cam.isDetached()
                && mc.getCameraEntity() == mc.player;
        if (onSelf && !fx.kind().equals("rct_output")) return;
        switch (fx.kind()) {
            case "sd_react" -> sdReact(mc, fx, partial, age, life);
            case "amp_null" -> ampNull(fx, partial, age, life);
            case "rct_cleanse" -> cleanse(fx, partial, age, life);
            case "rct_reset" -> reset(fx, partial, age, life, time);
            case "rct_lock" -> lock(fx, partial, age, life, time);
            case "rct_output" -> output(fx, partial, time);
            default -> {}
        }
    }

    // ---------------------------------------------------------------- Simple Domain reflex

    /**
     * Something entered the field and was answered: the edge flares along an arc toward it with a sheet of light
     * standing up there, and the reflex draw cuts across at waist height from the user to the edge (style 0 deflect,
     * 1 cut a technique projectile, 2 counter-strike a melee attacker: the widest cut).
     */
    static void sdReact(Minecraft mc, SpellFx fx, float partial, float age, int life) {
        Vec3 at = fx.getPosition(partial);
        Vec3 feet = fx.target() != null ? fx.target() : at;
        Entity owner = fx.ownerId() >= 0 ? mc.level.getEntity(fx.ownerId()) : null;
        if (owner != null) feet = owner.getPosition(partial);
        float R = radius(mc);
        double dir = Math.atan2(at.z - feet.z, at.x - feet.x);
        float t = age / Math.max(1, life);
        float fade = 1 - Draw3.smooth((t - 0.25f) / 0.75f);
        int style = fx.style();
        double span = Math.toRadians(style == 2 ? 55 : 40);
        int segs = 16;
        // flare along the edge
        for (int s = 0; s < segs; s++) {
            double a0 = dir - span + 2 * span * s / segs, a1 = dir - span + 2 * span * (s + 1) / segs;
            float k0 = 1 - (float) Math.abs(s - segs / 2f) / (segs / 2f), k1 = 1 - (float) Math.abs(s + 1 - segs / 2f) / (segs / 2f);
            Vec3 e0 = onGround(mc.level, feet, feet.y, a0, R, 0.0f), e1 = onGround(mc.level, feet, feet.y, a1, R, 0.0f);
            Vec3 i0 = onGround(mc.level, feet, feet.y, a0, R - 0.3f, 0.0f), i1 = onGround(mc.level, feet, feet.y, a1, R - 0.3f, 0.0f);
            Draw3.quad(L.HOT, i0, i1, e1, e0, Draw3.argb(0, SD_LIGHT), Draw3.argb(0, SD_LIGHT),
                    Draw3.argb(0.75f * k1 * fade, SD_LIGHT), Draw3.argb(0.75f * k0 * fade, SD_LIGHT));
            float h0 = (0.6f + 0.9f * k0) * (0.4f + 0.6f * Draw3.ease(t * 3)), h1 = (0.6f + 0.9f * k1) * (0.4f + 0.6f * Draw3.ease(t * 3));
            Draw3.quad(L.GLOW, e0, e1, e1.add(0, h1, 0), e0.add(0, h0, 0), Draw3.argb(0.5f * k0 * fade, SD_MID), Draw3.argb(0.5f * k1 * fade, SD_MID),
                    Draw3.argb(0, SD_MID), Draw3.argb(0, SD_MID));
            Draw3.quad(L.HOT, e0, e1, e1.add(0, h1 * 0.6f, 0), e0.add(0, h0 * 0.6f, 0), Draw3.argb(0.45f * k0 * fade, SD_LIGHT),
                    Draw3.argb(0.45f * k1 * fade, SD_LIGHT), Draw3.argb(0, SD_LIGHT), Draw3.argb(0, SD_LIGHT));
        }
        // the reflex draw: a crescent cut at waist height, swept across the direction in the first ticks
        float cutT = Mth.clamp(age / 4f, 0f, 1f);
        float cutFade = 1 - Draw3.smooth((age - 3f) / 7f);
        if (cutFade > 0) {
            double cspan = Math.toRadians(style == 2 ? 75 : 55);
            double from = dir - cspan, to = dir - cspan + 2 * cspan * Draw3.ease(cutT);
            float cr = R * 0.82f;
            double y = feet.y + (style == 2 ? 1.0 : 0.85);
            int n = 18;
            for (int s = 0; s < n; s++) {
                double a0 = from + (to - from) * s / n, a1 = from + (to - from) * (s + 1) / n;
                float k0 = (float) s / n, k1 = (float) (s + 1) / n;
                Vec3 p0 = new Vec3(feet.x + Math.cos(a0) * cr, y + 0.12 * Math.sin(a0 - dir), feet.z + Math.sin(a0) * cr);
                Vec3 p1 = new Vec3(feet.x + Math.cos(a1) * cr, y + 0.12 * Math.sin(a1 - dir), feet.z + Math.sin(a1) * cr);
                // thick toward the head of the cut, tapering behind it
                float w0 = 0.02f + 0.1f * k0 * k0, w1 = 0.02f + 0.1f * k1 * k1;
                Draw3.ribbon(L.GLOW, p0, p1, w0 * 2.6f, w1 * 2.6f, Draw3.argb(0.35f * k0 * cutFade, SD_MID), Draw3.argb(0.35f * k1 * cutFade, SD_MID));
                Draw3.ribbon(L.HOT, p0, p1, w0, w1, Draw3.argb(0.8f * k0 * cutFade, SD_LIGHT), Draw3.argb(0.8f * k1 * cutFade, SD_LIGHT));
            }
        }
        // a few short splinters struck off the edge, outward and up, gone within half the life
        int shards = style == 1 ? 5 : 7;
        float sf = 1 - Draw3.smooth(t / 0.5f);
        if (sf > 0) {
            for (int i = 0; i < shards; i++) {
                double a = dir + (i - (shards - 1) / 2.0) * 0.2;
                double up = 0.2 + 0.5 * ((i * 37) % 10) / 10.0;
                Vec3 o = new Vec3(Math.cos(a), up, Math.sin(a)).normalize();
                float d = 0.08f + 0.55f * Draw3.ease(t * 2f);
                Vec3 p = at.add(o.scale(d)), q = at.add(o.scale(Math.max(0, d - 0.18f)));
                Draw3.ribbon(L.HOT, q, p, 0.006f, 0.022f, Draw3.argb(0, SD_LIGHT), Draw3.argb(0.7f * sf, SD_LIGHT));
            }
        }
    }

    // ---------------------------------------------------------------- Amplification nullifying

    /**
     * A technique touched an amplified body and came apart: the film ripples out from the contact point in rings
     * over that side of the body, dark flakes of the nullified energy peel off and dissolve.
     */
    static void ampNull(SpellFx fx, float partial, float age, int life) {
        Entity body = fx.follow();
        if (!(body instanceof Player pl)) return;
        CounterFx.Body b = new CounterFx.Body(pl, partial, Draw3.cam);
        float t = age / Math.max(1, life);
        float fade = 1 - Draw3.smooth((t - 0.2f) / 0.8f);
        float hy = fx.style() / 100f;
        Vec3 d = fx.aimDir();
        Vec3 dirH = new Vec3(d.x, 0, d.z).normalize();
        // the contact on the silhouette, on the side the effect came from as the camera sees it
        float sideSign = (float) Math.signum(dirH.dot(b.side));
        if (sideSign == 0) sideSign = 1;
        float facing = (float) dirH.dot(b.toCam);
        float x = sideSign * b.halfW(hy) * (float) Math.sqrt(Math.max(0, 1 - facing * facing));
        Vec3 contact = b.at(hy, x, Math.max(0, facing) * b.front(hy) + 0.05f);
        // rings spreading over the body from the contact (three, one after another)
        for (int k = 0; k < 3; k++) {
            float tk = Mth.clamp((age - k * 2.2f) / (life * 0.7f), 0f, 1f);
            if (tk <= 0 || tk >= 1) continue;
            float r = 0.1f + 0.75f * Draw3.ease(tk);
            float al = (1 - tk) * fade;
            int n = 26;
            for (int s = 0; s < n; s++) {
                double a0 = s * Math.PI * 2 / n, a1 = (s + 1) * Math.PI * 2 / n;
                Vec3 p0 = contact.add(b.side.scale(Math.cos(a0) * r)).add(0, Math.sin(a0) * r, 0);
                Vec3 p1 = contact.add(b.side.scale(Math.cos(a1) * r)).add(0, Math.sin(a1) * r, 0);
                // keep the ring on the body's outline area
                if (!onBody(b, p0) || !onBody(b, p1)) continue;
                Draw3.ribbon(L.GLOW, p0, p1, 0.16f, 0.16f, Draw3.argb(0.35f * al, AMP_HAZE), Draw3.argb(0.35f * al, AMP_HAZE));
                Draw3.ribbon(L.INK, p0, p1, 0.09f, 0.09f, Draw3.argb(0.7f * al, AMP_INK), Draw3.argb(0.7f * al, AMP_INK));
                Draw3.ribbon(L.HOT, p0, p1, 0.028f, 0.028f, Draw3.argb(0.75f * al, AMP_RIM), Draw3.argb(0.75f * al, AMP_RIM));
            }
        }
        // the flash at the contact: a dark core with a violet rim
        float flash = 1 - Draw3.smooth(age / 5f);
        if (flash > 0) {
            Draw3.blob(L.GLOW, contact, 0.5f * (0.6f + 0.4f * flash), Draw3.argb(0.6f * flash, AMP_HAZE));
            Draw3.blob(L.INK, contact, 0.2f, Draw3.argb(0.8f * flash, AMP_INK));
            Draw3.blob(L.HOT, contact, 0.11f, Draw3.argb(0.75f * flash, AMP_RIM));
        }
        // flakes of the nullified technique peeling off toward where it came from, dissolving
        for (int i = 0; i < 10; i++) {
            double a = (i - 4.5) * 0.28;
            Vec3 out = dirH.scale(Math.cos(a)).add(dirH.cross(new Vec3(0, 1, 0)).scale(Math.sin(a))).add(0, 0.2 + 0.08 * (i % 4), 0).normalize();
            float dd = 0.1f + 0.9f * Draw3.ease(t * 1.2f) * (0.6f + 0.4f * ((i * 53) % 10) / 10f);
            Vec3 p = contact.add(out.scale(dd));
            float al = fade * (1 - t);
            Draw3.ribbon(L.INK, p.subtract(out.scale(0.08)), p, 0.05f * (1 - t), 0.02f, Draw3.argb(0.6f * al, AMP_INK), Draw3.argb(0.4f * al, AMP_DEEP));
            Draw3.ribbon(L.HOT, p.subtract(out.scale(0.05)), p, 0.012f, 0.004f, Draw3.argb(0.4f * al, AMP_RIM), Draw3.argb(0, AMP_RIM));
        }
    }

    private static boolean onBody(CounterFx.Body b, Vec3 p) {
        float y = (float) ((p.y - b.base.y) / b.h);
        if (y < 0 || y > 1.02f) return false;
        double s = p.subtract(b.base).dot(b.side);
        return Math.abs(s) <= b.halfW(Mth.clamp(y, 0, 1)) + 0.06;
    }

    // ---------------------------------------------------------------- RCT one-shots

    /**
     * Cleanse: a band of warm light sweeps up the body from the feet to the crown; dark specks of what it cleared
     * (sickly green and violet) are shed off the outline at the band and dissolve.
     */
    static void cleanse(SpellFx fx, float partial, float age, int life) {
        Entity body = fx.follow();
        if (!(body instanceof Player pl)) return;
        CounterFx.Body b = new CounterFx.Body(pl, partial, Draw3.cam);
        float t = age / Math.max(1, life);
        float sweep = Draw3.ease(Mth.clamp(age / 14f, 0f, 1f));
        float fade = 1 - Draw3.smooth((t - 0.55f) / 0.45f);
        float y = -0.05f + 1.1f * sweep;
        // the band: a hoop round the body at height y (front half bright, back half dim), with a soft sheath
        int n = 32;
        for (int s = 0; s < n; s++) {
            double a0 = s * Math.PI * 2 / n, a1 = (s + 1) * Math.PI * 2 / n;
            float yy = Mth.clamp(y, 0f, 1f);
            Vec3 p0 = hoop(b, yy, a0, 0.12f), p1 = hoop(b, yy, a1, 0.12f);
            float front0 = (float) (0.35 + 0.65 * Math.max(0, p0.subtract(b.base).dot(b.toCam) / 0.4)),
                    front1 = (float) (0.35 + 0.65 * Math.max(0, p1.subtract(b.base).dot(b.toCam) / 0.4));
            Draw3.ribbon(L.GLOW, p0, p1, 0.22f, 0.22f, Draw3.argb(0.30f * front0 * fade, GOLD), Draw3.argb(0.30f * front1 * fade, GOLD));
            Draw3.ribbon(L.HOT, p0, p1, 0.04f, 0.04f, Draw3.argb(0.6f * front0 * fade, GOLD_LIGHT), Draw3.argb(0.6f * front1 * fade, GOLD_LIGHT));
            // the light it leaves behind: a short trail down the body
            Vec3 q0 = hoop(b, Mth.clamp(yy - 0.12f, 0, 1), a0, 0.08f), q1 = hoop(b, Mth.clamp(yy - 0.12f, 0, 1), a1, 0.08f);
            Draw3.quad(L.GLOW, q0, q1, p1, p0, Draw3.argb(0, GOLD), Draw3.argb(0, GOLD), Draw3.argb(0.18f * front1 * fade, GOLD),
                    Draw3.argb(0.18f * front0 * fade, GOLD));
        }
        // specks shed at fixed places round the body as the band passes them
        for (int i = 0; i < 18; i++) {
            float sy = 0.08f + 0.86f * ((i * 7) % 18) / 18f;
            float since = (sweep * 1.1f - 0.05f - sy) * 14f;
            if (since <= 0 || since > 12) continue;
            float k = since / 12f;
            double a = i * Math.PI * 2 / 18 + 0.3;
            Vec3 start = hoop(b, sy, a, 0.06f);
            Vec3 out = start.subtract(b.base.add(0, sy * b.h, 0)).multiply(1, 0, 1).normalize();
            Vec3 p = start.add(out.scale(0.5 * Draw3.ease(k))).add(0, 0.35 * k, 0);
            int col = i % 2 == 0 ? 0x2E5A1E : 0x3A1E52;
            float al = (1 - k) * fade;
            Draw3.blob(L.INK, p, 0.05f * (1 - k * 0.6f), Draw3.argb(0.75f * al, col));
            Draw3.blob(L.HOT, p, 0.035f * (1 - k), Draw3.argb(0.25f * al * (1 - k), GOLD));
        }
    }

    /** A point on an ellipse round the body at height fraction y, angle a, {@code pad} out from the body. */
    private static Vec3 hoop(CounterFx.Body b, float y, double a, float pad) {
        float hw = b.extent(y, b.side) + pad, hd = b.extent(y, b.toCam) + pad;
        return b.base.add(b.side.scale(Math.cos(a) * hw)).add(b.toCam.scale(Math.sin(a) * hd)).add(0, y * b.h, 0);
    }

    /** Burnout reset: a warm halo opens round the head and rays of light lift off it; the technique comes back. */
    static void reset(SpellFx fx, float partial, float age, int life, float time) {
        Entity body = fx.follow();
        if (!(body instanceof Player pl)) return;
        CounterFx.Body b = new CounterFx.Body(pl, partial, Draw3.cam);
        float t = age / Math.max(1, life);
        float fade = 1 - Draw3.smooth((t - 0.4f) / 0.6f);
        Vec3 head = b.base.add(0, b.h * 0.9, 0);
        float r = 0.32f + 0.45f * Draw3.ease(Mth.clamp(age / 10f, 0, 1));
        int n = 36;
        for (int s = 0; s < n; s++) {
            double a0 = s * Math.PI * 2 / n, a1 = (s + 1) * Math.PI * 2 / n;
            Vec3 p0 = head.add(Math.cos(a0) * r, 0.15 + 0.04 * Math.sin(a0 * 3 + time * 0.3), Math.sin(a0) * r);
            Vec3 p1 = head.add(Math.cos(a1) * r, 0.15 + 0.04 * Math.sin(a1 * 3 + time * 0.3), Math.sin(a1) * r);
            Draw3.ribbon(L.GLOW, p0, p1, 0.16f, 0.16f, Draw3.argb(0.32f * fade, GOLD), Draw3.argb(0.32f * fade, GOLD));
            Draw3.ribbon(L.HOT, p0, p1, 0.035f, 0.035f, Draw3.argb(0.65f * fade, GOLD_LIGHT), Draw3.argb(0.65f * fade, GOLD_LIGHT));
        }
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + 0.2;
            float ph = Mth.clamp((age - i * 0.6f) / 14f, 0f, 1f);
            Vec3 from = head.add(Math.cos(a) * 0.2, 0.1, Math.sin(a) * 0.2);
            Vec3 to = from.add(Math.cos(a) * 0.25 * ph, 0.2 + 0.9 * ph, Math.sin(a) * 0.25 * ph);
            Draw3.ribbon(L.HOT, from, to, 0.05f * (1 - ph), 0.005f, Draw3.argb(0.5f * fade * (1 - ph * 0.5f), GOLD_LIGHT), Draw3.argb(0, GOLD));
        }
    }

    /** Fatigue lock: the brain burns: a dim red-gold sputter and dark smoke curling off the head, dying out. */
    static void lock(SpellFx fx, float partial, float age, int life, float time) {
        Entity body = fx.follow();
        if (!(body instanceof Player pl)) return;
        CounterFx.Body b = new CounterFx.Body(pl, partial, Draw3.cam);
        float t = age / Math.max(1, life);
        Vec3 head = b.base.add(0, b.h * 0.92, 0);
        for (int i = 0; i < 6; i++) {
            float ph = Draw3.frac(age / 22f + i / 6f);
            if (age / 22f + i / 6f > 1.6f) continue;
            double a = i * Math.PI / 3;
            Vec3 p0 = head.add(Math.cos(a) * 0.18, 0.05 + ph * 0.7, Math.sin(a) * 0.18);
            Vec3 p1 = p0.add(Math.sin(time * 0.1 + i) * 0.08, 0.22, Math.cos(time * 0.1 + i) * 0.08);
            float al = (float) Math.sin(ph * Math.PI) * (1 - t);
            Draw3.ribbon(L.INK, p0, p1, 0.14f * (0.5f + ph), 0.05f, Draw3.argb(0.45f * al, 0x1A1410), Draw3.argb(0, 0x1A1410));
        }
        for (int i = 0; i < 9; i++) {
            double a = i * Math.PI * 2 / 9 + 0.4;
            float ph = Mth.clamp((age - i * 0.8f) / 12f, 0f, 1f);
            if (ph <= 0 || ph >= 1) continue;
            Vec3 p = head.add(Math.cos(a) * (0.2 + 0.35 * ph), 0.1 + 0.25 * ph - 0.4 * ph * ph, Math.sin(a) * (0.2 + 0.35 * ph));
            Draw3.blob(L.HOT, p, 0.04f * (1 - ph), Draw3.argb(0.6f * (1 - ph), 0xE0602A));
        }
    }

    // ---------------------------------------------------------------- output RCT

    /**
     * Output RCT: a warm stream runs from the healer's open hand to the ally's chest in two braided strands with
     * beads of light travelling along them; at the ally a soft bloom and the light settling into the body. Against a
     * curse (style 1) the stream is straighter and hotter.
     */
    static void output(SpellFx fx, float partial, float time) {
        Entity body = fx.follow();
        Vec3 to = fx.target();
        if (!(body instanceof Player pl) || to == null) return;
        float yaw = Mth.rotLerp(partial, pl.yBodyRotO, pl.yBodyRot);
        double r = Math.toRadians(yaw);
        Vec3 right = new Vec3(-Math.cos(r), 0, -Math.sin(r));
        Vec3 look = pl.getViewVector(partial);
        Vec3 hand = pl.getPosition(partial).add(0, pl.getBbHeight() * 0.72, 0).add(right.scale(0.36)).add(look.scale(0.55));
        Vec3 d = to.subtract(hand);
        double len = d.length();
        if (len < 0.2) return;
        Vec3 dn = d.scale(1 / len);
        Vec3 s1 = dn.cross(new Vec3(0, 1, 0));
        if (s1.lengthSqr() < 1e-6) s1 = new Vec3(1, 0, 0);
        s1 = s1.normalize();
        Vec3 s2 = s1.cross(dn).normalize();
        boolean curse = fx.style() == 1;
        int n = 28;
        // a soft warm sheath along the whole stream, then two fine strands winding gently round its axis
        java.util.List<Vec3> axis = new java.util.ArrayList<>();
        float[] wGlow = new float[n + 1], wCore = new float[n + 1];
        int[] cGlow = new int[n + 1], cCore = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = (float) i / n;
            double env = Math.sin(u * Math.PI);
            axis.add(hand.add(d.scale(u)).add(0, 0.05 * env, 0));
            float run = 0.7f + 0.3f * Mth.sin(u * 14f - time * 0.6f);
            wGlow[i] = 0.22f + 0.1f * (float) env;
            wCore[i] = 0.05f + 0.02f * (float) env;
            cGlow[i] = Draw3.argb(0.16f * run, GOLD);
            cCore[i] = Draw3.argb((curse ? 0.75f : 0.55f) * run, GOLD_LIGHT);
        }
        Draw3.strip(L.GLOW, axis, wGlow, cGlow);
        Draw3.strip(L.HOT, axis, wCore, cCore);
        float amp = curse ? 0.04f : 0.075f;
        for (int strand = 0; strand < 2; strand++) {
            java.util.List<Vec3> pts = new java.util.ArrayList<>();
            float[] w = new float[n + 1];
            int[] c = new int[n + 1];
            for (int i = 0; i <= n; i++) {
                float u = (float) i / n;
                double env = Math.sin(u * Math.PI);
                double ph = u * 7 - time * 0.3 + strand * Math.PI;
                pts.add(axis.get(i).add(s1.scale(Math.cos(ph) * amp * env)).add(s2.scale(Math.sin(ph) * amp * env)));
                w[i] = 0.018f;
                c[i] = Draw3.argb(0.5f * (float) Math.min(1, env * 2), GOLD_LIGHT);
            }
            Draw3.strip(L.HOT, pts, w, c);
        }
        // beads running along the stream
        for (int i = 0; i < 5; i++) {
            float u = Draw3.frac(time / 16f + i / 5f);
            Vec3 p = hand.add(d.scale(u)).add(0, 0.05 * Math.sin(u * Math.PI), 0);
            Draw3.blob(L.HOT, p, 0.06f, Draw3.argb(0.55f * (float) Math.sin(u * Math.PI), GOLD_LIGHT));
        }
        // the palm and the bloom where it lands
        Draw3.blob(L.GLOW, hand, 0.22f, Draw3.argb(0.35f, GOLD));
        Draw3.blob(L.HOT, hand, 0.08f, Draw3.argb(0.5f, GOLD_LIGHT));
        float breathe = 0.85f + 0.15f * Mth.sin(time * 0.4f);
        Draw3.blob(L.GLOW, to, 0.5f * breathe, Draw3.argb(0.28f, GOLD));
        Draw3.blob(L.HOT, to, 0.16f * breathe, Draw3.argb(curse ? 0.6f : 0.4f, GOLD_LIGHT));
        // light settling into the ally: a few motes spiralling in
        for (int i = 0; i < 6; i++) {
            float ph = Draw3.frac(time / 20f + i / 6f);
            double a = i * Math.PI / 3 + time * 0.08;
            double rad = 0.55 * (1 - ph);
            Vec3 p = to.add(Math.cos(a) * rad, (0.5 - ph) * 0.6, Math.sin(a) * rad);
            Draw3.blob(L.HOT, p, 0.035f, Draw3.argb(0.5f * (float) Math.sin(ph * Math.PI), GOLD_LIGHT));
        }
    }
}
