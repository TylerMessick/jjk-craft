package com.tylermessick.jjkcraft.client.fx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.net.S2CFxSpawn;
import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Client effects built from our own geometry (no vanilla particles): Black Flash lightning, sparks and shock ring,
 * the CE Reinforcement flame aura, The Zone crackle, hit flashes and training dummy readouts.
 * Rendered after the post pass so black stays black on the impact frame.
 */
public final class ClientFx {
    private ClientFx() {}

    public static final ResourceLocation FLAME = JjkCraft.id("textures/fx/ce_flame.png");
    private static final int FLAME_FRAMES = 8;

    private record Fx(S2CFxSpawn p, long start, int life) {}

    private static final List<Fx> ACTIVE = new ArrayList<>();
    private static final Map<Integer, Long> FLASH_UNTIL = new HashMap<>();

    static long now() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static void spawn(S2CFxSpawn p) {
        int life = switch (p.kind()) {
            case "black_flash" -> 18;
            case "dummy_dmg", "dummy_late" -> 30;
            case "dummy_bf" -> 50;
            default -> 20;
        };
        ACTIVE.add(new Fx(p, now(), life));
        if (p.kind().equals("black_flash")) {
            FLASH_UNTIL.put(p.entity(), now() + 2);
            Shake.add(0.6f);
        }
    }

    /** 1.0 while {@code e} should flash white (hit frame), for the LivingEntityRenderer mixin. */
    public static float whiteFlash(Entity e) {
        Long until = FLASH_UNTIL.get(e.getId());
        return until != null && now() < until ? 1f : 0f;
    }

    public static void clear() {
        ACTIVE.clear();
        FLASH_UNTIL.clear();
    }

