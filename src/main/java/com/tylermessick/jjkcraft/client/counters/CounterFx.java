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
            List<SpellFx> mine = new ArrayList<>();
            Map<Integer, Float> boost = new HashMap<>();
            for (Entity en : mc.level.entitiesForRendering()) {
                if (en instanceof SpellFx fx && isMine(fx.kind())) {
                    mine.add(fx);
                    if (fx.kind().equals("amp_null")) boost.merge(fx.followId(), Math.max(0f, 1f - (fx.tickCount + partial) / 12f), Math::max);
                }
            }
            for (Player pl : mc.level.players()) {
                TrackedState ts = ClientNet.tracked(pl.getId());
                int flags = ts == null ? 0 : ts.flags();
                Trans tr = TRANS.computeIfAbsent(pl.getId(), k -> new Trans());
                boolean sd = (flags & TrackedState.SIMPLE_DOMAIN) != 0, amp = (flags & TrackedState.AMPLIFICATION) != 0,
                        rct = (flags & TrackedState.RCT) != 0;
                if (sd != tr.sd) { tr.sd = sd; tr.sdAt = time; }
                if (amp != tr.amp) { tr.amp = amp; tr.ampAt = time; }
                if (rct != tr.rct) { tr.rct = rct; tr.rctAt = time; }
                boolean fpSelf = pl == mc.getCameraEntity() && !cam.isDetached();
                boolean cine = CinematicDirector.active();
                float sdAge = time - tr.sdAt;
                if (sd || sdAge < 7) simpleDomain(mc, pl, partial, time, sd ? Math.min(1f, sdAge / 7f) : 1f, sd ? 1f : 1f - sdAge / 7f, sdAge);
                float ampAge = time - tr.ampAt;
                if (!fpSelf && !cine && (amp || ampAge < 6)) amplification(pl, partial, time, amp ? Draw3.ease(ampAge / 9f) : 1f, amp ? 1f : 1f - ampAge / 6f,
                        boost.getOrDefault(pl.getId(), 0f));
                float rctAge = time - tr.rctAt;
                if (!fpSelf && !cine && (rct || rctAge < 8)) rctGlow(pl, partial, time, rct ? Draw3.ease(rctAge / 6f) : 1f - rctAge / 8f);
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
        // 3b. a slow vortex inside the circle: three streaks of wind-like energy riding just over the ground,
        // circling the user at different radii and heights, bright at the head and trailing off
        for (int k = 0; k < 3; k++) {
            double head = time * (0.05 + 0.012 * k) + k * 2.1;
            float rad = R * (0.5f + 0.14f * k), lift = 0.1f + 0.1f * k;
            double span = Math.toRadians(70 + 15 * k);
            int n = 14;
            List<Vec3> pts = new ArrayList<>();
            float[] w = new float[n + 1];
            int[] cl = new int[n + 1], ch = new int[n + 1];
            for (int q = 0; q <= n; q++) {
                float u = q / (float) n; // 0 tail .. 1 head
                double a = head - span * (1 - u);
                float rq = rad + 0.08f * Mth.sin(u * 3f + time * 0.1f);
                pts.add(onGround(level, feet, y0, a, rq, lift * (0.6f + 0.4f * u)));
                w[q] = 0.03f + 0.09f * u * (1 - 0.4f * u);
                cl[q] = Draw3.argb(0.30f * u * A, SD_MID);
                ch[q] = Draw3.argb(0.42f * u * u * A, SD_LIGHT);
            }
            Draw3.strip(L.GLOW, pts, scaleAll(w, 2.4f), cl);
            Draw3.strip(L.HOT, pts, w, ch);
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
        // 5. a low curtain of light standing on the edge: brightest at the ground, fading upward, with striations
        // of energy climbing it; taller toward intruders. Four rows so the striations can move up the sheet.
        final int rows = 4;
        for (int j = 0; j < NS; j++) {
            double a0 = j * Math.PI * 2 / NS, a1 = (j + 1) * Math.PI * 2 / NS;
            float hgt0 = curtain(a0, time, inside) * Math.min(1f, open * 1.4f), hgt1 = curtain(a1, time, inside) * Math.min(1f, open * 1.4f);
            Vec3 e0 = outward(g[NR][j], feet, -0.02), e1 = outward(g[NR][j + 1], feet, -0.02);
            for (int r = 0; r < rows; r++) {
                float v0 = r / (float) rows, v1 = (r + 1) / (float) rows;
                int ca = curtainColor(a0, v0, time, A), cb = curtainColor(a1, v0, time, A);
                int cc = curtainColor(a1, v1, time, A), cd = curtainColor(a0, v1, time, A);
                Vec3 p00 = e0.add(0, hgt0 * v0, 0), p10 = e1.add(0, hgt1 * v0, 0), p11 = e1.add(0, hgt1 * v1, 0), p01 = e0.add(0, hgt0 * v1, 0);
                Draw3.quad(L.GLOW, p00, p10, p11, p01, ca, cb, cc, cd);
                if (r < 2) Draw3.quad(L.HOT, p00, p10, p11, p01, hotOf(ca, v0), hotOf(cb, v0), hotOf(cc, v1), hotOf(cd, v1));
            }
        }
        // 6. energy rising off the edge: soft tongues of light evenly round the circle, each swaying as it climbs,
        // widest a little above the ground, thinning to nothing at the tip, with brightness running up it
        int streams = 20;
        for (int k = 0; k < streams; k++) {
            double a = k * Math.PI * 2 / streams + time * 0.004;
            float ph = Draw3.frac(time / 46f + k * 0.618f);
            float life = (float) Math.sin(ph * Math.PI);
            float tall = (0.45f + 0.35f * (((k * 7) % 5) / 4f)) * (0.6f + 0.4f * life) * Math.min(1f, open * 1.4f);
            Vec3 base = onGround(level, feet, y0, a, R - 0.03f, 0.0f);
            Vec3 tangent = new Vec3(-Math.sin(a), 0, Math.cos(a));
            Vec3 inward = new Vec3(-Math.cos(a), 0, -Math.sin(a));
            Vec3 prev = base;
            int segsN = 6;
            for (int q = 1; q <= segsN; q++) {
                float u = q / (float) segsN, u0 = (q - 1) / (float) segsN;
                double sway = 0.07 * Math.sin(u * 4.5 + time * 0.21 + k * 1.3) * u;
                Vec3 p = base.add(0, tall * u, 0).add(tangent.scale(sway)).add(inward.scale(0.06 * u * u));
                float wA = width(u0) * 0.22f, wB = width(u) * 0.22f;
                float run0 = 0.65f + 0.35f * Mth.sin(u0 * 9f - time * 0.45f + k), run1 = 0.65f + 0.35f * Mth.sin(u * 9f - time * 0.45f + k);
                float al0 = alphaUp(u0) * life * A, al1 = alphaUp(u) * life * A;
                Draw3.ribbon(L.GLOW, prev, p, wA, wB, Draw3.argb(0.32f * al0, SD_MID), Draw3.argb(0.32f * al1, SD_MID));
                Draw3.ribbon(L.HOT, prev, p, wA * 0.32f, wB * 0.32f, Draw3.argb(0.5f * al0 * run0, SD_LIGHT), Draw3.argb(0.5f * al1 * run1, SD_LIGHT));
                prev = p;
            }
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

    /** Curtain colour at angle a, height fraction v: strong at the foot, fading up, striations climbing. */
    private static int curtainColor(double a, float v, float time, float A) {
        float fall = (1 - v) * (1 - v);
        float stria = 0.55f + 0.45f * (float) Math.pow(0.5 + 0.5 * Math.sin(a * 22 + Math.sin(a * 5) * 2), 3)
                * (0.6f + 0.4f * Mth.sin(v * 8f - time * 0.35f + (float) a * 3));
        return Draw3.argb(0.46f * fall * stria * A, Draw3.lerp(SD_MID, SD_DEEP, v));
    }

    /** The hot inner sheet of the curtain: only its lower part, light colour, a share of the glow's alpha. */
    private static int hotOf(int glow, float v) {
        float a = ((glow >>> 24) & 255) / 255f;
        return Draw3.argb(a * 0.55f * (1 - v), SD_LIGHT);
    }

    /** A rising tongue's width along it: swelling just above the ground, thinning to a point. */
    private static float width(float u) {
        return (float) (Math.sin(Math.min(1, u * 1.6 + 0.15) * Math.PI * 0.5 + 0.2) * (1 - u * 0.85));
    }

    /** A rising tongue's alpha along it: fading in off the ground and out toward the tip. */
    private static float alphaUp(float u) {
        return Mth.clamp(u / 0.18f + 0.25f, 0f, 1f) * (1 - Draw3.smooth((u - 0.45f) / 0.55f));
    }

    private static float[] scaleAll(float[] w, float k) {
        float[] o = new float[w.length];
        for (int i = 0; i < w.length; i++) o[i] = w[i] * k;
        return o;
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
        float h = 0.62f + 0.12f * Mth.sin((float) (a * 5 + time * 0.12)) + 0.06f * Mth.sin((float) (a * 11 - time * 0.2));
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

    // ================================================================ the body's bones (shared by Amplification and RCT)

    /** A limb segment as drawn: ends, half width, half depth. */
    record Seg(Vec3 a, Vec3 b, float half, float depth, String part) {}

    /**
     * The body's limbs this frame: Epic Fight's animated bones when the player has a biped patch (stances, walking and
     * casts are followed exactly), else a standing figure turned with the body.
     */
    static List<Seg> segs(Player pl, float partial) {
        var bones = com.tylermessick.jjkcraft.anim.EfRig.bones(pl, partial);
        List<Seg> out = new ArrayList<>();
        if (bones != null) {
            for (var b : bones) out.add(new Seg(b.a(), b.b(), b.half(), b.depth(), b.part()));
            return out;
        }
        Vec3 base = pl.getPosition(partial);
        float h = pl.getBbHeight() / 1.8f;
        double yaw = Math.toRadians(Mth.rotLerp(partial, pl.yBodyRotO, pl.yBodyRot));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        // same order as EfRig: legs right then left, torso, chest, head, arms right then left
        for (int s = 1; s >= -1; s -= 2) {
            Vec3 hip = base.add(right.scale(0.125 * s)).add(0, 0.75 * h, 0), knee = hip.add(0, -0.375 * h, 0);
            out.add(new Seg(hip, knee, 0.135f, 0.135f, "leg"));
            out.add(new Seg(knee, base.add(right.scale(0.125 * s)), 0.13f, 0.13f, "leg"));
        }
        out.add(new Seg(base.add(0, 0.8 * h, 0), base.add(0, 1.1 * h, 0), 0.25f, 0.13f, "torso"));
        out.add(new Seg(base.add(0, 1.1 * h, 0), base.add(0, 1.5 * h, 0), 0.26f, 0.14f, "torso"));
        out.add(new Seg(base.add(0, 1.5 * h, 0), base.add(0, 2.0 * h, 0), 0.26f, 0.26f, "head"));
        for (int s = 1; s >= -1; s -= 2) {
            Vec3 sh = base.add(right.scale(0.375 * s)).add(0, 1.36 * h, 0), el = sh.add(right.scale(0.03 * s)).add(0, -0.3 * h, 0);
            out.add(new Seg(sh, el, 0.13f, 0.13f, "arm"));
            out.add(new Seg(el, el.add(right.scale(0.02 * s)).add(0, -0.32 * h, 0), 0.125f, 0.125f, "arm"));
        }
        return out;
    }

    @FunctionalInterface
    interface Tint {
        /** Colour at a point of the wrap; {@code across} is 0 on the bone's axis and 1 at the band's outer edge. */
        int at(Vec3 p, float across);
    }

    /**
     * Wraps one limb as the camera sees it: bands across the bone from {@code inner} to {@code outer} on both sides
     * (and the middle too when {@code fill}), pushed {@code push} toward the camera, extended past each end by
     * {@code cap} so neighbouring limbs overlap at the joints. Coloured per vertex by {@code tint}.
     */
    static void wrap(L l, Seg s, float inner, float outer, float push, float cap, boolean fill, Tint tint) {
        Vec3 dir = s.b().subtract(s.a());
        double len = dir.length();
        if (len < 1e-4) return;
        dir = dir.scale(1 / len);
        Vec3 a = s.a().subtract(dir.scale(cap)), b = s.b().add(dir.scale(cap));
        Vec3 mid = a.add(b).scale(0.5);
        Vec3 toCam = Draw3.cam.subtract(mid);
        Vec3 side = dir.cross(toCam);
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize();
        Vec3 fwd = toCam.normalize().scale(push);
        int n = 4;
        float[] xs = fill ? new float[]{-outer, -inner, inner, outer} : new float[]{-outer, -inner, Float.NaN, inner, outer};
        for (int k = 0; k < n; k++) {
            Vec3 p0 = a.add(b.subtract(a).scale(k / (double) n)).add(fwd), p1 = a.add(b.subtract(a).scale((k + 1) / (double) n)).add(fwd);
            for (int q = 0; q + 1 < xs.length; q++) {
                float x0 = xs[q], x1 = xs[q + 1];
                if (Float.isNaN(x0) || Float.isNaN(x1)) continue;
                Vec3 q00 = p0.add(side.scale(x0)), q01 = p0.add(side.scale(x1)), q11 = p1.add(side.scale(x1)), q10 = p1.add(side.scale(x0));
                float f0 = Math.abs(x0) / outer, f1 = Math.abs(x1) / outer;
                Draw3.quad(l, q00, q01, q11, q10, tint.at(q00, f0), tint.at(q01, f1), tint.at(q11, f1), tint.at(q10, f0));
            }
        }
    }

    /** The rim across the top of the head (the limb rims only run down its sides). */
    static void crown(Seg s, float cap, float pad, float width, int c) {
        Vec3 dir = s.b().subtract(s.a());
        if (dir.lengthSqr() < 1e-8) return;
        dir = dir.normalize();
        Vec3 top = s.b().add(dir.scale(cap));
        Vec3 side = dir.cross(Draw3.cam.subtract(top));
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize().scale(s.half() + pad);
        Draw3.ribbon(L.HOT, top.subtract(side), top.add(side), width, width, c, c);
    }

    // ================================================================ Domain Amplification

    static void amplification(Player pl, float partial, float time, float coat, float alive, float boost) {
        if (alive <= 0) return;
        float A = Draw3.smooth(alive);
        double feet = pl.getPosition(partial).y, h = pl.getBbHeight();
        // the coat climbs from the feet when it starts
        float upTo = coat >= 1 ? 9f : coat * 1.15f;
        for (Seg s : segs(pl, partial)) {
            Tint cover = (p, across) -> {
                float y = (float) ((p.y - feet) / h);
                if (y > upTo) return 0;
                float flow = 0.78f + 0.22f * Mth.sin(y * 13f - time * 0.17f);
                // thicker at the outline (where the film is seen edge-on), thinner over the middle
                float al = Mth.lerp(across, 0.30f, 0.62f) * flow;
                return Draw3.argb(al * A, Draw3.lerp(AMP_DEEP, AMP_INK, across));
            };
            Tint haze = (p, across) -> {
                float y = (float) ((p.y - feet) / h);
                if (y > upTo) return 0;
                float al = (1 - Draw3.smooth((across - 0.55f) / 0.45f)) * 0.42f * (0.8f + 0.2f * Mth.sin(y * 7f - time * 0.12f));
                return Draw3.argb(al * A * (1 + boost), AMP_HAZE);
            };
            Tint rim = (p, across) -> {
                float y = (float) ((p.y - feet) / h);
                if (y > upTo) return 0;
                float pulse = 0.7f + 0.3f * Mth.sin(y * 9f - time * 0.3f);
                return Draw3.argb((across > 0.99f ? 0f : 0.62f) * pulse * A * (1 + 1.2f * boost), AMP_RIM);
            };
            float cap = s.part().equals("head") ? 0.05f : 0.06f;
            wrap(L.GLOW, s, s.half() + 0.01f, s.half() + 0.2f, 0f, cap + 0.06f, false, haze);
            wrap(L.INK, s, s.half() * 0.5f, s.half() + 0.035f, s.depth() + 0.025f, cap, true, cover);
            wrap(L.HOT, s, s.half() + 0.028f, s.half() + 0.046f, 0f, cap, false, rim);
            if (s.part().equals("head") && upTo > 1.0f) crown(s, cap, 0.037f, 0.018f, Draw3.argb(0.62f * A * (1 + 1.2f * boost), AMP_RIM));
        }
        // coating on: the leading edge glows where the film is still climbing
        if (coat < 1) {
            Body b = new Body(pl, partial, Draw3.cam);
            float y = Math.min(0.97f, upTo);
            float w = b.halfW(y) + 0.06f;
            Draw3.ribbon(L.HOT, b.at(y, -w, b.front(y) + 0.06f), b.at(y, w, b.front(y) + 0.06f), 0.05f, 0.05f,
                    Draw3.argb(0.6f * (1 - coat), AMP_RIM), Draw3.argb(0.6f * (1 - coat), AMP_RIM));
        }
    }

    // ================================================================ Reverse Cursed Technique

    /** Wound anchors: bone index part, position along it, offset across (fraction of half width), seam tilt degrees. */
    private static final float[][] WOUNDS = {{5, 0.45f, -0.45f, 35}, {4, 0.55f, 0.4f, -20}, {7, 0.5f, 0f, 70}, {0, 0.5f, 0.2f, 10},
            {9, 0.55f, 0f, -60}, {3, 0.4f, -0.1f, 40}};

    /** Smoke diagnostics: the last frame's RCT glow strength and how many limbs it wrapped. */
    public static volatile float lastRctK = -1;
    public static volatile int lastRctSegs = -1;

    static void rctGlow(Player pl, float partial, float time, float k) {
        lastRctK = k;
        if (k <= 0) return;
        float A = Draw3.smooth(k);
        double feet = pl.getPosition(partial).y, h = pl.getBbHeight();
        List<Seg> segs = segs(pl, partial);
        lastRctSegs = segs.size();
        float breathe = 0.8f + 0.2f * Mth.sin(time * 0.2f);
        // two soft bands of light climbing the body, half a cycle apart
        float c1 = Draw3.frac(time / 34f) * 1.2f - 0.1f, c2 = Draw3.frac(time / 34f + 0.5f) * 1.2f - 0.1f;
        for (Seg s : segs) {
            Tint halo = (p, across) -> Draw3.argb((1 - Draw3.smooth((across - 0.5f) / 0.5f)) * 0.42f * breathe * A, GOLD);
            Tint rim = (p, across) -> Draw3.argb((across > 0.99f ? 0f : 0.42f) * breathe * A, GOLD_LIGHT);
            Tint bands = (p, across) -> {
                float y = (float) ((p.y - feet) / h);
                float b = Math.max(bandA(y, c1), bandA(y, c2));
                return Draw3.argb(b * (0.52f - 0.24f * across) * A, Draw3.lerp(GOLD_LIGHT, GOLD, across));
            };
            wrap(L.GLOW, s, s.half(), s.half() + 0.17f, 0f, 0.1f, false, halo);
            wrap(L.HOT, s, s.half() + 0.01f, s.half() + 0.03f, 0f, 0.06f, false, rim);
            wrap(L.HOT, s, 0.0f, s.half() + 0.02f, s.depth() + 0.03f, 0.04f, true, bands);
            if (s.part().equals("head")) crown(s, 0.06f, 0.02f, 0.02f, Draw3.argb(0.42f * breathe * A, GOLD_LIGHT));
        }
        // seams of light closing at fixed places on the body: two lips meet, glint, fade; staggered
        Vec3 view = Draw3.cam;
        for (int i = 0; i < WOUNDS.length; i++) {
            float[] w = WOUNDS[i];
            int bi = (int) w[0];
            if (bi >= segs.size()) continue;
            Seg s = segs.get(bi);
            float ph = Draw3.frac(time / 26f + i * 0.37f);
            if (ph > 0.8f) continue;
            float t = ph / 0.8f;
            Vec3 dir = s.b().subtract(s.a());
            Vec3 at = s.a().add(dir.scale(w[1]));
            Vec3 toCam = view.subtract(at).normalize();
            Vec3 side = dir.cross(toCam);
            if (side.lengthSqr() < 1e-8) continue;
            side = side.normalize();
            Vec3 axis = dir.normalize();
            Vec3 p = at.add(side.scale(w[2] * s.half())).add(toCam.scale(s.depth() + 0.05f));
            double tilt = Math.toRadians(w[3]);
            Vec3 along = side.scale(Math.cos(tilt)).add(axis.scale(Math.sin(tilt))).normalize();
            Vec3 across = side.scale(-Math.sin(tilt)).add(axis.scale(Math.cos(tilt))).normalize();
            float len = 0.09f * (1 - 0.3f * t);
            float gap = 0.045f * (1 - Draw3.smooth(t * 1.4f));
            float al = (t < 0.15f ? t / 0.15f : 1f) * (1 - Draw3.smooth((t - 0.6f) / 0.4f)) * A;
            for (int sg = -1; sg <= 1; sg += 2) {
                Vec3 o = across.scale(sg * gap);
                Draw3.ribbon(L.GLOW, p.add(o).subtract(along.scale(len)), p.add(o).add(along.scale(len)), 0.05f, 0.05f,
                        Draw3.argb(0.35f * al, GOLD), Draw3.argb(0.35f * al, GOLD));
                Draw3.ribbon(L.HOT, p.add(o).subtract(along.scale(len * 0.9f)), p.add(o).add(along.scale(len * 0.9f)), 0.016f, 0.016f,
                        Draw3.argb(0.7f * al, GOLD_LIGHT), Draw3.argb(0.7f * al, GOLD_LIGHT));
            }
            if (t > 0.45f && t < 0.75f) {
                float gl = (float) Math.sin((t - 0.45f) / 0.3f * Math.PI);
                Draw3.blob(L.HOT, p, 0.08f * gl, Draw3.argb(0.6f * gl * A, GOLD_LIGHT));
            }
        }
        // motes rising off the shoulders and the crown
        int[] from = {7, 9, 6};
        for (int i = 0; i < 9; i++) {
            int bi = from[i % 3];
            if (bi >= segs.size()) continue;
            Seg s = segs.get(bi);
            Vec3 start = bi == 6 ? s.b() : s.a();
            float ph = Draw3.frac(time / 40f + i * 0.618f);
            double sway = 0.08 * Math.sin(i * 2.3 + ph * 3);
            Vec3 p = start.add(sway, 0.1 + ph * 0.85, 0.08 * Math.cos(i * 1.7 + ph * 3));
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
