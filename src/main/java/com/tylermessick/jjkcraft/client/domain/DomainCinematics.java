package com.tylermessick.jjkcraft.client.domain;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicData;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.fx.FxRenderTypes;
import com.tylermessick.jjkcraft.client.handsign.HandSigns;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/**
 * The client half of the domain expansion cinematics (assets/jjkcraft/cinematics/domain_*.json, "vfx" track), read off
 * the Cinematic Director for every client that receives the cinematic, caster, occupants and bystanders alike:
 * <ul>
 * <li>"hand_sign" (sign): the caster makes the domain's hand sign as the cinematic starts;</li>
 * <li>"barrier_close" (over): the barrier's BUILDING look follows this cue (BarrierRenderer); when the caster has no
 * barrier shell at all (a cinematic played on its own) the closing ink dome is drawn here, around the caster's start;</li>
 * <li>"ink_spread" (over): Chimera Shadow Garden's floor spreads around the caster (InkFloor) before the domain starts;</li>
 * <li>"black" (frames): the screen goes black for that many ticks (under the title card);</li>
 * <li>"eyes" (color): the caster's blindfold lifts and their eyes glow.</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class DomainCinematics {
    private DomainCinematics() {}

    private static CinematicData seen;
    private static final Set<Integer> fired = new HashSet<>();
    private static Vec3 origin = Vec3.ZERO;
    private static int inkHold;

    static boolean domainCinematic(CinematicData d) {
        return d != null && d.id().startsWith("domain_");
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        CinematicData d = CinematicDirector.data();
        if (d != seen) {
            seen = d;
            fired.clear();
            Entity c = CinematicDirector.caster();
            if (c != null) origin = c.position();
        }
        if (!domainCinematic(d) || mc.level == null) {
            if (inkHold > 0 && --inkHold == 0) InkFloor.cue(Vec3.ZERO, 0, 0);
            return;
        }
        float t = CinematicDirector.time(0);
        for (int i = 0; i < d.vfx().size(); i++) {
            JsonObject k = d.vfx().get(i);
            if (k.get("t").getAsFloat() > t + 0.051f || fired.contains(i)) continue;
            fired.add(i);
            if ("hand_sign".equals(k.get("preset").getAsString()) && k.get("t").getAsFloat() >= d.offset(CinematicDirector.shortMode()) - 0.05f) {
                HandSigns.start(CinematicDirector.casterId(), k.get("sign").getAsString(), CinematicDirector.casterId());
            }
        }
        JsonObject ink = cue(d, "ink_spread");
        if (ink != null) {
            float over = ink.has("over") ? ink.get("over").getAsFloat() : 0.8f;
            float k = Mth.clamp((t - ink.get("t").getAsFloat()) / over, 0, 1);
            float r = radius(d);
            if (k > 0) {
                InkFloor.cue(origin, r, r * InkFloor.ease(k));
                inkHold = 30;
            }
        }
    }

    static JsonObject cue(CinematicData d, String preset) {
        for (JsonObject k : d.vfx()) if (preset.equals(k.get("preset").getAsString())) return k;
        return null;
    }

    /** The domain's radius when this client is part of it, else 16. */
    static float radius(CinematicData d) {
        if (ClientDomainState.active() && d.id().equals("domain_" + path(ClientDomainState.domainId)) && ClientDomainState.radius > 1) return ClientDomainState.radius;
        return 16f;
    }

    private static String path(String id) {
        return id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
    }

    // ---------------------------------------------------------------- black frames (drawn before the HUD, so the title stays on top)

    @SubscribeEvent
    static void onGui(RenderGuiEvent.Pre e) {
        CinematicData d = CinematicDirector.data();
        if (!domainCinematic(d)) return;
        float t = CinematicDirector.time(e.getPartialTick().getGameTimeDeltaPartialTick(true));
        JsonObject k = cue(d, "black");
        if (k == null) return;
        float t0 = k.get("t").getAsFloat(), len = k.get("frames").getAsInt() / 20f;
        if (t < t0 || t > t0 + len) return;
        var g = e.getGuiGraphics();
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
    }

    // ---------------------------------------------------------------- world: fallback closing dome, blindfold and eyes

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        CinematicData d = CinematicDirector.data();
        Minecraft mc = Minecraft.getInstance();
        if (!domainCinematic(d) || mc.level == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float t = CinematicDirector.time(partial);
        Vec3 cam = e.getCamera().getPosition();
        JsonObject close = cue(d, "barrier_close");
        if (close != null && t < close.get("t").getAsFloat() + 1.2f && !barrierOf(mc, CinematicDirector.casterId())) {
            Float k = BarrierRenderer.cinematicClose(CinematicDirector.casterId(), partial);
            if (k != null && k > 0 && DomainShaders.barrier != null && origin.distanceToSqr(cam) < 200 * 200) {
                var sh = DomainShaders.barrier;
                float[] tint = BarrierRenderer.tint(d.id());
                DomainDraw.set(sh, "Time", Interiors.seconds(partial));
                DomainDraw.set(sh, "Close", k);
                DomainDraw.set(sh, "Crack", 0);
                DomainDraw.set(sh, "Shatter", 0);
                DomainDraw.set(sh, "Inner", origin.distanceToSqr(cam) < radius(d) * radius(d) ? 1 : 0);
                DomainDraw.set(sh, "Alpha", 1);
                DomainDraw.set(sh, "Tint", tint[0], tint[1], tint[2]);
                float r = radius(d);
                Matrix4f mv = new Matrix4f(e.getModelViewMatrix()).translate((float) (origin.x - cam.x), (float) (origin.y - cam.y), (float) (origin.z - cam.z)).scale(r);
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.enableDepthTest();
                RenderSystem.disableCull();
                RenderSystem.depthMask(false);
                DomainDraw.draw(DomainDraw.sphere(), mv, e.getProjectionMatrix(), sh);
                DomainDraw.restore();
            }
        }
        JsonObject eyes = cue(d, "eyes");
        Entity c = CinematicDirector.caster();
        if (eyes != null && c instanceof LivingEntity le && !c.isInvisible()) {
            float t0 = eyes.get("t").getAsFloat();
            int rgb = Integer.parseInt(eyes.get("color").getAsString().substring(1), 16);
            PoseStack pose = new PoseStack();
            if (new Matrix4f(RenderSystem.getModelViewMatrix()).equals(new Matrix4f(), 1e-5f)) pose.mulPose(e.getModelViewMatrix());
            MultiBufferSource.BufferSource buf = com.tylermessick.jjkcraft.client.fx.ClientFx.own();
            if (le != mc.player || e.getCamera().isDetached() || CinematicDirector.locked()) {
                head(pose, buf, le, cam, partial, t - t0, rgb);
                buf.endBatch();
            }
        }
    }

    /** True when the caster's domain has a barrier shell in this level (then BarrierRenderer draws the closing). */
    private static boolean barrierOf(Minecraft mc, int casterId) {
        for (Entity en : mc.level.entitiesForRendering()) if (en instanceof BarrierEntity b && b.ownerId() == casterId) return true;
        return ClientDomainState.active() && ClientDomainState.ownerEntityId == casterId;
    }

    /**
     * The blindfold (a dark band round the head) until {@code since} = 0, then it slides up and off the head over 0.35 s
     * while the eyes light up: two small glowing irises with a cross glint and a soft halo.
     */
    private static void head(PoseStack pose, MultiBufferSource buf, LivingEntity le, Vec3 cam, float partial, float since, int rgb) {
        float yaw = Mth.rotLerp(partial, le.yHeadRotO, le.yHeadRot);
        float pitch = Mth.lerp(partial, le.xRotO, le.getXRot());
        Vec3 p = le.getPosition(partial);
        float sc = le.getScale();
        Vec3 pivot = p.add(0, (le.isCrouching() ? 1.2 : 1.5) * sc, 0).subtract(cam);
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        Vec3 fwd = new Vec3(-Math.sin(yr) * Math.cos(pr), -Math.sin(pr), Math.cos(yr) * Math.cos(pr));
        Vec3 right = new Vec3(-Math.cos(yr), 0, -Math.sin(yr));
        Vec3 up = right.cross(fwd).scale(-1);
        if (up.y < 0) up = up.scale(-1);
        Matrix4f m = pose.last().pose();
        // blindfold
        float lift = Mth.clamp(since / 0.35f, 0, 1);
        if (lift < 1) {
            VertexConsumer ink = buf.getBuffer(FxRenderTypes.INK);
            float a = 1 - lift;
            double y0 = 0.17 + lift * 0.45, y1 = 0.30 + lift * 0.47;
            double h = 0.27 + lift * 0.04;
            int col = argb(0.97f * a, 0x0A0A10);
            Vec3[] dirs = {fwd, right, fwd.scale(-1), right.scale(-1)};
            Vec3[] sides = {right, fwd.scale(-1), right.scale(-1), fwd};
            for (int i = 0; i < 4; i++) {
                Vec3 face = dirs[i].scale(h * sc), s = sides[i].scale(h * sc);
                Vec3 b0 = pivot.add(face).add(up.scale(y0 * sc)), b1 = pivot.add(face).add(up.scale(y1 * sc));
                quad(ink, m, b0.subtract(s), b0.add(s), b1.add(s), b1.subtract(s), col);
            }
        }
        if (since <= 0) return;
        float glow = Mth.clamp(since / 0.25f, 0, 1);
        VertexConsumer hot = buf.getBuffer(FxRenderTypes.HOT);
        VertexConsumer soft = buf.getBuffer(FxRenderTypes.GLOW);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 eye = pivot.add(up.scale(0.215 * sc)).add(fwd.scale(0.262 * sc)).add(right.scale(side * 0.094 * sc));
            float s = 0.038f * sc;
            quad(hot, m, eye.add(right.scale(-s)).add(up.scale(-s * 0.7)), eye.add(right.scale(s)).add(up.scale(-s * 0.7)),
                    eye.add(right.scale(s)).add(up.scale(s * 0.7)), eye.add(right.scale(-s)).add(up.scale(s * 0.7)), argb(0.8f * glow, rgb));
            Vec3 toCam = eye.scale(-1).normalize();
            Vec3 bu = toCam.cross(new Vec3(0, 1, 0)).normalize(), bv = bu.cross(toCam).normalize();
            float halo = 0.09f * sc * glow;
            quad(soft, m, eye.add(bu.scale(-halo)).add(bv.scale(-halo)), eye.add(bu.scale(halo)).add(bv.scale(-halo)),
                    eye.add(bu.scale(halo)).add(bv.scale(halo)), eye.add(bu.scale(-halo)).add(bv.scale(halo)), argb(0.3f * glow, rgb));
            float gl = 0.22f * sc * glow, gw = 0.008f * sc;
            quad(hot, m, eye.add(bu.scale(-gl)).add(bv.scale(-gw)), eye.add(bu.scale(gl)).add(bv.scale(-gw)),
                    eye.add(bu.scale(gl)).add(bv.scale(gw)), eye.add(bu.scale(-gl)).add(bv.scale(gw)), argb(0.55f * glow, 0xEAF8FF));
            quad(hot, m, eye.add(bv.scale(-gl * 0.6)).add(bu.scale(-gw)), eye.add(bv.scale(-gl * 0.6)).add(bu.scale(gw)),
                    eye.add(bv.scale(gl * 0.6)).add(bu.scale(gw)), eye.add(bv.scale(gl * 0.6)).add(bu.scale(-gw)), argb(0.45f * glow, 0xEAF8FF));
        }
    }

    private static int argb(float a, int rgb) {
        return (Mth.clamp((int) (a * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int argb) {
        vc.addVertex(m, (float) a.x, (float) a.y, (float) a.z).setColor(argb);
        vc.addVertex(m, (float) b.x, (float) b.y, (float) b.z).setColor(argb);
        vc.addVertex(m, (float) c.x, (float) c.y, (float) c.z).setColor(argb);
        vc.addVertex(m, (float) d.x, (float) d.y, (float) d.z).setColor(argb);
    }
}
