package com.tylermessick.jjkcraft.client.shrine;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tylermessick.jjkcraft.cinematic.CinematicData;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.move.shrine.Sr;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * Malevolent Shrine's expansion cinematic, "cracks" cue: red cracks race out across the terrain from the caster, sixteen
 * spokes at even bearings that fork once, each jagged at fixed seeded kinks and laid on the ground's surface. They run
 * out over the cue's "over" seconds, hold, and fade with the cinematic's end.
 */
final class Cracks {
    private Cracks() {}

    private static VertexBuffer vb;
    private static Vec3 origin;
    private static CinematicData seen;

    static void draw(RenderLevelStageEvent e, float partial) {
        CinematicData d = CinematicDirector.data();
        if (d == null || !d.id().equals("domain_malevolent_shrine")) {
            seen = null;
            return;
        }
        JsonObject cue = null;
        for (JsonObject k : d.vfx()) if ("cracks".equals(k.get("preset").getAsString())) cue = k;
        if (cue == null) return;
        Entity caster = CinematicDirector.caster();
        if (d != seen) {
            seen = d;
            origin = caster != null ? caster.position() : null;
        }
        if (origin == null) return;
        float t = CinematicDirector.time(partial);
        float t0 = cue.get("t").getAsFloat(), over = cue.has("over") ? cue.get("over").getAsFloat() : 0.7f;
        float run = Mth.clamp((t - t0) / over, 0, 1);
        if (run <= 0) return;
        float alpha = Mth.clamp((d.length() - t) / 0.6f, 0, 1);
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = e.getCamera().getPosition();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float R = 40f;
        for (int s = 0; s < 16; s++) {
            double th = Math.PI * 2 * s / 16 + 0.07;
            spoke(b, mc, cam, th, s * 17, R * (0.75f + 0.25f * Sr.hash(s)), run, alpha, 0.16f);
            // one fork off each spoke, half way out
            spoke(b, mc, cam, th + (s % 2 == 0 ? 0.32 : -0.32), s * 17 + 5, R * 0.42f, Mth.clamp((run - 0.45f) / 0.55f, 0, 1), alpha * 0.8f, 0.1f, 0.48 * R);
        }
        MeshData md = b.build();
        if (md == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        if (vb == null) vb = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
        vb.bind();
        vb.upload(md);
        vb.drawWithShader(new Matrix4f(e.getModelViewMatrix()), e.getProjectionMatrix(), GameRenderer.getPositionColorShader());
        VertexBuffer.unbind();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void spoke(BufferBuilder b, Minecraft mc, Vec3 cam, double th, int seed, float len, float run, float alpha, float w) {
        spoke(b, mc, cam, th, seed, len, run, alpha, w, 0.6);
    }

    private static void spoke(BufferBuilder b, Minecraft mc, Vec3 cam, double th, int seed, float len, float run, float alpha, float w, double start) {
        if (run <= 0 || mc.level == null) return;
        int n = 18;
        Vec3 prev = null;
        for (int i = 0; i <= n; i++) {
            double r = start + (len - start) * i / n;
            if (r > start + (len - start) * run) break;
            double jig = (Sr.hash(seed * 31 + i) - 0.5) * 0.22;
            double x = origin.x + Math.cos(th + jig) * r, z = origin.z + Math.sin(th + jig) * r;
            int h = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
            if (Math.abs(h - origin.y) > 12) h = (int) Math.round(origin.y);
            Vec3 p = new Vec3(x, h + 0.03, z);
            if (prev != null) {
                float k = 1 - (float) i / n;
                Vec3 dir = p.subtract(prev);
                Vec3 side = new Vec3(-dir.z, 0, dir.x).normalize().scale(w * (0.4 + 0.6 * k));
                float a = alpha * (0.55f + 0.45f * k);
                quad(b, prev.subtract(cam), p.subtract(cam), side.scale(2.2), 0.55f, 0.02f, 0.03f, a * 0.5f);
                quad(b, prev.subtract(cam), p.subtract(cam), side, 1.0f, 0.16f, 0.22f, a);
            }
            prev = p;
        }
    }

    private static void quad(BufferBuilder b, Vec3 a, Vec3 c, Vec3 side, float r, float g, float bl, float al) {
        b.addVertex((float) (a.x - side.x), (float) a.y, (float) (a.z - side.z)).setColor(r, g, bl, al);
        b.addVertex((float) (a.x + side.x), (float) a.y, (float) (a.z + side.z)).setColor(r, g, bl, al);
        b.addVertex((float) (c.x + side.x), (float) c.y, (float) (c.z + side.z)).setColor(r, g, bl, al);
        b.addVertex((float) (c.x - side.x), (float) c.y, (float) (c.z - side.z)).setColor(r, g, bl, al);
    }
}
