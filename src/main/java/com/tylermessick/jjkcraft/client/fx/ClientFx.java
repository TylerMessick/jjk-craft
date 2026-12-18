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

    /** Flashes an entity white for {@code ticks} ticks (Ten Shadows' dog bite uses it on the bitten body). */
    public static void flash(int entityId, int ticks) {
        FLASH_UNTIL.merge(entityId, now() + ticks, Math::max);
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
            if ((ts.flags() & TrackedState.ZONE) != 0 && !firstPersonSelf) zoneCrackle(buf, m, camPos, pl, partial, now);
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
                case "dummy_dmg", "dummy_bf", "dummy_late" -> { if (!com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.active()) readout(buf, pose, cam, fx, age); }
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
    /** Our own buffer source with a fixed builder per fx render type, so several fx types can be filled interleaved. */
    public static MultiBufferSource.BufferSource own() {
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

    // ---------------------------------------------------------------- auras

    /** Half-width of a standing body at height y (fraction of bbHeight): legs, shoulders and arms, head. */
    static float bodyHalfWidth(float y) {
        if (y < 0.40f) return 0.24f;
        if (y < 0.48f) return Mth.lerp((y - 0.40f) / 0.08f, 0.24f, 0.40f);
        if (y < 0.72f) return 0.40f;
        if (y < 0.78f) return Mth.lerp((y - 0.72f) / 0.06f, 0.40f, 0.27f);
        return 0.27f;
    }

    /** Half-depth of the body at height y: limbs and torso are thin front to back, the head is square. */
    static float bodyHalfDepth(float y) {
        return y < 0.76f ? 0.14f : 0.27f;
    }

    /** Silhouette half-width seen along an axis: blends width and depth by how the body is turned to it. */
    static float silhouette(float y, Vec3 side, float bodyYawDeg) {
        double yaw = Math.toRadians(bodyYawDeg);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);   // body right
        double across = Math.abs(side.x * rx + side.z * rz);
        return (float) (bodyHalfWidth(y) * across + bodyHalfDepth(y) * Math.sqrt(Math.max(0, 1 - across * across)));
    }

    /**
     * Cursed energy reinforcement: flame tongues that ride the body's outline as seen from the camera and stream
     * upward along it, plus a crown over the head. Placement follows the silhouette, never random.
     */
    private static void aura(MultiBufferSource buf, Matrix4f m, Camera cam, Player pl, float partial, float time, float scale) {
        VertexConsumer body = buf.getBuffer(FxRenderTypes.AURA_BODY);
        VertexConsumer rim = buf.getBuffer(FxRenderTypes.AURA_RIM);
        Vec3 base = pl.getPosition(partial);
        Vec3 camPos = cam.getPosition();
        Vector3f up = new Vector3f(0, 1, 0);
        // sideways axis of the silhouette: perpendicular to the view, kept horizontal
        Vec3 view = base.add(0, pl.getBbHeight() * 0.5, 0).subtract(camPos);
        Vec3 side = new Vec3(view.z, 0, -view.x);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        Vector3f left = new Vector3f((float) side.x, 0, (float) side.z);
        float s = 0.9f + 0.2f * Mth.clamp(scale, 1f, 2.2f);
        float h = pl.getBbHeight();
        float bodyYaw = Mth.rotLerp(partial, pl.yBodyRotO, pl.yBodyRot);
        // back sheet: a row of tall tongues just behind the body; the body hides the middle, so only a
        // flickering outline shows around the silhouette
        Vec3 away = new Vec3(view.x, 0, view.z);
        away = away.lengthSqr() < 1e-6 ? Vec3.ZERO : away.normalize().scale(0.32);
        float sheetHw = silhouette(0.6f, side, bodyYaw) * s + 0.2f;
        int cols = 5;
        for (int c = 0; c < cols; c++) {
            float u = (c + 0.5f) / cols * 2 - 1;
            Vec3 at = base.add(away).add(side.scale(u * sheetHw)).add(0, -0.05, 0);
            float wob = 0.92f + 0.08f * Mth.sin(time * 0.45f + c * 1.7f);
            float w = sheetHw * 2 / cols * 1.8f, th = (h + 0.6f) * (1f - 0.12f * Math.abs(u)) * wob;
            int frame = Math.floorMod((int) (time * 0.55f) + c * 3, FLAME_FRAMES);
            billboard(body, m, camPos, at, left, up, w, th, frame, 0.75f);
            rimTint();
            billboard(rim, m, camPos, at, left, up, w, th, frame, 0.55f);
            noTint();
        }
        int per = 11;
        for (int sgn = -1; sgn <= 1; sgn += 2) {
            for (int i = 0; i < per; i++) {
                // each tongue streams up the outline and loops; even spacing keeps the edge continuous
                float phase = (time * 0.035f + (float) i / per) % 1f;
                float y = phase * 0.92f;
                float hw = silhouette(y, side, bodyYaw) * s;
                Vec3 at = base.add(side.scale(sgn * (hw + 0.06))).add(0, y * h - 0.05, 0);
                float fade = Mth.clamp(phase / 0.12f, 0, 1) * Mth.clamp((1f - phase) / 0.25f, 0, 1);
                float w = 0.42f * s, th = 0.75f * s * (0.85f + 0.3f * fade);
                // lean outward so the edge flares like a flame sheet
                Vector3f tilt = new Vector3f(up).mul(0.93f).add(new Vector3f(left).mul(0.37f * sgn)).normalize();
                int frame = Math.floorMod((int) (time * 0.6f) + i * 3 + (sgn > 0 ? 4 : 0), FLAME_FRAMES);
                billboard(body, m, camPos, at, left, tilt, w, th, frame, 0.85f * fade);
                rimTint();
                billboard(rim, m, camPos, at, left, tilt, w, th, frame, 0.6f * fade);
                noTint();
            }
        }
        // crown: three tongues over the head, flickering in place
        for (int i = -1; i <= 1; i++) {
            Vec3 at = base.add(side.scale(i * 0.14 * s)).add(0, h * 0.97, 0);
            float flick = 0.85f + 0.15f * Mth.sin(time * 0.9f + i * 2.1f);
            Vector3f tilt = new Vector3f(up).add(new Vector3f(left).mul(0.25f * i)).normalize();
            int frame = Math.floorMod((int) (time * 0.6f) + i * 5 + 2, FLAME_FRAMES);
            float w = 0.32f * s, th = (i == 0 ? 0.62f : 0.48f) * s * flick;
            billboard(body, m, camPos, at, left, tilt, w, th, frame, 0.8f);
            rimTint();
            billboard(rim, m, camPos, at, left, tilt, w, th, frame, 0.6f);
            noTint();
        }
    }

    /** The Zone: short red-black arcs that jump off the body's outline, a few times a second. */
    private static void zoneCrackle(MultiBufferSource buf, Matrix4f m, Vec3 cam, Player pl, float partial, long now) {
        VertexConsumer glow = buf.getBuffer(FxRenderTypes.GLOW);
        VertexConsumer ink = buf.getBuffer(FxRenderTypes.INK);
        long slot = now / 3;
        RandomSource r = RandomSource.create(slot * 7919L + pl.getId());
        if (r.nextFloat() > 0.7f) return;
        Vec3 base = pl.getPosition(partial);
        Vec3 view = base.add(0, pl.getBbHeight() * 0.5, 0).subtract(cam);
        Vec3 side = new Vec3(view.z, 0, -view.x);
        if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
        side = side.normalize();
        for (int i = 0; i < 2; i++) {
            int sgn = r.nextBoolean() ? 1 : -1;
            float y = 0.15f + r.nextFloat() * 0.8f;
            Vec3 from = base.add(side.scale(sgn * silhouette(y, side, pl.yBodyRot))).add(0, y * pl.getBbHeight(), 0);
            Vec3 dir = side.scale(sgn).add(0, 0.6 + r.nextFloat() * 0.6, 0).normalize();
            bolt(glow, ink, m, cam, from, dir, 0.4f + r.nextFloat() * 0.35f, 4, r, 0.05f, 0.95f, 1);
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

    private static float tintR = 1, tintG = 1, tintB = 1;

    /** The additive rim pass is tinted toward the technique's blue so it glows without washing to white. */
    private static void rimTint() { tintR = 0.18f; tintG = 0.36f; tintB = 1f; }

    private static void noTint() { tintR = tintG = tintB = 1f; }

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
        vc.addVertex(m, x, y, z).setColor(tintR, tintG, tintB, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 1, 0);
    }
}
