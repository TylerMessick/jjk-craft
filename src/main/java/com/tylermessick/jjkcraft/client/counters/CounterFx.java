package com.tylermessick.jjkcraft.client.counters;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.counters.Draw3.L;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The counters' look. Every shape is deliberate: it follows the ground under the feet or the body's outline as the
 * camera sees it, never a random scatter.
 *
 * <ul>
 * <li><b>Simple Domain</b>: a field poured on the ground round the feet (a 2-block circle that drapes over slopes and
 * steps): a pooled blue body that deepens toward a crisp bright edge with a dark hairline outside it, a drawn inner
 * circle with ticks, ripples running outward, a low curtain of light standing on the edge with energy rising off it,
 * and the edge lighting up (and a ripple at the feet) wherever something stands in it. It opens with a snap from the
 * feet and folds back in when it ends.</li>
 * <li><b>Domain Amplification</b>: a thin dark film wrapped over the body's silhouette: a near-black coat on the
 * outline with a cold violet hairline and haze, a faint dark veil over the body with slow bands flowing up it. It
 * coats from the feet up when it starts.</li>
 * <li><b>Reverse Cursed Technique</b>: warm white-gold positive energy moving over the body: a warm rim on the outline,
 * soft bands of light climbing the body, seams of light that close at fixed points like wounds knitting, and motes
 * rising off the shoulders. Never bright enough to white out (HOT is capped, alphas stay low).</li>
 * </ul>
 * The one-shot reactions (Simple Domain's reflex, Amplification nullifying, cleanse, burnout reset, fatigue lock and
 * the output stream to an ally) are SpellFx the server spawns; they are drawn here too so they share the look.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class CounterFx {
    private CounterFx() {}

    // Simple Domain palette: pale cyan light on deep blue, a dark hairline for the edge
    static final int SD_DEEP = 0x103A86, SD_MID = 0x3E8FFF, SD_LIGHT = 0xC4F0FF, SD_INK = 0x040A1C;
    // Amplification: near-black coat, cold violet rim
    static final int AMP_INK = 0x07040F, AMP_DEEP = 0x1B0E38, AMP_HAZE = 0x2C1766, AMP_RIM = 0x8466F0;
    // RCT: warm white-gold
    static final int GOLD_DEEP = 0xC4862A, GOLD = 0xFFC35A, GOLD_LIGHT = 0xFFEBC0;

    static final String[] KINDS = {"sd_react", "amp_null", "rct_cleanse", "rct_reset", "rct_lock", "rct_output"};

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class Setup {
        @SubscribeEvent
        static void onClientSetup(FMLClientSetupEvent e) {
            // drawn by CounterFx itself after the level; registered so the SpellFx renderer draws nothing for them
            e.enqueueWork(() -> {
                for (String k : KINDS) SpellKinds.register(k, (fx, c) -> {});
            });
        }
    }

    /** When each tracked state last switched, per entity, for the open and close animations. */
    private static final class Trans {
        boolean sd, amp, rct;
        float sdAt = -100, ampAt = -100, rctAt = -100;
    }

    private static final Map<Integer, Trans> TRANS = new HashMap<>();
    private static float radius = -1;

    static float radius(Minecraft mc) {
        if (radius < 0 && mc.level != null) {
            radius = Moves.get(mc.level.registryAccess(), "simple_domain").map(m -> new Params(m).f("radius", 2f)).orElse(2f);
        }
        return radius < 0 ? 2f : radius;
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        TRANS.clear();
        radius = -1;
    }

    @SubscribeEvent
    static void onRender(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Camera cam = e.getCamera();
        float time = mc.level.getGameTime() + partial;
        e.getPoseStack().pushPose();
        e.getPoseStack().mulPose(e.getModelViewMatrix());
        Draw3.begin(e.getPoseStack().last().pose(), cam.getPosition());
        try {
            for (Player pl : mc.level.players()) {
                TrackedState ts = ClientNet.tracked(pl.getId());
                int flags = ts == null ? 0 : ts.flags();
                Trans tr = TRANS.computeIfAbsent(pl.getId(), k -> new Trans());
                boolean sd = (flags & TrackedState.SIMPLE_DOMAIN) != 0, amp = (flags & TrackedState.AMPLIFICATION) != 0,
                        rct = (flags & TrackedState.RCT) != 0;
                if (sd != tr.sd) { tr.sd = sd; tr.sdAt = time; }
                if (amp != tr.amp) { tr.amp = amp; tr.ampAt = time; }
                if (rct != tr.rct) { tr.rct = rct; tr.rctAt = time; }
                boolean fpSelf = pl == mc.player && !cam.isDetached();
                boolean cine = CinematicDirector.active();
                float sdAge = time - tr.sdAt;
                if (sd || sdAge < 7) simpleDomain(mc, pl, partial, time, sd ? Math.min(1f, sdAge / 7f) : 1f, sd ? 1f : 1f - sdAge / 7f, sdAge);
                float ampAge = time - tr.ampAt;
                if (!fpSelf && !cine && (amp || ampAge < 6)) amplification(pl, partial, time, amp ? Draw3.ease(ampAge / 9f) : 1f, amp ? 1f : 1f - ampAge / 6f);
                float rctAge = time - tr.rctAt;
                if (!fpSelf && !cine && (rct || rctAge < 8)) rctGlow(pl, partial, time, rct ? Draw3.ease(rctAge / 6f) : 1f - rctAge / 8f);
            }
            List<SpellFx> mine = new ArrayList<>();
            for (Entity en : mc.level.entitiesForRendering()) {
                if (en instanceof SpellFx fx && isMine(fx.kind())) mine.add(fx);
            }
            for (SpellFx fx : mine) CounterShapes.draw(mc, fx, partial, time, cam);
        } catch (Throwable t) {
            if (!failed) JjkCraft.LOG.error("counter fx failed to draw", t);
            failed = true;
        }
        Draw3.end();
        e.getPoseStack().popPose();
        if (TRANS.size() > 64) TRANS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    private static boolean failed;

    static boolean isMine(String kind) {
        for (String k : KINDS) if (k.equals(kind)) return true;
        return false;
    }

    // ================================================================ Simple Domain

    /**
     * @param open  0..1 opening (snaps out from the feet with a slight overshoot)
     * @param alive 1 while on, falling to 0 as it folds away
     */
    static void simpleDomain(Minecraft mc, Player pl, float partial, float time, float open, float alive, float age) {
        if (alive <= 0) return;
        Vec3 feet = pl.getPosition(partial);
        float baseR = radius(mc);
        float grow = open >= 1 ? 1f : backOut(open);
        float R = baseR * (alive < 1 ? Mth.lerp(Draw3.smooth(alive), 0.25f, 1f) : grow);
        if (R < 0.05f) return;
        float A = alive < 1 ? Draw3.smooth(alive) : 1f;
        var level = mc.level;
        double y0 = feet.y;
        final int NR = 9, NS = 72;
        Vec3[][] g = new Vec3[NR + 2][NS + 1];
        float[] rr = new float[NR + 2];
        for (int i = 0; i <= NR + 1; i++) {
            // rings packed toward the edge, plus one just outside it for the hairline
            float f = i <= NR ? (float) Math.sqrt(i / (float) NR) : 1.06f;
            rr[i] = R * f;
            for (int j = 0; j <= NS; j++) {
                double a = j * Math.PI * 2 / NS;
                double x = feet.x + Math.cos(a) * rr[i], z = feet.z + Math.sin(a) * rr[i];
                g[i][j] = new Vec3(x, Draw3.ground(level, x, z, y0) + 0.035 + 0.004 * i, z);
            }
        }
        // things standing in the field: the edge lights up toward them, a ripple spreads under their feet
        List<double[]> inside = new ArrayList<>();
        for (Entity en : level.getEntities(pl, pl.getBoundingBox().inflate(R + 0.6, 1.5, R + 0.6))) {
            if (!(en instanceof LivingEntity || en instanceof Projectile) || en.isSpectator() || en instanceof SpellFx) continue;
            Vec3 ep = en.getPosition(partial);
            double dx = ep.x - feet.x, dz = ep.z - feet.z, d = Math.sqrt(dx * dx + dz * dz);
            if (d > R + 0.35 || ep.y < y0 - 1 || ep.y > y0 + 2.6) continue;
            inside.add(new double[]{Math.atan2(dz, dx), d, ep.x, ep.z, en.getBbWidth()});
        }

        // 1. the pooled body: deep at the centre, brightening toward the edge, ripples running out, a slow swirl
        for (int i = 0; i < NR; i++) {
            for (int j = 0; j < NS; j++) {
                int c00 = fill(rr[i] / R, j, NS, time, A), c01 = fill(rr[i] / R, j + 1, NS, time, A);
                int c11 = fill(rr[i + 1] / R, j + 1, NS, time, A), c10 = fill(rr[i + 1] / R, j, NS, time, A);
                Draw3.quad(L.GLOW, g[i][j], g[i][j + 1], g[i + 1][j + 1], g[i + 1][j], c00, c01, c11, c10);
            }
        }
        // 2. the drawn circle inside: a fine ring at 0.62 R and twelve ticks turning slowly
        ring(g, feet, level, y0, R * 0.62f, 0.035f, NS, L.HOT, Draw3.argb(0.30f * A, SD_LIGHT), Draw3.argb(0.30f * A, SD_LIGHT));
        ring(g, feet, level, y0, R * 0.62f, 0.12f, NS, L.GLOW, Draw3.argb(0.12f * A, SD_MID), Draw3.argb(0.12f * A, SD_MID));
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6 + time * 0.006;
            Vec3 in = onGround(level, feet, y0, a, R * 0.66f, 0.05f), out = onGround(level, feet, y0, a, R * 0.86f, 0.05f);
            Draw3.ribbon(L.HOT, in, out, 0.03f, 0.012f, Draw3.argb(0.28f * A, SD_LIGHT), Draw3.argb(0.05f * A, SD_LIGHT));
        }
        // 3. ripples running outward from the feet (three, evenly spaced in time)
        for (int k = 0; k < 3; k++) {
            float ph = Draw3.frac(time / 36f + k / 3f);
            float r = R * (0.15f + 0.8f * ph);
            float al = (float) Math.sin(ph * Math.PI) * 0.22f * A;
            ring(g, feet, level, y0, r, 0.06f + 0.1f * ph, NS, L.GLOW, Draw3.argb(al, SD_MID), Draw3.argb(al * 0.4f, SD_LIGHT));
        }
        // 4. the crisp edge: a dark hairline just outside, a glow sheath, a bright core; brighter toward intruders
        for (int j = 0; j < NS; j++) {
            double a0 = j * Math.PI * 2 / NS, a1 = (j + 1) * Math.PI * 2 / NS;
            float b0 = edgeBoost(inside, a0, time), b1 = edgeBoost(inside, a1, time);
            float pulse0 = 0.85f + 0.15f * Mth.sin((float) (a0 * 3 + time * 0.15f));
            float pulse1 = 0.85f + 0.15f * Mth.sin((float) (a1 * 3 + time * 0.15f));
            Vec3 e0 = g[NR][j], e1 = g[NR][j + 1];
            // dark hairline just outside the bright core: what makes the edge read crisp on grass, sand or snow
            Vec3 o0 = outward(e0, feet, 0.03), o1 = outward(e1, feet, 0.03);
            Vec3 m0 = outward(e0, feet, 0.065), m1 = outward(e1, feet, 0.065);
            Vec3 h0 = outward(e0, feet, 0.14), h1 = outward(e1, feet, 0.14);
            Draw3.quad(L.INK, o0, o1, m1, m0, Draw3.argb(0.25f * A, SD_INK), Draw3.argb(0.25f * A, SD_INK),
                    Draw3.argb(0.6f * A, SD_INK), Draw3.argb(0.6f * A, SD_INK));
            Draw3.quad(L.INK, m0, m1, h1, h0, Draw3.argb(0.6f * A, SD_INK), Draw3.argb(0.6f * A, SD_INK),
                    Draw3.argb(0.0f, SD_INK), Draw3.argb(0.0f, SD_INK));
            Vec3 i0 = outward(e0, feet, -0.32), i1 = outward(e1, feet, -0.32);
            Draw3.quad(L.GLOW, i0, i1, e1, e0, Draw3.argb(0, SD_MID), Draw3.argb(0, SD_MID),
                    Draw3.argb((0.42f + 0.3f * b1) * A, SD_MID), Draw3.argb((0.42f + 0.3f * b0) * A, SD_MID));
            Vec3 c0a = outward(e0, feet, -0.05), c1a = outward(e1, feet, -0.05), c0b = outward(e0, feet, 0.025), c1b = outward(e1, feet, 0.025);
            Draw3.quad(L.HOT, c0a, c1a, c1b, c0b, Draw3.argb((0.55f * pulse0 + 0.3f * b0) * A, SD_LIGHT),
                    Draw3.argb((0.55f * pulse1 + 0.3f * b1) * A, SD_LIGHT), Draw3.argb((0.55f * pulse1 + 0.3f * b1) * A, SD_LIGHT),
                    Draw3.argb((0.55f * pulse0 + 0.3f * b0) * A, SD_LIGHT));
        }
        // 5. a low curtain standing on the edge, fading upward, taller toward intruders; a thinner bright inner sheet
        for (int j = 0; j < NS; j++) {
            double a0 = j * Math.PI * 2 / NS, a1 = (j + 1) * Math.PI * 2 / NS;
            float hgt0 = curtain(a0, time, inside) * Math.min(1f, open * 1.4f), hgt1 = curtain(a1, time, inside) * Math.min(1f, open * 1.4f);
            Vec3 e0 = g[NR][j], e1 = g[NR][j + 1];
            Draw3.quad(L.GLOW, e0, e1, e1.add(0, hgt1, 0), e0.add(0, hgt0, 0), Draw3.argb(0.30f * A, SD_MID), Draw3.argb(0.30f * A, SD_MID),
                    Draw3.argb(0, SD_DEEP), Draw3.argb(0, SD_DEEP));
            Vec3 f0 = outward(e0, feet, -0.03), f1 = outward(e1, feet, -0.03);
            Draw3.quad(L.HOT, f0, f1, f1.add(0, hgt1 * 0.45, 0), f0.add(0, hgt0 * 0.45, 0), Draw3.argb(0.20f * A, SD_LIGHT),
                    Draw3.argb(0.20f * A, SD_LIGHT), Draw3.argb(0, SD_LIGHT), Draw3.argb(0, SD_LIGHT));
        }
        // 6. energy rising off the edge: eighteen streams evenly round the circle, each looping up and curling in
        int streams = 18;
        for (int k = 0; k < streams; k++) {
            double a = k * Math.PI * 2 / streams + time * 0.004;
            float ph = Draw3.frac(time / 30f + k * 0.618f);
            float h = 0.15f + ph * (1.0f + 0.25f * ((k * 7) % 3));
            float al = (float) Math.sin(ph * Math.PI) * A;
            Vec3 base = onGround(level, feet, y0, a, R - 0.02f, 0.0f);
            double curl = 0.14 * ph;
            Vec3 lo = base.add(-Math.cos(a) * curl * 0.5, h - 0.34, -Math.sin(a) * curl * 0.5);
            Vec3 hi = base.add(-Math.cos(a) * curl, h, -Math.sin(a) * curl);
            if (lo.y < base.y) lo = new Vec3(lo.x, base.y, lo.z);
            Draw3.ribbon(L.GLOW, lo, hi, 0.13f, 0.02f, Draw3.argb(0.30f * al, SD_MID), Draw3.argb(0, SD_MID));
            Draw3.ribbon(L.HOT, lo, hi, 0.045f, 0.008f, Draw3.argb(0.55f * al, SD_LIGHT), Draw3.argb(0.05f * al, SD_LIGHT));
        }
        // 7. the open: a bright band running out from the feet past the edge once
        if (age < 8 && open < 1.01f && alive >= 1) {
            float ph = age / 8f;
            float r = baseR * (0.2f + 1.0f * Draw3.ease(ph));
            float al = (1 - ph) * 0.6f;
            ring(g, feet, level, y0, r, 0.18f * (1 - ph) + 0.04f, NS, L.HOT, Draw3.argb(al, SD_LIGHT), Draw3.argb(al * 0.3f, SD_MID));
        }
        // 8. ripples under whoever stands in the field
        for (double[] in : inside) {
            float ph = Draw3.frac(time / 14f);
            float r = (float) (in[4] * 0.6 + 0.15 + 0.45 * ph);
            float al = (1 - ph) * 0.4f * A;
            Vec3 c = new Vec3(in[2], 0, in[3]);
            int segs = 28;
            for (int s = 0; s < segs; s++) {
                double a0 = s * Math.PI * 2 / segs, a1 = (s + 1) * Math.PI * 2 / segs;
                Vec3 p0 = ringPt(level, c, y0, a0, r - 0.04f), p1 = ringPt(level, c, y0, a1, r - 0.04f);
                Vec3 q0 = ringPt(level, c, y0, a0, r + 0.04f), q1 = ringPt(level, c, y0, a1, r + 0.04f);
                // only the part inside the field shows
                if (p0.distanceToSqr(feet.x, p0.y, feet.z) > R * R || p1.distanceToSqr(feet.x, p1.y, feet.z) > R * R) continue;
                Draw3.quad(L.HOT, p0, p1, q1, q0, Draw3.argb(al, SD_LIGHT));
            }
        }
    }

    private static float backOut(float t) {
        float c = 1.6f;
        t = Mth.clamp(t, 0f, 1f) - 1;
        return 1 + (c + 1) * t * t * t + c * t * t;
    }

    /** Body colour of the field at radius fraction f (0 centre .. 1 edge), segment j. */
    private static int fill(float f, int j, int ns, float time, float A) {
        double a = j * Math.PI * 2 / ns;
        float al = 0.07f + 0.22f * f * f;
        // ripples running out
        float w = Mth.sin(f * 9.4f - time * 0.22f);
        al += 0.05f * (float) Math.pow(Math.max(0, w), 4);
        // a slow six-armed swirl
        float s = Mth.sin((float) (a * 6 + f * 4.5 - time * 0.05));
        al += 0.035f * (float) Math.pow(Math.max(0, s), 6) * f;
        int col = Draw3.lerp(SD_DEEP, SD_MID, f * f);
        return Draw3.argb(al * A, col);
    }

    /** Height of the edge curtain at angle a: a gentle swell travelling round, lifted toward intruders. */
    private static float curtain(double a, float time, List<double[]> inside) {
        float h = 0.42f + 0.1f * Mth.sin((float) (a * 5 + time * 0.12)) + 0.05f * Mth.sin((float) (a * 11 - time * 0.2));
        for (double[] in : inside) {
            double d = angleDist(a, in[0]);
            if (d < 0.7) h += (float) (0.55 * (1 - d / 0.7) * (1 - d / 0.7));
        }
        return h;
    }

    private static float edgeBoost(List<double[]> inside, double a, float time) {
        float b = 0;
        for (double[] in : inside) {
            double d = angleDist(a, in[0]);
            if (d < 0.8) b = Math.max(b, (float) (1 - d / 0.8) * (0.8f + 0.2f * Mth.sin(time * 0.8f)));
        }
        return b;
    }

    private static double angleDist(double a, double b) {
        double d = Math.abs(Mth.wrapDegrees(Math.toDegrees(a - b)));
        return Math.toRadians(d);
    }

    private static Vec3 outward(Vec3 p, Vec3 feet, double by) {
        Vec3 n = new Vec3(p.x - feet.x, 0, p.z - feet.z);
        if (n.lengthSqr() < 1e-8) return p;
        n = n.normalize();
        return p.add(n.scale(by));
    }

    static Vec3 onGround(net.minecraft.world.level.Level level, Vec3 feet, double y0, double a, float r, float lift) {
        double x = feet.x + Math.cos(a) * r, z = feet.z + Math.sin(a) * r;
        return new Vec3(x, Draw3.ground(level, x, z, y0) + 0.04 + lift, z);
    }

    private static Vec3 ringPt(net.minecraft.world.level.Level level, Vec3 c, double y0, double a, float r) {
        double x = c.x + Math.cos(a) * r, z = c.z + Math.sin(a) * r;
        return new Vec3(x, Draw3.ground(level, x, z, y0) + 0.06, z);
    }

    /** A ground-hugging band of radius r and width w round the feet (inner colour ci, outer colour co). */
    private static void ring(Vec3[][] unused, Vec3 feet, net.minecraft.world.level.Level level, double y0, float r, float w, int ns, L l, int ci, int co) {
        Vec3 pi = null, po = null;
        for (int j = 0; j <= ns; j++) {
            double a = j * Math.PI * 2 / ns;
            Vec3 in = onGround(level, feet, y0, a, Math.max(0.01f, r - w / 2), 0.01f), out = onGround(level, feet, y0, a, r + w / 2, 0.01f);
            if (pi != null) Draw3.quad(l, pi, in, out, po, ci, ci, co, co);
            pi = in;
            po = out;
        }
    }

    // ================================================================ body outline (shared by Amplification and RCT)

    /** Half-width of a standing body at height fraction y: legs, shoulders and arms, head (as ClientFx's aura). */
    static float bodyHalfWidth(float y) {
        if (y < 0.40f) return 0.24f;
        if (y < 0.48f) return Mth.lerp((y - 0.40f) / 0.08f, 0.24f, 0.40f);
        if (y < 0.72f) return 0.40f;
        if (y < 0.78f) return Mth.lerp((y - 0.72f) / 0.06f, 0.40f, 0.27f);
        return 0.27f;
    }

    static float bodyHalfDepth(float y) {
        return y < 0.76f ? 0.15f : 0.27f;
    }

    /** The body as the camera sees it this frame: silhouette edges, the plane in front of it. */
    static final class Body {
        final Vec3 base, side, toCam;
        final float h, yaw;

        Body(Player pl, float partial, Vec3 cam) {
            base = pl.getPosition(partial);
            h = pl.getBbHeight();
            yaw = Mth.rotLerp(partial, pl.yBodyRotO, pl.yBodyRot);
            Vec3 view = base.add(0, h * 0.5, 0).subtract(cam);
            Vec3 s = new Vec3(view.z, 0, -view.x);
            side = s.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : s.normalize();
            Vec3 t = new Vec3(-view.x, 0, -view.z);
            toCam = t.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : t.normalize();
        }

        /** Extent of the body along a horizontal axis at height fraction y. */
        float extent(float y, Vec3 axis) {
            double r = Math.toRadians(yaw);
            double rx = -Math.cos(r), rz = -Math.sin(r);
            double across = Math.abs(axis.x * rx + axis.z * rz);
            return (float) (bodyHalfWidth(y) * across + bodyHalfDepth(y) * Math.sqrt(Math.max(0, 1 - across * across)));
        }

        float halfW(float y) {
            return extent(y, side);
        }

        float front(float y) {
            return extent(y, toCam);
        }

        Vec3 at(float y, float sideOff, float frontOff) {
            return base.add(side.scale(sideOff)).add(toCam.scale(frontOff)).add(0, y * h, 0);
        }

        /**
         * The outline from the left foot up over the head and down to the right foot, {@code pad} outside the body,
         * pushed {@code push} toward the camera. Up to {@code upTo} (height fraction) only, for the coat-on effect.
         */
        List<Vec3> contour(float pad, float push, float upTo) {
            List<Vec3> pts = new ArrayList<>();
            int n = 28;
            for (int i = 0; i <= n; i++) {
                float y = 0.01f + 0.95f * i / n;
                if (y > upTo) break;
                pts.add(at(y, -(halfW(y) + pad), push));
            }
            boolean full = upTo >= 1.02f;
            if (full) {
                // the head top: rounded corners and a flat crown
                float hw = halfW(0.9f) + pad;
                for (int i = 1; i < 10; i++) {
                    double t = Math.PI - i * Math.PI / 10;
                    float x = (float) (Math.cos(t) * hw);
                    float y = 0.96f + (float) Math.pow(Math.sin(t), 0.5) * (0.04f + pad / h);
                    pts.add(at(y, x, push));
                }
            }
            List<Vec3> right = new ArrayList<>();
            for (int i = 0; i <= n; i++) {
                float y = 0.01f + 0.95f * i / n;
                if (y > upTo) break;
                right.add(at(y, halfW(y) + pad, push));
            }
            if (!full) {
                // two separate rising edges: mark the break with null
                pts.add(null);
            }
            for (int i = right.size() - 1; i >= 0; i--) pts.add(right.get(i));
            return pts;
        }
    }

    /**
     * A strip along a contour from offset o1 to o2 (outward is +), colours per side; {@code flow} modulates the
     * alpha by position along the outline (0 = flat).
     */
    static void strip(L l, List<Vec3> c, Vec3 center, float o1, float o2, int c1, int c2, float time, float flow, float flowSpeed) {
        float s = 0;
        for (int i = 0; i + 1 < c.size(); i++) {
            Vec3 a = c.get(i), b = c.get(i + 1);
            if (a == null || b == null) continue;
            Vec3 na = normal(c, i, center), nb = normal(c, i + 1, center);
            float sa = s, sb = s + (float) a.distanceTo(b);
            s = sb;
            float fa = flow == 0 ? 1 : 1 - flow + flow * (0.5f + 0.5f * Mth.sin(sa * 7f - time * flowSpeed));
            float fb = flow == 0 ? 1 : 1 - flow + flow * (0.5f + 0.5f * Mth.sin(sb * 7f - time * flowSpeed));
            Draw3.quad(l, a.add(na.scale(o1)), b.add(nb.scale(o1)), b.add(nb.scale(o2)), a.add(na.scale(o2)),
                    scaleA(c1, fa), scaleA(c1, fb), scaleA(c2, fb), scaleA(c2, fa));
        }
    }

    static int scaleA(int c, float k) {
        int a = (int) (((c >>> 24) & 255) * Mth.clamp(k, 0f, 1f));
        return (a << 24) | (c & 0xFFFFFF);
    }

    /** Outward normal of the contour at i, in the plane facing the camera. */
    static Vec3 normal(List<Vec3> c, int i, Vec3 center) {
        Vec3 p = c.get(i);
        Vec3 prev = i > 0 && c.get(i - 1) != null ? c.get(i - 1) : p;
        Vec3 next = i + 1 < c.size() && c.get(i + 1) != null ? c.get(i + 1) : p;
        Vec3 t = next.subtract(prev);
        Vec3 view = p.subtract(Draw3.cam);
        Vec3 n = t.cross(view);
        if (n.lengthSqr() < 1e-10) n = p.subtract(center);
        n = n.normalize();
        if (n.dot(p.subtract(center)) < 0) n = n.scale(-1);
        return n;
    }

    // ================================================================ Domain Amplification

    static void amplification(Player pl, float partial, float time, float coat, float alive) {
        if (alive <= 0) return;
        Body b = new Body(pl, partial, Draw3.cam);
        float A = Draw3.smooth(alive);
        float upTo = coat >= 1 ? 2f : 0.02f + coat * 1.05f;
        Vec3 center = b.base.add(0, b.h * 0.5, 0);
        List<Vec3> c = b.contour(0.035f, 0.04f, upTo);
        // haze, then the dark coat across the outline, then the cold hairline on its outer edge
        strip(L.GLOW, c, center, 0.02f, 0.17f, Draw3.argb(0.34f * A, AMP_HAZE), Draw3.argb(0, AMP_HAZE), time, 0.35f, 0.18f);
        strip(L.INK, c, center, -0.10f, 0.0f, Draw3.argb(0.0f, AMP_INK), Draw3.argb(0.62f * A, AMP_INK), time, 0.3f, 0.25f);
        strip(L.INK, c, center, 0.0f, 0.035f, Draw3.argb(0.62f * A, AMP_INK), Draw3.argb(0.35f * A, AMP_DEEP), time, 0.3f, 0.25f);
        strip(L.HOT, c, center, 0.03f, 0.045f, Draw3.argb(0.42f * A, AMP_RIM), Draw3.argb(0.0f, AMP_RIM), time, 0.6f, 0.3f);
        // the veil over the body: a faint dark sheet just in front of it, slow bands flowing up
        int n = 22;
        for (int i = 0; i < n; i++) {
            float y0 = 0.02f + 0.94f * i / n, y1 = 0.02f + 0.94f * (i + 1) / n;
            if (y1 > upTo) break;
            float w0 = b.halfW(y0) - 0.02f, w1 = b.halfW(y1) - 0.02f;
            float f0 = b.front(y0) + 0.03f, f1 = b.front(y1) + 0.03f;
            float band0 = 0.12f + 0.1f * (float) Math.pow(Math.max(0, Mth.sin(y0 * 14f - time * 0.16f)), 3);
            float band1 = 0.12f + 0.1f * (float) Math.pow(Math.max(0, Mth.sin(y1 * 14f - time * 0.16f)), 3);
            Vec3 l0 = b.at(y0, -w0, f0), r0 = b.at(y0, w0, f0), l1 = b.at(y1, -w1, f1), r1 = b.at(y1, w1, f1);
            // the sheet fades a little toward its middle so the body still reads through it
            Vec3 m0 = b.at(y0, 0, f0 + 0.02f), m1 = b.at(y1, 0, f1 + 0.02f);
            int e0 = Draw3.argb(band0 * A * 1.4f, AMP_INK), e1 = Draw3.argb(band1 * A * 1.4f, AMP_INK);
            int k0 = Draw3.argb(band0 * A * 0.8f, AMP_DEEP), k1 = Draw3.argb(band1 * A * 0.8f, AMP_DEEP);
            Draw3.quad(L.INK, l0, m0, m1, l1, e0, k0, k1, e1);
            Draw3.quad(L.INK, m0, r0, r1, m1, k0, e0, e1, k1);
        }
        // coating on: the leading edge glows where the film is still climbing
        if (coat < 1) {
            float y = Math.min(0.97f, upTo);
            float w = b.halfW(y) + 0.04f;
            Draw3.ribbon(L.HOT, b.at(y, -w, b.front(y) + 0.05f), b.at(y, w, b.front(y) + 0.05f), 0.05f, 0.05f,
                    Draw3.argb(0.5f * (1 - coat), AMP_RIM), Draw3.argb(0.5f * (1 - coat), AMP_RIM));
        }
    }

    // ================================================================ Reverse Cursed Technique

    /** Wound anchors on the body front (height fraction, side fraction of the half width, seam tilt degrees). */
    private static final float[][] WOUNDS = {{0.66f, -0.45f, 35}, {0.55f, 0.35f, -20}, {0.44f, -0.15f, 70}, {0.25f, 0.5f, 10},
            {0.70f, 0.75f, -60}, {0.15f, -0.55f, 40}};

    static void rctGlow(Player pl, float partial, float time, float k) {
        if (k <= 0) return;
        Body b = new Body(pl, partial, Draw3.cam);
        float A = Draw3.smooth(k);
        Vec3 center = b.base.add(0, b.h * 0.5, 0);
        List<Vec3> c = b.contour(0.03f, 0.05f, 2f);
        // a warm rim of light round the outline, breathing
        float breathe = 0.8f + 0.2f * Mth.sin(time * 0.2f);
        strip(L.GLOW, c, center, 0.0f, 0.16f, Draw3.argb(0.30f * A * breathe, GOLD), Draw3.argb(0, GOLD_DEEP), time, 0.4f, 0.22f);
        strip(L.HOT, c, center, -0.01f, 0.025f, Draw3.argb(0.32f * A * breathe, GOLD_LIGHT), Draw3.argb(0.0f, GOLD), time, 0.5f, 0.3f);
        // soft bands of light climbing the body (two, half a cycle apart)
        int n = 24;
        for (int band = 0; band < 2; band++) {
            float centerY = Draw3.frac(time / 34f + band * 0.5f) * 1.1f - 0.05f;
            for (int i = 0; i < n; i++) {
                float y0 = 0.02f + 0.94f * i / n, y1 = 0.02f + 0.94f * (i + 1) / n;
                float a0 = bandA(y0, centerY), a1 = bandA(y1, centerY);
                if (a0 < 0.01f && a1 < 0.01f) continue;
                float w0 = b.halfW(y0), w1 = b.halfW(y1);
                Vec3 l0 = b.at(y0, -w0, b.front(y0) + 0.04f), r0 = b.at(y0, w0, b.front(y0) + 0.04f);
                Vec3 l1 = b.at(y1, -w1, b.front(y1) + 0.04f), r1 = b.at(y1, w1, b.front(y1) + 0.04f);
                Vec3 m0 = b.at(y0, 0, b.front(y0) + 0.05f), m1 = b.at(y1, 0, b.front(y1) + 0.05f);
                int ce0 = Draw3.argb(0.30f * a0 * A, GOLD_LIGHT), ce1 = Draw3.argb(0.30f * a1 * A, GOLD_LIGHT);
                int ed0 = Draw3.argb(0.10f * a0 * A, GOLD), ed1 = Draw3.argb(0.10f * a1 * A, GOLD);
                Draw3.quad(L.HOT, l0, m0, m1, l1, ed0, ce0, ce1, ed1);
                Draw3.quad(L.HOT, m0, r0, r1, m1, ce0, ed0, ed1, ce1);
            }
        }
        // seams of light closing at fixed points: two lips meet, glint, fade; staggered round the body
        for (int i = 0; i < WOUNDS.length; i++) {
            float[] w = WOUNDS[i];
            float ph = Draw3.frac(time / 26f + i * 0.37f);
            if (ph > 0.8f) continue;
            float t = ph / 0.8f;
            float y = w[0];
            float x = w[1] * b.halfW(y);
            Vec3 p = b.at(y, x, b.front(y) + 0.06f);
            double tilt = Math.toRadians(w[2]);
            Vec3 along = b.side.scale(Math.cos(tilt)).add(0, Math.sin(tilt), 0).normalize();
            Vec3 across = b.side.scale(-Math.sin(tilt)).add(0, Math.cos(tilt), 0).normalize();
            float len = 0.11f * (1 - 0.3f * t);
            float gap = 0.05f * (1 - Draw3.smooth(t * 1.4f));
            float al = (t < 0.15f ? t / 0.15f : 1f) * (1 - Draw3.smooth((t - 0.6f) / 0.4f)) * A;
            for (int s = -1; s <= 1; s += 2) {
                Vec3 o = across.scale(s * gap);
                Draw3.ribbon(L.GLOW, p.add(o).subtract(along.scale(len)), p.add(o).add(along.scale(len)), 0.05f, 0.05f,
                        Draw3.argb(0.35f * al, GOLD), Draw3.argb(0.35f * al, GOLD));
                Draw3.ribbon(L.HOT, p.add(o).subtract(along.scale(len * 0.9f)), p.add(o).add(along.scale(len * 0.9f)), 0.016f, 0.016f,
                        Draw3.argb(0.65f * al, GOLD_LIGHT), Draw3.argb(0.65f * al, GOLD_LIGHT));
            }
            if (t > 0.45f && t < 0.75f) {
                float gl = (float) Math.sin((t - 0.45f) / 0.3f * Math.PI);
                Draw3.blob(L.HOT, p, 0.09f * gl, Draw3.argb(0.6f * gl * A, GOLD_LIGHT));
            }
        }
        // motes rising off the shoulders and head, evenly placed along the upper outline
        for (int i = 0; i < 10; i++) {
            float ph = Draw3.frac(time / 40f + i * 0.618f);
            float sx = (i / 9f) * 2 - 1;
            float y = 0.74f + 0.22f * (1 - Math.abs(sx));
            Vec3 start = b.at(y, sx * (b.halfW(y) + 0.02f), 0.02f);
            Vec3 p = start.add(0, ph * 0.9, 0).add(b.side.scale(sx * 0.12 * ph));
            float al = (float) Math.sin(ph * Math.PI) * A;
            Draw3.ribbon(L.HOT, p.subtract(0, 0.09, 0), p, 0.03f, 0.008f, Draw3.argb(0.0f, GOLD), Draw3.argb(0.55f * al, GOLD_LIGHT));
            Draw3.blob(L.GLOW, p, 0.06f, Draw3.argb(0.25f * al, GOLD));
        }
    }

    private static float bandA(float y, float center) {
        float d = Math.abs(y - center) / 0.11f;
        return d >= 1 ? 0 : (1 - d * d) * (1 - d * d);
    }
}
