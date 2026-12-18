package com.tylermessick.jjkcraft.client.domain;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * Unlimited Void's interior, drawn while the local player stands in it: the level's blocks are not drawn (a mixin skips
 * the section layers), the sky is the void (void_sky shader: a starfield with slowly turning galaxies and nebula, a white
 * rim on the horizon), and the floor is a still mirror: below the horizon the shader shows the void reflected, everyone
 * in the domain is drawn again upside down under the floor plane, and a faint film with ripples at their feet lies over
 * the reflections. Motes of light drift at every distance (and in the mirror) so the space reads as deep.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class VoidInterior {
    private VoidInterior() {}

    private static final int MOTES = 280;
    private static final float[] MOTE = new float[MOTES * 5];
    private static MultiBufferSource.BufferSource mirrorBuf;

    static {
        java.util.Random r = new java.util.Random(4242);
        for (int i = 0; i < MOTES; i++) {
            double ring = 3 + Math.pow(r.nextDouble(), 0.7) * 60;
            double a = r.nextDouble() * Math.PI * 2;
            MOTE[i * 5] = (float) (Math.cos(a) * ring);
            MOTE[i * 5 + 1] = (float) (0.4 + Math.pow(r.nextDouble(), 1.6) * 34);
            MOTE[i * 5 + 2] = (float) (Math.sin(a) * ring);
            MOTE[i * 5 + 3] = r.nextFloat();
            MOTE[i * 5 + 4] = r.nextFloat();
        }
    }

    /** True while the void replaces the level for the local player (the terrain mixin reads this). */
    public static boolean hideTerrain() {
        return Interiors.in(Interiors.VOID) && Interiors.fade(1f) > 0.05f;
    }

    static double floorY() {
        return ClientDomainState.center.y;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Interiors.tick();
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!Interiors.in(Interiors.VOID)) return;
        e.setRed(0.01f);
        e.setGreen(0.02f);
        e.setBlue(0.06f);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFog(ViewportEvent.RenderFog e) {
        if (!Interiors.in(Interiors.VOID)) return;
        e.setNearPlaneDistance(80f);
        e.setFarPlaneDistance(Math.max(240f, e.getFarPlaneDistance()));
        e.setCanceled(true);
    }

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        if (!Interiors.in(Interiors.VOID)) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) sky(e, partial);
        else if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) floor(e, partial);
    }

    // ---------------------------------------------------------------- sky

    private static void sky(RenderLevelStageEvent e, float partial) {
        if (DomainShaders.voidSky == null) return;
        float fade = Interiors.fade(partial);
        DomainDraw.set(DomainShaders.voidSky, "Time", Interiors.seconds(partial));
        DomainDraw.set(DomainShaders.voidSky, "Fade", fade);
        DomainDraw.set(DomainShaders.voidSky, "Rim", 1f);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        DomainDraw.draw(DomainDraw.skyBox(), new Matrix4f(e.getModelViewMatrix()), e.getProjectionMatrix(), DomainShaders.voidSky);
        DomainDraw.restore();
    }

    // ---------------------------------------------------------------- mirror floor

    private static void floor(RenderLevelStageEvent e, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Camera camera = e.getCamera();
        Vec3 cam = camera.getPosition();
        double fy = floorY();
        float fade = Interiors.fade(partial);
        boolean underneath = cam.y < fy;
        if (!underneath) reflections(e, mc, cam, fy, partial);
        Matrix4f mv = new Matrix4f(e.getModelViewMatrix());
        Matrix4f proj = e.getProjectionMatrix();
        float time = Interiors.seconds(partial);

        // the film over the reflections: a dark blue sheen thickest near the eye, gone by 90 blocks
        DomainDraw.translucent();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        float y = (float) (fy - cam.y) + 0.002f;
        int seg = 48;
        float[] radii = {0, 6, 20, 48, 90};
        float[] alpha = {0.34f, 0.3f, 0.2f, 0.08f, 0f};
        for (int ring = 0; ring < radii.length - 1; ring++) {
            for (int i = 0; i < seg; i++) {
                double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
                film(b, radii[ring], a0, y, alpha[ring] * fade);
                film(b, radii[ring + 1], a0, y, alpha[ring + 1] * fade);
                film(b, radii[ring + 1], a1, y, alpha[ring + 1] * fade);
                film(b, radii[ring], a0, y, alpha[ring] * fade);
                film(b, radii[ring + 1], a1, y, alpha[ring + 1] * fade);
                film(b, radii[ring], a1, y, alpha[ring] * fade);
            }
        }
        DomainDraw.drawNow(b, mv, proj, GameRenderer.getPositionColorShader());

        // ripples spreading from everyone's feet, and the motes (with their reflections) in additive light
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof LivingEntity le) || en.isInvisible()) continue;
            Vec3 p = en.getPosition(partial);
            if (Math.abs(p.y - fy) > 1.2 || p.distanceToSqr(cam) > 48 * 48) continue;
            float w = Math.max(0.5f, en.getBbWidth());
            for (int k = 0; k < 3; k++) {
                float ph = (time * 0.55f + k / 3f + (en.getId() % 7) * 0.13f) % 1f;
                float r = w * 0.6f + ph * (2.2f + w);
                float a = (1 - ph) * (1 - ph) * 0.32f * fade;
                ring(b, p.x - cam.x, y + 0.004f, p.z - cam.z, r, 0.05f + 0.05f * ph, a, 0.66f, 0.86f, 1f);
            }
        }
        Vec3 c = ClientDomainState.center;
        Vec3 right = new Vec3(camera.getLeftVector()).scale(-1), up = new Vec3(camera.getUpVector());
        for (int i = 0; i < MOTES; i++) {
            float sx = MOTE[i * 5], sy = MOTE[i * 5 + 1], sz = MOTE[i * 5 + 2], s1 = MOTE[i * 5 + 3], s2 = MOTE[i * 5 + 4];
            double ang = time * (0.02 + 0.03 * s1) * (s2 > 0.5 ? 1 : -1);
            double ca = Math.cos(ang), sa = Math.sin(ang);
            double x = c.x + sx * ca - sz * sa, z = c.z + sx * sa + sz * ca;
            double yy = fy + sy + Math.sin(time * (0.3 + s2) + s1 * 9) * 0.4;
            float tw = 0.55f + 0.45f * Mth.sin(time * (1.5f + 3 * s2) + s1 * 20);
            float size = 0.035f + 0.07f * s1 * s1;
            double dist = Math.sqrt((x - cam.x) * (x - cam.x) + (yy - cam.y) * (yy - cam.y) + (z - cam.z) * (z - cam.z));
            size *= (float) Math.max(1, dist / 14);
            float a = 0.75f * tw * fade;
            billboard(b, x - cam.x, yy - cam.y, z - cam.z, size, right, up, a, 0.75f, 0.9f, 1f);
            if (!underneath) billboard(b, x - cam.x, 2 * fy - yy - cam.y, z - cam.z, size, right, up, a * 0.45f, 0.6f, 0.78f, 1f);
        }
        DomainDraw.drawNow(b, mv, proj, GameRenderer.getPositionColorShader());
        DomainDraw.restore();
    }

    private static void film(BufferBuilder b, float r, double a, float y, float alpha) {
        b.addVertex((float) (Math.cos(a) * r), y, (float) (Math.sin(a) * r)).setColor(0.02f, 0.05f, 0.13f, alpha);
    }

    private static void ring(BufferBuilder b, double x, float y, double z, float r, float w, float a, float cr, float cg, float cb) {
        int seg = 40;
        for (int i = 0; i < seg; i++) {
            double a0 = Math.PI * 2 * i / seg, a1 = Math.PI * 2 * (i + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            b.addVertex((float) (x + c0 * (r - w)), y, (float) (z + s0 * (r - w))).setColor(cr, cg, cb, 0f);
            b.addVertex((float) (x + c0 * r), y, (float) (z + s0 * r)).setColor(cr, cg, cb, a);
            b.addVertex((float) (x + c1 * r), y, (float) (z + s1 * r)).setColor(cr, cg, cb, a);
            b.addVertex((float) (x + c1 * (r - w)), y, (float) (z + s1 * (r - w))).setColor(cr, cg, cb, 0f);
            b.addVertex((float) (x + c0 * r), y, (float) (z + s0 * r)).setColor(cr, cg, cb, a);
            b.addVertex((float) (x + c0 * (r + w)), y, (float) (z + s0 * (r + w))).setColor(cr, cg, cb, 0f);
            b.addVertex((float) (x + c1 * (r + w)), y, (float) (z + s1 * (r + w))).setColor(cr, cg, cb, 0f);
            b.addVertex((float) (x + c1 * r), y, (float) (z + s1 * r)).setColor(cr, cg, cb, a);
        }
    }

    private static void billboard(BufferBuilder b, double x, double y, double z, float s, Vec3 right, Vec3 up, float a, float r, float g, float bl) {
        Vec3 rr = right.scale(s), uu = up.scale(s);
        b.addVertex((float) (x - rr.x - uu.x), (float) (y - rr.y - uu.y), (float) (z - rr.z - uu.z)).setColor(r, g, bl, a);
        b.addVertex((float) (x + rr.x - uu.x), (float) (y + rr.y - uu.y), (float) (z + rr.z - uu.z)).setColor(r, g, bl, a);
        b.addVertex((float) (x + rr.x + uu.x), (float) (y + rr.y + uu.y), (float) (z + rr.z + uu.z)).setColor(r, g, bl, a);
        b.addVertex((float) (x - rr.x + uu.x), (float) (y - rr.y + uu.y), (float) (z - rr.z + uu.z)).setColor(r, g, bl, a);
    }

    /** Everyone near, drawn again mirrored in the floor plane (front faces flipped with the winding). */
    private static void reflections(RenderLevelStageEvent e, Minecraft mc, Vec3 cam, double fy, float partial) {
        if (mirrorBuf == null) mirrorBuf = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
        EntityRenderDispatcher d = mc.getEntityRenderDispatcher();
        PoseStack ps = new PoseStack();
        if (new Matrix4f(RenderSystem.getModelViewMatrix()).equals(new Matrix4f(), 1e-5f)) ps.mulPose(e.getModelViewMatrix());
        ps.translate(0, 2 * (fy - cam.y), 0);
        ps.scale(1, -1, 1);
        boolean any = false;
        d.setRenderShadow(false);
        GL11.glFrontFace(GL11.GL_CW);
        try {
            for (Entity en : mc.level.entitiesForRendering()) {
                if (!(en instanceof LivingEntity) && !(en instanceof SpellFx)) continue;
                if (en.isInvisible()) continue;
                Vec3 p = en.getPosition(partial);
                if (p.y < fy - 0.6 || p.distanceToSqr(cam) > 56 * 56) continue;
                if (en instanceof SpellFx fx && "uv_overload".equals(fx.kind())) continue;
                try {
                    d.render(en, p.x - cam.x, p.y - cam.y, p.z - cam.z, Mth.lerp(partial, en.yRotO, en.getYRot()), partial, ps, mirrorBuf,
                            LightTexture.pack(12, 12));
                    any = true;
                } catch (Throwable t) {
                    // an entity renderer that cannot draw this way is left out of the mirror
                }
            }
            if (any) mirrorBuf.endBatch();
        } finally {
            GL11.glFrontFace(GL11.GL_CCW);
            d.setRenderShadow(mc.options.entityShadows().get());
        }
    }
}
