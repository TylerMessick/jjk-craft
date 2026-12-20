package com.tylermessick.jjkcraft.client.sentencing;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.sentencing.Trial;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;

/**
 * Deadly Sentencing's interior (Design tab: a courtroom of white walls with Judgeman seated above). Inside the domain
 * the level's blocks are hidden and the court stands in their place: a polished floor of pale marble, a ring of tall
 * white walls (dark wood wainscot, a brass rail, pilasters, high windows of soft light, a cornice), a coffered ceiling
 * with a round light, the judge's bench raised ahead of the stands with its tall seat (Judgeman sits there, a real
 * entity), and a lectern at each stand. The court faces the trial's axis (from the trial state; until it arrives, the
 * caster's facing). Drawn opaque with depth after the solid blocks, so everyone in it is drawn in it.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class Courtroom {
    private Courtroom() {}

    public static final String INTERIOR = "jjkcraft:courtroom";
    static final float HEIGHT = 12.5f;
    private static VertexBuffer vb;
    private static Vec3 axis;
    private static long axisFor = Long.MIN_VALUE;
    /** Frames drawn (smoke diagnostics). */
    public static volatile int frames;

    public static boolean inside() {
        return Interiors.in(INTERIOR);
    }

    public static boolean hideTerrain() {
        return inside() && Interiors.fade(1f) > 0.5f;
    }

    /** The court's forward axis: the trial's, else the caster's facing when the court appeared. */
    static Vec3 axis() {
        var st = TrialClient.state;
        if (st != null) return new Vec3(st.ax(), 0, st.az()).normalize();
        long key = ClientDomainState.startTick ^ ClientDomainState.ownerEntityId;
        if (axis == null || axisFor != key) {
            Minecraft mc = Minecraft.getInstance();
            Entity o = mc.level == null ? null : mc.level.getEntity(ClientDomainState.ownerEntityId);
            Vec3 l = o == null ? new Vec3(0, 0, 1) : o.getLookAngle();
            l = new Vec3(l.x, 0, l.z);
            axis = l.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : l.normalize();
            axisFor = key;
        }
        return axis;
    }

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        if (!inside()) return;
        // once the level's blocks are hidden (LevelRendererMixin cancels the section layers, and with them the
        // AFTER_SOLID_BLOCKS stage) the court is drawn right after the sky; while it fades in, after the solid blocks
        var want = hideTerrain() ? RenderLevelStageEvent.Stage.AFTER_SKY : RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS;
        if (e.getStage() != want) return;
        float fade = Interiors.fade(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        if (fade <= 0.02f) return;
        Vec3 cam = e.getCamera().getPosition();
        Vec3 c = ClientDomainState.center;
        float r = Math.max(10f, ClientDomainState.radius - 0.4f);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        Geo g = new Geo(b, c.subtract(cam), axis(), fade);
        g.floor(r);
        g.walls(r);
        g.ceiling(r);
        g.bench();
        g.lecterns();
        MeshData mesh = b.build();
        if (mesh == null) return;
        if (vb == null) vb = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.disableCull();
        vb.bind();
        vb.upload(mesh);
        vb.drawWithShader(new Matrix4f(e.getModelViewMatrix()), e.getProjectionMatrix(), GameRenderer.getPositionColorShader());
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        frames++;
    }

    private static net.minecraft.client.resources.sounds.SoundInstance loop;

    @SubscribeEvent
    static void onTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!inside() || mc.player == null) return;
        if (loop == null || !mc.getSoundManager().isActive(loop)) {
            loop = new Hush();
            mc.getSoundManager().play(loop);
        }
    }

    /** The court's hush: a low room tone that plays while the court stands. */
    static final class Hush extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        Hush() {
            super(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(JjkCraft.id("domain.ds_ambience")),
                    net.minecraft.sounds.SoundSource.AMBIENT, net.minecraft.util.RandomSource.create());
            looping = true;
            volume = 0.6f;
            relative = true;
        }

        @Override
        public void tick() {
            if (!inside()) stop();
        }
    }

    /** Inside the court the fog is a warm white haze far off, not the world's. */
    @SubscribeEvent
    static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!inside()) return;
        float f = Interiors.fade((float) e.getPartialTick());
        e.setRed(Mth.lerp(f, e.getRed(), 0.93f));
        e.setGreen(Mth.lerp(f, e.getGreen(), 0.91f));
        e.setBlue(Mth.lerp(f, e.getBlue(), 0.86f));
    }

    @SubscribeEvent
    static void onFog(ViewportEvent.RenderFog e) {
        if (!inside() || Interiors.fade((float) e.getPartialTick()) < 0.5f) return;
        e.setNearPlaneDistance(30f);
        e.setFarPlaneDistance(90f);
        e.setCanceled(true);
    }

    /** Builds the court's quads in camera-relative coordinates; x = right of the axis, z = along it, y up. */
    static final class Geo {
        final BufferBuilder b;
        final Vec3 o, f, rt;
        final float fade;

        Geo(BufferBuilder b, Vec3 o, Vec3 axis, float fade) {
            this.b = b;
            this.o = o;
            this.f = axis;
            this.rt = new Vec3(-axis.z, 0, axis.x);
            this.fade = fade;
        }

        Vec3 p(double x, double y, double z) {
            return o.add(rt.scale(x)).add(0, y, 0).add(f.scale(z));
        }

        void v(Vec3 p, int rgb, float k) {
            float r = ((rgb >> 16) & 255) / 255f * k, g = ((rgb >> 8) & 255) / 255f * k, bl = (rgb & 255) / 255f * k;
            b.addVertex((float) p.x, (float) p.y, (float) p.z).setColor(Math.min(1, r), Math.min(1, g), Math.min(1, bl), 1f);
        }

        void quad(Vec3 a, Vec3 bb, Vec3 c, Vec3 d, int rgb, float k) {
            v(a, rgb, k); v(bb, rgb, k); v(c, rgb, k); v(d, rgb, k);
        }

        void quad4(Vec3 a, Vec3 bb, Vec3 c, Vec3 d, int rgb, float ka, float kb, float kc, float kd) {
            v(a, rgb, ka); v(bb, rgb, kb); v(c, rgb, kc); v(d, rgb, kd);
        }

        /** An axis-aligned (court frame) box with per-face light: top 1, sides by facing, bottom dim. */
        void box(double x0, double y0, double z0, double x1, double y1, double z1, int rgb) {
            quad(p(x0, y1, z0), p(x1, y1, z0), p(x1, y1, z1), p(x0, y1, z1), rgb, 1.0f);
            quad(p(x0, y0, z0), p(x0, y0, z1), p(x1, y0, z1), p(x1, y0, z0), rgb, 0.5f);
            quad(p(x0, y0, z0), p(x1, y0, z0), p(x1, y1, z0), p(x0, y1, z0), rgb, 0.86f);   // facing -z (toward the stands)
            quad(p(x0, y0, z1), p(x0, y1, z1), p(x1, y1, z1), p(x1, y0, z1), rgb, 0.62f);
            quad(p(x0, y0, z0), p(x0, y1, z0), p(x0, y1, z1), p(x0, y0, z1), rgb, 0.74f);
            quad(p(x1, y0, z0), p(x1, y0, z1), p(x1, y1, z1), p(x1, y1, z0), rgb, 0.78f);
        }

        void floor(float r) {
            double t = 2.0;
            int n = (int) Math.ceil(r / t);
            for (int i = -n; i < n; i++) {
                for (int j = -n; j < n; j++) {
                    double x0 = i * t, z0 = j * t, cx = x0 + t / 2, cz = z0 + t / 2;
                    if (cx * cx + cz * cz > (r - 0.6) * (r - 0.6)) continue;
                    boolean dark = ((i + j) & 1) == 0;
                    int col = dark ? 0xD3CCBD : 0xEDE8DC;
                    float d = (float) Math.sqrt(cx * cx + cz * cz) / r;
                    float k = 1.0f - 0.22f * d * d;
                    // a central aisle of indigo runner from the stands to the bench
                    if (Math.abs(cx) < 1.0 && cz > -Trial.STAND_BACK - 2 && cz < Trial.BENCH_AHEAD - 1) col = 0x3A3480;
                    double g = 0.06; // grout
                    quad(p(x0 + g, 0.003, z0 + g), p(x0 + g, 0.003, z0 + t - g), p(x0 + t - g, 0.003, z0 + t - g), p(x0 + t - g, 0.003, z0 + g), col, k);
                    quad(p(x0, 0.0, z0), p(x0, 0.0, z0 + t), p(x0 + t, 0.0, z0 + t), p(x0 + t, 0.0, z0), 0x9E9686, k);
                }
            }
            // a brass inlay ring under the stands and a seal in the middle of the floor
            ring(0, Trial.STAND_BACK + 1.6, 0.08, 0x8A7238, 1f, 40);
            ring(0, 1.1, 0.12, 0x8A7238, 1f, 24);
        }

        void ring(double cz, double rad, double w, int col, float k, int seg) {
            for (int s = 0; s < seg; s++) {
                double a0 = Math.PI * 2 * s / seg, a1 = Math.PI * 2 * (s + 1) / seg;
                Vec3 i0 = p(Math.cos(a0) * (rad - w), 0.006, cz + Math.sin(a0) * (rad - w)), o0 = p(Math.cos(a0) * (rad + w), 0.006, cz + Math.sin(a0) * (rad + w));
                Vec3 i1 = p(Math.cos(a1) * (rad - w), 0.006, cz + Math.sin(a1) * (rad - w)), o1 = p(Math.cos(a1) * (rad + w), 0.006, cz + Math.sin(a1) * (rad + w));
                quad(i0, i1, o1, o0, col, k);
            }
        }

        void walls(float r) {
            int seg = 48;
            double thick = 0.6;
            for (int s = 0; s < seg; s++) {
                double a0 = Math.PI * 2 * s / seg, a1 = Math.PI * 2 * (s + 1) / seg;
                double c0 = Math.cos(a0), s0 = Math.sin(a0), c1 = Math.cos(a1), s1 = Math.sin(a1);
                // light: walls ahead (behind the bench) are brightest, the ones behind the stands dimmer
                double mid = (a0 + a1) / 2;
                float k = 0.78f + 0.16f * (float) Math.sin(mid);
                wallBand(r, c0, s0, c1, s1, 0, 1.4, 0x3A2618, k);                 // wainscot
                wallBand(r - 0.05, c0, s0, c1, s1, 1.4, 1.62, 0x8A7238, k * 1.1f); // brass rail
                boolean window = s % 4 == 2;
                if (window) {
                    wallBand(r, c0, s0, c1, s1, 1.62, 6.8, 0xEDE8DC, k);
                    wallBand(r + 0.25, c0, s0, c1, s1, 6.8, 10.0, 0xFFF6DC, 1.15f);  // a tall window of soft light, set back
                    wallBand(r, c0, s0, c1, s1, 10.0, HEIGHT, 0xEDE8DC, k);
                    // the window's reveal (its depth)
                    reveal(r, c0, s0, 6.8, 10.0, k);
                    reveal(r, c1, s1, 6.8, 10.0, k);
                } else {
                    wallBand(r, c0, s0, c1, s1, 1.62, HEIGHT, 0xEDE8DC, k);
                }
                if (s % 4 == 0) pilaster(r, a0, k);
                wallBand(r - 0.35, c0, s0, c1, s1, 10.8, 11.25, 0xD8D2C4, k * 0.9f);  // cornice
                // the wall's top, toward the ceiling (thickness)
                quad(p(c0 * r, HEIGHT, s0 * r), p(c1 * r, HEIGHT, s1 * r), p(c1 * (r + thick), HEIGHT, s1 * (r + thick)), p(c0 * (r + thick), HEIGHT, s0 * (r + thick)), 0xEDE8DC, 0.9f);
            }
        }

        void wallBand(double r, double c0, double s0, double c1, double s1, double y0, double y1, int col, float k) {
            float top = Math.min(1.1f, k * (1.0f + 0.06f * (float) (y1 / HEIGHT))), bot = k * 0.92f;
            quad4(p(c0 * r, y0, s0 * r), p(c0 * r, y1, s0 * r), p(c1 * r, y1, s1 * r), p(c1 * r, y0, s1 * r), col, bot, top, top, bot);
        }

        void reveal(double r, double c, double s, double y0, double y1, float k) {
            quad(p(c * r, y0, s * r), p(c * (r + 0.25), y0, s * (r + 0.25)), p(c * (r + 0.25), y1, s * (r + 0.25)), p(c * r, y1, s * r), 0xD8D2C4, k * 0.8f);
        }

        void pilaster(double r, double a, float k) {
            double w = 0.35;
            double c = Math.cos(a), s = Math.sin(a), tx = -s, tz = c;
            double ri = r - 0.3;
            Vec3 l0 = p(c * ri + tx * w, 1.62, s * ri + tz * w), r0 = p(c * ri - tx * w, 1.62, s * ri - tz * w);
            Vec3 l1 = p(c * ri + tx * w, 10.8, s * ri + tz * w), r1 = p(c * ri - tx * w, 10.8, s * ri - tz * w);
            quad(l0, l1, r1, r0, 0xF4F0E6, k * 1.05f);
            quad(l0, p(c * r + tx * w, 1.62, s * r + tz * w), p(c * r + tx * w, 10.8, s * r + tz * w), l1, 0xD8D2C4, k * 0.8f);
            quad(r0, r1, p(c * r - tx * w, 10.8, s * r - tz * w), p(c * r - tx * w, 1.62, s * r - tz * w), 0xD8D2C4, k * 0.8f);
        }

        void ceiling(float r) {
            double y = HEIGHT;
            int seg = 48;
            for (int s = 0; s < seg; s++) {
                double a0 = Math.PI * 2 * s / seg, a1 = Math.PI * 2 * (s + 1) / seg;
                for (int ring = 0; ring < 4; ring++) {
                    double r0 = 3.0 + (r - 3.0) * ring / 4, r1 = 3.0 + (r - 3.0) * (ring + 1) / 4;
                    int col = (s + ring) % 2 == 0 ? 0xF2EEE4 : 0xE4DED0;
                    quad(p(Math.cos(a0) * r0, y, Math.sin(a0) * r0), p(Math.cos(a1) * r0, y, Math.sin(a1) * r0),
                            p(Math.cos(a1) * r1, y, Math.sin(a1) * r1), p(Math.cos(a0) * r1, y, Math.sin(a0) * r1), col, 0.85f);
                }
                // the round light in the middle
                quad(p(0, y - 0.01, 0), p(Math.cos(a0) * 3.0, y - 0.01, Math.sin(a0) * 3.0), p(Math.cos(a1) * 3.0, y - 0.01, Math.sin(a1) * 3.0),
                        p(0, y - 0.01, 0), 0xFFF8E4, 1.15f);
            }
            // beams: radial and one ring
            for (int s = 0; s < 12; s++) {
                double a = Math.PI * 2 * s / 12, c = Math.cos(a), sn = Math.sin(a), tx = -sn * 0.25, tz = c * 0.25;
                quad(p(c * 3 + tx, y - 0.4, sn * 3 + tz), p(c * r + tx, y - 0.4, sn * r + tz), p(c * r - tx, y - 0.4, sn * r - tz),
                        p(c * 3 - tx, y - 0.4, sn * 3 - tz), 0xD8D2C4, 0.8f);
            }
        }

        void bench() {
            double z = Trial.BENCH_AHEAD;
            // the dais: two steps up to the bench
            box(-5.5, 0, z - 1.8, 5.5, 0.4, z + 3.0, 0x3A2618);
            box(-4.8, 0.4, z - 1.2, 4.8, 0.8, z + 3.0, 0x2E1C12);
            // the bench: a tall dark wood front with a parchment panel and brass trims, a broad top
            box(-4.2, 0.8, z - 1.0, 4.2, 3.4, z + 0.4, 0x2E1C12);
            box(-4.5, 3.4, z - 1.3, 4.5, 3.62, z + 0.6, 0x8A7238);
            box(-1.6, 1.3, z - 1.06, 1.6, 2.9, z - 1.0, 0xE8D9A8);
            // the balance on the panel: beam, post and pans, in brass
            box(-1.0, 2.45, z - 1.1, 1.0, 2.55, z - 1.06, 0x6E5A2E);
            box(-0.06, 1.55, z - 1.1, 0.06, 2.6, z - 1.06, 0x6E5A2E);
            box(-1.1, 1.9, z - 1.1, -0.6, 2.0, z - 1.06, 0x6E5A2E);
            box(0.6, 1.9, z - 1.1, 1.1, 2.0, z - 1.06, 0x6E5A2E);
            for (int k = -3; k <= 3; k++) if (Math.abs(k) >= 2) box(k * 1.2 - 0.08, 1.0, z - 1.08, k * 1.2 + 0.08, 3.3, z - 1.0, 0x6E5A2E);
            // the judge's seat behind: a tall back of dark wood with an indigo cushion and a brass crest
            box(-1.6, 0.8, z + 1.0, 1.6, 2.2, z + 2.2, 0x241812);
            box(-1.4, 2.2, z + 1.2, 1.4, 2.5, z + 2.0, 0x3A3480);
            box(-1.8, 2.2, z + 2.0, 1.8, 7.4, z + 2.5, 0x241812);
            box(-1.2, 7.4, z + 2.05, 1.2, 8.0, z + 2.45, 0x8A7238);
            box(-0.3, 8.0, z + 2.1, 0.3, 8.6, z + 2.4, 0x8A7238);
            box(-1.4, 2.6, z + 1.95, 1.4, 7.0, z + 2.0, 0x3A3480);
        }

        void lecterns() {
            double z = -Trial.STAND_BACK + 1.1;
            for (int sd = -1; sd <= 1; sd += 2) {
                double x = sd * Trial.STAND_SIDE;
                box(x - 0.6, 0, z - 0.3, x + 0.6, 1.05, z + 0.3, 0x3A2618);
                box(x - 0.7, 1.05, z - 0.4, x + 0.7, 1.2, z + 0.45, 0x8A7238);
                box(x - 0.5, 0.2, z - 0.32, x + 0.5, 0.9, z - 0.3, sd > 0 ? 0x3A3480 : 0x6E5A2E);
            }
            // the rail between the floor and the stands' gallery behind them
            double zr = -Trial.STAND_BACK - 2.2;
            box(-6, 0.9, zr - 0.08, 6, 1.05, zr + 0.08, 0x8A7238);
            for (int k = -6; k <= 6; k += 2) box(k - 0.07, 0, zr - 0.07, k + 0.07, 0.9, zr + 0.07, 0x3A2618);
        }
    }
}
