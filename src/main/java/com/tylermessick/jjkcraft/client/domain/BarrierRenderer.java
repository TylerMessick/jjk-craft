package com.tylermessick.jjkcraft.client.domain;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.fx.FxRenderTypes;
import com.tylermessick.jjkcraft.entity.domain.BarrierEntity;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Random;

/**
 * A domain barrier (Design tab: "a sphere mesh with a black ink spill texture that closes from the bottom up over 1 s").
 * From outside: a near-black ink dome, glossy and swirling, its limb rimmed in the technique's colour, closing from the
 * ground up with a ragged dripping front while BUILDING (timed by the caster's expansion cinematic when one is playing,
 * else by the phase tick), whole while ACTIVE, cracking with bright fracture lines as its hp falls, and on COLLAPSE
 * breaking cell by cell while shards of ink fly out and fall. From inside (the shell around the instance cell): the
 * inner face at 15% alpha with a faint rim, so it never hides the caster's view. Drawn with the barrier shader.
 */
public class BarrierRenderer extends EntityRenderer<BarrierEntity> {
    public static final int CLOSE_T = 20, SHATTER_T = 16, SHARD_T = 34;

    public BarrierRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0;
    }

    @Override
    public boolean shouldRender(BarrierEntity e, Frustum frustum, double x, double y, double z) {
        return true;
    }

    @Override
    public ResourceLocation getTextureLocation(BarrierEntity e) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    static float[] tint(String domainId) {
        if (domainId.endsWith("unlimited_void")) return new float[]{0.18f, 0.42f, 1.0f};
        if (domainId.endsWith("chimera_shadow_garden")) return new float[]{0.37f, 0.25f, 0.66f};
        if (domainId.endsWith("coffin_of_the_iron_mountain")) return new float[]{1.0f, 0.42f, 0.05f};
        if (domainId.endsWith("self_embodiment_of_perfection")) return new float[]{0.36f, 0.89f, 0.83f};
        if (domainId.endsWith("horizon_of_the_captivating_skandha")) return new float[]{0.12f, 0.55f, 0.62f};
        return new float[]{0.55f, 0.1f, 0.14f};
    }

    /** 0..1 closed. BUILDING follows the owner's expansion cinematic (its barrier_close cue) when that is playing. */
    static float close(BarrierEntity e, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float age = mc.level == null ? 99 : mc.level.getGameTime() - e.phaseTick() + partial;
        Float cue = cinematicClose(e.ownerId(), partial);
        int ph = e.phase();
        if (ph == S2CDomainState.COLLAPSE) return 1;
        if (cue != null) return cue;
        if (ph == S2CDomainState.BUILDING) return Mth.clamp(age / CLOSE_T, 0, 1);
        if (ph == S2CDomainState.CASTING || ph == S2CDomainState.CLASH) return 0;
        return 1;
    }

    /** The closing progress set by the owner's running expansion cinematic, or null when none plays. */
    static Float cinematicClose(int ownerId, float partial) {
        var d = CinematicDirector.data();
        if (d == null || CinematicDirector.casterId() != ownerId) return null;
        for (JsonObject k : d.vfx()) {
            if (!"barrier_close".equals(k.get("preset").getAsString())) continue;
            float t0 = k.get("t").getAsFloat(), over = k.has("over") ? k.get("over").getAsFloat() : 1f;
            return Mth.clamp((CinematicDirector.time(partial) - t0) / over, 0, 1);
        }
        return null;
    }

    @Override
    public void render(BarrierEntity e, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float r = e.radius();
        if (r <= 0.1f) return;
        float age = mc.level.getGameTime() - e.phaseTick() + partial;
        int ph = e.phase();
        float close = close(e, partial);
        float shatter = ph == S2CDomainState.COLLAPSE ? Mth.clamp(age / SHATTER_T, 0, 1) : 0;
        if (ph == S2CDomainState.NONE || close <= 0.001f || shatter >= 1 && age > SHARD_T) return;
        float crack = 1 - Mth.clamp(e.hpFraction(), 0, 1);
        if (ph == S2CDomainState.COLLAPSE) crack = Math.max(crack, 0.6f);
        float[] t = tint(e.domainId());
        // seen from within (the instance cell's shell from its occupants, or anyone inside the world-side dome) the shell is
        // its faint inner face, so it never hides the view; seen from outside (a cinematic's wide shot of the cell's shell
        // closing, or the cast site) it is the near-black dome
        net.minecraft.world.phys.Vec3 camPos = this.entityRenderDispatcher.camera.getPosition();
        boolean innerView = camPos.distanceToSqr(e.getPosition(partial)) < (double) r * r;
        var sh = DomainShaders.barrier;
        if (sh != null && shatter < 1) {
            DomainDraw.set(sh, "Time", Interiors.seconds(partial));
            DomainDraw.set(sh, "Close", close);
            DomainDraw.set(sh, "Crack", crack);
            DomainDraw.set(sh, "Shatter", shatter);
            DomainDraw.set(sh, "Inner", innerView ? 1 : 0);
            DomainDraw.set(sh, "Alpha", 1f);
            DomainDraw.set(sh, "Tint", t[0], t[1], t[2]);
            Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(pose.last().pose()).scale(r);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            if (innerView) {
                RenderSystem.disableCull();
                RenderSystem.depthMask(false);
            } else {
                RenderSystem.enableCull();
                RenderSystem.depthMask(true);
            }
            DomainDraw.draw(DomainDraw.sphere(), mv, RenderSystem.getProjectionMatrix(), sh);
            DomainDraw.restore();
        }
        if (ph == S2CDomainState.COLLAPSE && !e.inner()) {
            // ink and glow are filled interleaved, so they go through our own fixed buffers, drawn right away
            MultiBufferSource.BufferSource own = com.tylermessick.jjkcraft.client.fx.ClientFx.own();
            shards(e, age, r, t, pose, own);
            own.endBatch();
        }
    }

    /** Shards of the shell thrown outward on COLLAPSE: dark ink plates rimmed in the tint, tumbling as they fall and fade. */
    private static void shards(BarrierEntity e, float age, float r, float[] t, PoseStack pose, MultiBufferSource buffers) {
        float k = Mth.clamp(age / SHARD_T, 0, 1);
        if (k >= 1) return;
        Random rnd = new Random(e.getId() * 7919L);
        VertexConsumer ink = buffers.getBuffer(FxRenderTypes.INK);
        VertexConsumer glow = buffers.getBuffer(FxRenderTypes.GLOW);
        Matrix4f m = pose.last().pose();
        int n = 150;
        int tintArgb = 0xFF000000 | ((int) (t[0] * 255) << 16) | ((int) (t[1] * 255) << 8) | (int) (t[2] * 255);
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, el = Math.asin(rnd.nextDouble() * 0.98);
            float release = rnd.nextFloat() * 0.35f;
            float kk = Mth.clamp((k - release) / (1 - release), 0, 1);
            if (kk <= 0) continue;
            Vector3f n0 = new Vector3f((float) (Math.cos(el) * Math.cos(a)), (float) Math.sin(el), (float) (Math.cos(el) * Math.sin(a)));
            float out = r + kk * (2 + rnd.nextFloat() * 5) * (1 + r / 16);
            float fall = kk * kk * (4 + r * 0.25f);
            Vector3f c = new Vector3f(n0).mul(out).add(0, -fall, 0);
            float size = r * (0.06f + rnd.nextFloat() * 0.08f) * (1 - kk * 0.5f);
            Vector3f u = new Vector3f(n0).cross(0, 1, 0);
            if (u.lengthSquared() < 1e-4) u.set(1, 0, 0);
            u.normalize();
            Vector3f v = new Vector3f(n0).cross(u).normalize();
            float spin = kk * (3 + rnd.nextFloat() * 6) * (rnd.nextBoolean() ? 1 : -1);
            Vector3f su = new Vector3f(u).mul((float) Math.cos(spin)).add(new Vector3f(v).mul((float) Math.sin(spin))).mul(size);
            Vector3f sv = new Vector3f(v).mul((float) Math.cos(spin)).sub(new Vector3f(u).mul((float) Math.sin(spin))).mul(size * (0.5f + rnd.nextFloat() * 0.6f));
            float alpha = 1 - kk;
            int inkC = argb(0.92f * alpha, 0x050508);
            // an irregular plate: a quad with one corner pulled in
            Vector3f p0 = new Vector3f(c).sub(su).sub(sv), p1 = new Vector3f(c).add(su).sub(new Vector3f(sv).mul(0.6f)),
                    p2 = new Vector3f(c).add(new Vector3f(su).mul(0.7f)).add(sv), p3 = new Vector3f(c).sub(new Vector3f(su).mul(0.4f)).add(sv);
            quad(ink, m, p0, p1, p2, p3, inkC);
            int rim = argb(0.55f * alpha, tintArgb & 0xFFFFFF);
            Vector3f g = new Vector3f(n0).mul(0.02f * size);
            quad(glow, m, new Vector3f(p0).mul(1.0f).add(g), new Vector3f(p1).add(g), new Vector3f(p1).lerp(p2, 0.15f).add(g), new Vector3f(p0).lerp(p3, 0.15f).add(g), rim);
        }
    }

    private static int argb(float a, int rgb) {
        return (Mth.clamp((int) (a * 255), 0, 255) << 24) | (rgb & 0xFFFFFF);
    }

    private static void quad(VertexConsumer vc, Matrix4f m, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int argb) {
        vc.addVertex(m, a.x, a.y, a.z).setColor(argb);
        vc.addVertex(m, b.x, b.y, b.z).setColor(argb);
        vc.addVertex(m, c.x, c.y, c.z).setColor(argb);
        vc.addVertex(m, d.x, d.y, d.z).setColor(argb);
    }
}