    public static void render(PoseStack pose, Camera cam, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        MultiBufferSource.BufferSource buf = own();
        Vec3 camPos = cam.getPosition();
        Matrix4f m = pose.last().pose();
        long now = now();
        float time = now + partial;

        // auras: reinforcement flames and Zone crackle on every tracked sorcerer
        for (Player pl : mc.level.players()) {
            TrackedState ts = ClientNet.tracked(pl.getId());
            if (ts == null) continue;
            boolean firstPersonSelf = pl == mc.player && !cam.isDetached();
            if ((ts.flags() & TrackedState.REINFORCING) != 0 && !firstPersonSelf && !com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.active()) aura(buf, m, cam, pl, partial, time, ts.auraScale());
            if ((ts.flags() & TrackedState.ZONE) != 0) zoneCrackle(buf, m, camPos, pl, partial, now);
        }

        Iterator<Fx> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Fx fx = it.next();
            float age = time - fx.start();
            if (age > fx.life()) {
                it.remove();
                continue;
            }
            switch (fx.p().kind()) {
                case "black_flash" -> blackFlash(buf, m, camPos, fx, age);
                case "dummy_dmg", "dummy_bf", "dummy_late" -> readout(buf, pose, cam, fx, age);
                default -> {}
            }
        }
        buf.endBatch(FxRenderTypes.AURA_BODY);
        buf.endBatch(FxRenderTypes.AURA_RIM);
        buf.endBatch(FxRenderTypes.GLOW);
        buf.endBatch(FxRenderTypes.INK);
        buf.endBatch(FxRenderTypes.HOT);
        buf.endBatch();
        FLASH_UNTIL.values().removeIf(t -> t < now - 20);
    }

    private static MultiBufferSource.BufferSource OWN;

    /** Our own buffer source: each fx render type gets a fixed buffer, so glow and ink can be built interleaved. */
    private static MultiBufferSource.BufferSource own() {
        if (OWN == null) {
            java.util.SequencedMap<RenderType, com.mojang.blaze3d.vertex.ByteBufferBuilder> fixed = new java.util.LinkedHashMap<>();
            fixed.put(FxRenderTypes.GLOW, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 18));
            fixed.put(FxRenderTypes.INK, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 18));
            fixed.put(FxRenderTypes.HOT, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 16));
            fixed.put(FxRenderTypes.AURA_BODY, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 16));
            fixed.put(FxRenderTypes.AURA_RIM, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 16));
            OWN = MultiBufferSource.immediateWithBuffers(fixed, new com.mojang.blaze3d.vertex.ByteBufferBuilder(1 << 16));
        }
        return OWN;
    }

    // ---------------------------------------------------------------- Black Flash

    private static void blackFlash(MultiBufferSource buf, Matrix4f m, Vec3 cam, Fx fx, float age) {
        S2CFxSpawn p = fx.p();
        Vec3 c = new Vec3(p.x(), p.y(), p.z());
        Vec3 push = new Vec3(p.a(), 0, p.b());
        VertexConsumer glow = buf.getBuffer(FxRenderTypes.GLOW);
        VertexConsumer ink = buf.getBuffer(FxRenderTypes.INK);
        float life = fx.life();
        float fade = 1f - Mth.clamp((age - 6f) / (life - 6f), 0f, 1f);

        // black lightning: re-forked every tick for the first frames, then thinning out
        int frame = (int) age;
        int bolts = age < 4 ? 9 : age < 10 ? 6 : 3;
        RandomSource r = RandomSource.create(p.seed() * 31L + frame * 977L);
        for (int i = 0; i < bolts; i++) {
            Vec3 dir = randomDir(r).add(push.scale(0.6)).normalize();
            float len = (age < 4 ? 1.6f : 1.1f) + r.nextFloat() * 1.3f;
            Vec3 from = c.add(randomDir(r).scale(0.15));
            bolt(glow, ink, m, cam, from, dir, len, 7, r, 0.07f * (0.6f + 0.4f * fade), fade, 0);
        }

        // hot core at the point of impact for the first ticks
        if (age < 4) {
            VertexConsumer hot = buf.getBuffer(FxRenderTypes.HOT);
            float k = 1f - age / 4f;
            for (int i = 0; i < 6; i++) {
                Vec3 d = randomDir(r).scale(0.35 + 0.5 * k);
                ribbon(hot, m, cam, c.subtract(d), c.add(d), 0.25f * k + 0.05f, 1f, 0.35f, 0.3f, 0.8f * k);
            }
        }

        // shock ring facing the camera, expanding over 8 ticks
        if (age < 9) {
            float t = age / 9f;
            float radius = 0.3f + 2.4f * easeOut(t);
            ring(glow, ink, m, cam, c, radius, 0.18f * (1 - t) + 0.04f, 1 - t);
        }

        // red-black sparks thrown along the hit direction
        RandomSource sr = RandomSource.create(p.seed() * 131L);
        for (int i = 0; i < 26; i++) {
            Vec3 v = randomDir(sr).add(push.scale(1.4)).normalize().scale(0.25 + sr.nextFloat() * 0.35);
            float delay = sr.nextFloat() * 2f;
            float t = Math.max(0f, age - delay);
            if (t <= 0) continue;
            Vec3 pos = c.add(v.scale(t * (1f - t / 40f)));
            float size = (0.05f + sr.nextFloat() * 0.07f) * (1f - t / fx.life());
            if (size <= 0.005f) continue;
            Vec3 tail = pos.subtract(v.scale(1.3));
            ribbon(glow, m, cam, tail, pos, size * 1.1f, 1f, 0.12f, 0.12f, 0.9f * fade);
            ribbon(ink, m, cam, tail, pos, size * 0.45f, 0f, 0f, 0f, fade);
        }
    }

    private static void bolt(VertexConsumer glow, VertexConsumer ink, Matrix4f m, Vec3 cam, Vec3 from, Vec3 dir, float len, int segs,
                             RandomSource r, float width, float alpha, int depth) {
        Vec3 prev = from;
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vec3 up = side.cross(dir).normalize();
        float step = len / segs;
        for (int s = 1; s <= segs; s++) {
            float jitter = step * 0.55f;
            Vec3 next = from.add(dir.scale(step * s)).add(side.scale((r.nextFloat() - 0.5f) * 2 * jitter))
                    .add(up.scale((r.nextFloat() - 0.5f) * 2 * jitter));
            float w = width * (1f - (float) s / (segs + 1));
            ribbon(glow, m, cam, prev, next, w * 3.2f, 1f, 0.12f, 0.12f, 0.85f * alpha);
            ribbon(ink, m, cam, prev, next, w, 0.02f, 0f, 0f, alpha);
            if (depth == 0 && r.nextFloat() < 0.28f) {
                Vec3 bdir = dir.add(randomDir(r).scale(0.9)).normalize();
                bolt(glow, ink, m, cam, next, bdir, len * 0.4f, 3, r, w * 0.7f, alpha, 1);
            }
            prev = next;
        }
    }

    private static void ring(VertexConsumer glow, VertexConsumer ink, Matrix4f m, Vec3 cam, Vec3 c, float radius, float width, float alpha) {
        Vec3 view = c.subtract(cam).normalize();
        Vec3 a = view.cross(new Vec3(0, 1, 0));
        if (a.lengthSqr() < 1e-4) a = new Vec3(1, 0, 0);
        a = a.normalize();
        Vec3 b = a.cross(view).normalize();
        int n = 40;
        for (int i = 0; i < n; i++) {
            double t0 = Math.PI * 2 * i / n, t1 = Math.PI * 2 * (i + 1) / n;
            Vec3 d0 = a.scale(Math.cos(t0)).add(b.scale(Math.sin(t0))), d1 = a.scale(Math.cos(t1)).add(b.scale(Math.sin(t1)));
            quad(glow, m, cam, c.add(d0.scale(radius)), c.add(d1.scale(radius)), c.add(d1.scale(radius + width * 1.8)),
                    c.add(d0.scale(radius + width * 1.8)), 1f, 0.1f, 0.1f, 0.7f * alpha);
            quad(ink, m, cam, c.add(d0.scale(radius - width)), c.add(d1.scale(radius - width)), c.add(d1.scale(radius)),
                    c.add(d0.scale(radius)), 0f, 0f, 0f, 0.95f * alpha);
        }
    }

    // ---------------------------------------------------------------- auras

    private static void aura(MultiBufferSource buf, Matrix4f m, Camera cam, Player pl, float partial, float time, float scale) {
        VertexConsumer body = buf.getBuffer(FxRenderTypes.AURA_BODY);
        VertexConsumer rim = buf.getBuffer(FxRenderTypes.AURA_RIM);
        Vec3 base = pl.getPosition(partial);
        Vec3 camPos = cam.getPosition();
        Vector3f left = cam.getLeftVector(), up = cam.getUpVector();
        float s = 0.8f + 0.3f * Mth.clamp(scale, 1f, 2.2f);
        float h = pl.getBbHeight();
        int layers = 3, per = 9;
        for (int L = 0; L < layers; L++) {
            float speed = 0.5f + L * 0.2f;
            for (int i = 0; i < per; i++) {
                float ang = (float) (Math.PI * 2 * i / per) + L * 0.7f + time * 0.025f * (L % 2 == 0 ? 1 : -1);
                float rad = (0.30f + 0.09f * L) * s;
                float y = h * (0.02f + 0.7f * ((i * 0.37f + L * 0.21f) % 1f));
                Vec3 at = base.add(Mth.cos(ang) * rad, y, Mth.sin(ang) * rad);
                int frame = Math.floorMod((int) (time * speed) + i * 3 + L, FLAME_FRAMES);
                float w = (0.36f + 0.07f * L) * s, hh = w * 2.1f;
                billboard(body, m, camPos, at, left, up, w, hh, frame, 0.8f - 0.15f * L);
                billboard(rim, m, camPos, at, left, up, w, hh, frame, 0.75f - 0.15f * L);
            }
        }
    }

    private static void zoneCrackle(MultiBufferSource buf, Matrix4f m, Vec3 cam, Player pl, float partial, long now) {
        VertexConsumer glow = buf.getBuffer(FxRenderTypes.GLOW);
        VertexConsumer ink = buf.getBuffer(FxRenderTypes.INK);
        long slot = now / 3;
        RandomSource r = RandomSource.create(slot * 7919L + pl.getId());
        if (r.nextFloat() > 0.65f) return;
        Vec3 base = pl.getPosition(partial).add(0, pl.getBbHeight() * (0.3 + r.nextFloat() * 0.6), 0);
        for (int i = 0; i < 2; i++) {
            Vec3 from = base.add(randomDir(r).scale(0.35));
            bolt(glow, ink, m, cam, from, randomDir(r), 0.35f + r.nextFloat() * 0.4f, 4, r, 0.035f, 0.9f, 1);
        }
    }

    // ---------------------------------------------------------------- dummy readout

    private static void readout(MultiBufferSource buf, PoseStack pose, Camera cam, Fx fx, float age) {
        S2CFxSpawn p = fx.p();
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float t = age / fx.life();
        Vec3 pos = new Vec3(p.x(), p.y() + 0.7 * easeOut(t), p.z());
        Vec3 rel = pos.subtract(cam.getPosition());
        String text;
        int color;
        float scale = 0.025f;
        switch (p.kind()) {
            case "dummy_bf" -> {
                text = "BLACK FLASH  " + fmt(p.a()) + "  (+" + (int) p.b() + "t)";
                color = 0xFF2A2A;
                scale = 0.032f;
            }
            case "dummy_late" -> {
                text = "late by " + (int) p.a() + "t";
                color = 0xB8B8C8;
            }
            default -> {
                text = fmt(p.a());
                color = 0xFFFFFF;
            }
        }
        int alpha = (int) (255 * (1f - Mth.clamp((t - 0.6f) / 0.4f, 0f, 1f)));
        if (alpha < 8) return;
        pose.pushPose();
        pose.translate(rel.x, rel.y, rel.z);
        pose.mulPose(cam.rotation());
        pose.scale(scale, -scale, scale);
        float x = -font.width(text) / 2f;
        Matrix4f mm = pose.last().pose();
        if (p.kind().equals("dummy_bf")) font.drawInBatch(text, x + 1, 1, (alpha << 24), false, mm, buf, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        font.drawInBatch(text, x, 0, (alpha << 24) | color, false, mm, buf, Font.DisplayMode.SEE_THROUGH, 0, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    private static String fmt(float v) {
        return v == Math.floor(v) ? Integer.toString((int) v) : String.format("%.1f", v);
    }

    // ---------------------------------------------------------------- geometry helpers

    static Vec3 randomDir(RandomSource r) {
        double z = r.nextDouble() * 2 - 1, a = r.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - z * z);
        return new Vec3(s * Math.cos(a), z, s * Math.sin(a));
    }

    static float easeOut(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return 1f - (1f - t) * (1f - t);
    }

    /** A camera-facing strip from a to b. */
    static void ribbon(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 a, Vec3 b, float width, float r, float g, float bl, float al) {
        Vec3 dir = b.subtract(a);
        Vec3 view = a.add(b).scale(0.5).subtract(cam);
        Vec3 side = dir.cross(view);
        if (side.lengthSqr() < 1e-8) return;
        side = side.normalize().scale(width / 2);
        quad(vc, m, cam, a.subtract(side), a.add(side), b.add(side), b.subtract(side), r, g, bl, al);
    }

    static void quad(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, float r, float g, float b, float a) {
        v(vc, m, cam, p0, r, g, b, a);
        v(vc, m, cam, p1, r, g, b, a);
        v(vc, m, cam, p2, r, g, b, a);
        v(vc, m, cam, p3, r, g, b, a);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 p, float r, float g, float b, float a) {
        vc.addVertex(m, (float) (p.x - cam.x), (float) (p.y - cam.y), (float) (p.z - cam.z)).setColor(r, g, b, a);
    }

    private static void billboard(VertexConsumer vc, Matrix4f m, Vec3 cam, Vec3 at, Vector3f left, Vector3f up, float w, float h,
                                  int frame, float alpha) {
        float u0 = (float) frame / FLAME_FRAMES, u1 = (float) (frame + 1) / FLAME_FRAMES;
        float x = (float) (at.x - cam.x), y = (float) (at.y - cam.y), z = (float) (at.z - cam.z);
        float lx = left.x() * w / 2, ly = left.y() * w / 2, lz = left.z() * w / 2;
        float ux = up.x() * h, uy = up.y() * h, uz = up.z() * h;
        ev(vc, m, x + lx, y + ly, z + lz, u0, 1, alpha);
        ev(vc, m, x - lx, y - ly, z - lz, u1, 1, alpha);
        ev(vc, m, x - lx + ux, y - ly + uy, z - lz + uz, u1, 0, alpha);
        ev(vc, m, x + lx + ux, y + ly + uy, z + lz + uz, u0, 0, alpha);
    }

    private static void ev(VertexConsumer vc, Matrix4f m, float x, float y, float z, float u, float v, float a) {
        vc.addVertex(m, x, y, z).setColor(1f, 1f, 1f, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
