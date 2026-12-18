package com.tylermessick.jjkcraft.client.shrine;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tylermessick.jjkcraft.move.shrine.Sr;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Malevolent Shrine's sky, drawn over the normal sky for players in range: a blood-red dome, darkest at the zenith and
 * brightest along the horizon, under nine bands of black cloud at fixed bearings that drift slowly round (torn at their
 * ends, lit red from beneath). No shader: vertex colours on a sphere around the camera.
 */
final class BloodSky {
    private BloodSky() {}

    private static VertexBuffer vb;
    static final float R = 90f;

    static void draw(RenderLevelStageEvent e, float fade, float seconds) {
        if (fade <= 0.01f) return;
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int az = 36;
        float[] el = {-30, -6, 4, 14, 30, 52, 90};
        int[] col = {0x1A0000, 0x4A0303, 0x7A0808, 0x5A0505, 0x3A0202, 0x220000, 0x120000};
        for (int i = 0; i < az; i++) {
            double a0 = Math.PI * 2 * i / az, a1 = Math.PI * 2 * (i + 1) / az;
            for (int j = 0; j < el.length - 1; j++) {
                v(b, a0, el[j], col[j], fade);
                v(b, a1, el[j], col[j], fade);
                v(b, a1, el[j + 1], col[j + 1], fade);
                v(b, a0, el[j + 1], col[j + 1], fade);
            }
        }
        // black cloud bands: long, torn at the ends, a red underside
        for (int c = 0; c < 9; c++) {
            double centre = c * 40 + seconds * 0.8 + Sr.hash(c * 7) * 12;
            double span = 34 + 14 * Sr.hash(c * 13);
            double elev = 12 + 30 * Sr.hash(c * 29);
            double thick = 4 + 5 * Sr.hash(c * 41);
            int seg = 14;
            for (int k = 0; k < seg; k++) {
                double t0 = k / (double) seg, t1 = (k + 1) / (double) seg;
                double w0 = Math.sin(Math.PI * t0) * (0.75 + 0.25 * Math.sin(t0 * 17 + c)), w1 = Math.sin(Math.PI * t1) * (0.75 + 0.25 * Math.sin(t1 * 17 + c));
                double b0 = Math.toRadians(centre + span * (t0 - 0.5)), b1 = Math.toRadians(centre + span * (t1 - 0.5));
                double lift0 = 3 * Math.sin(t0 * 5 + c), lift1 = 3 * Math.sin(t1 * 5 + c);
                float a = 0.92f * fade;
                // dark body
                vRaw(b, b0, elev + lift0 - thick * w0 * 0.4, 0x2A0303, a);
                vRaw(b, b1, elev + lift1 - thick * w1 * 0.4, 0x2A0303, a);
                vRaw(b, b1, elev + lift1 + thick * w1 * 0.6, 0x050000, a);
                vRaw(b, b0, elev + lift0 + thick * w0 * 0.6, 0x050000, a);
            }
        }
        MeshData md = b.build();
        if (md == null) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (vb == null) vb = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        vb.bind();
        vb.upload(md);
        vb.drawWithShader(new Matrix4f(e.getModelViewMatrix()), e.getProjectionMatrix(), GameRenderer.getPositionColorShader());
        VertexBuffer.unbind();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void v(BufferBuilder b, double az, float elDeg, int rgb, float a) {
        vRaw(b, az, elDeg, rgb, a);
    }

    private static void vRaw(BufferBuilder b, double az, double elDeg, int rgb, float a) {
        double el = Math.toRadians(Mth.clamp(elDeg, -89.9, 89.9));
        float x = (float) (Math.cos(az) * Math.cos(el) * R), y = (float) (Math.sin(el) * R), z = (float) (Math.sin(az) * Math.cos(el) * R);
        b.addVertex(x, y, z).setColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f, a);
    }
}
