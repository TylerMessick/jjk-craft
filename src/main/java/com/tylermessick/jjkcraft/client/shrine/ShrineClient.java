package com.tylermessick.jjkcraft.client.shrine;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.shrine.Sr;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;

/**
 * Shrine on the client, outside the SpellFx kinds:
 * <ul>
 * <li>Malevolent Shrine's prop: the shrine rises behind the caster out of the ground at the domain's centre (built from
 * cubes in {@link ShrineProp}, solid, depth-tested) and sinks at the collapse; seen by everyone in range.</li>
 * <li>Inside the domain the sky turns blood red under bands of black cloud ({@link BloodSky}), and the fog with it.</li>
 * <li>World-Cutting Slash: the screen itself splits along the cut's diagonal for 4 frames (within 64 blocks).</li>
 * <li>Takeover: the local player's input is locked (moves, attacks, use, mouse look) and the view tinted red.</li>
 * <li>HUD: the Vessel's 20 finger pips and the Takeover meter, left of the hotbar.</li>
 * </ul>
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class ShrineClient {
    private ShrineClient() {}

    public static final String INTERIOR = "jjkcraft:malevolent_shrine";

    public static long takeoverUntil = -1;
    /** Frames of the screen split still to show, and its angle (degrees, screen space). */
    public static int splitFrames;
    static float splitAngle;
    private static int lastSplitFx = -1;
    private static TextureTarget copy;

    public static void onTakeover(boolean on, int ticks) {
        Minecraft mc = Minecraft.getInstance();
        takeoverUntil = on && mc.level != null ? mc.level.getGameTime() + ticks : -1;
    }

    public static boolean takenOver() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && takeoverUntil > mc.level.getGameTime();
    }

    // ---------------------------------------------------------------- Takeover input lock

    @SubscribeEvent
    static void onInput(MovementInputUpdateEvent e) {
        if (!takenOver()) return;
        var in = e.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    @SubscribeEvent
    static void onInteract(InputEvent.InteractionKeyMappingTriggered e) {
        if (!takenOver()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    @SubscribeEvent
    static void onTurn(CalculatePlayerTurnEvent e) {
        if (takenOver()) e.setMouseSensitivity(-1.0 / 3.0); // the turn formula's zero
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        // a new World-Cutting Slash within 64 blocks splits the screen
        for (Entity en : mc.level.entitiesForRendering()) {
            if (en instanceof SpellFx fx && Sr.WORLD_CUT.equals(fx.kind()) && fx.tickCount <= 2 && fx.getId() != lastSplitFx
                    && fx.distanceToSqr(mc.player) < 64 * 64) {
                lastSplitFx = fx.getId();
                splitFrames = 4;
                splitAngle = 180f - Sr.roll(fx.style());
            }
        }
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        takeoverUntil = -1;
        splitFrames = 0;
        com.tylermessick.jjkcraft.client.spell.shrine.Grooves.clear();
    }

    // ---------------------------------------------------------------- the domain: prop and sky

    static SpellFx domainFx() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        for (Entity en : mc.level.entitiesForRendering()) {
            if (en instanceof SpellFx fx && Sr.DOMAIN.equals(fx.kind()) && !fx.isRemoved()) return fx;
        }
        return null;
    }

    @SubscribeEvent
    static void onStage(RenderLevelStageEvent e) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            if (Interiors.in(INTERIOR)) BloodSky.draw(e, Interiors.fade(partial), Interiors.seconds(partial));
            return;
        }
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            Cracks.draw(e, partial);
            return;
        }
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        SpellFx fx = domainFx();
        if (fx == null) return;
        float age = fx.tickCount + partial;
        float rise = ShrineProp.ease(age / 32f);
        if (fx.len() > 0) rise = Math.min(rise, 1 - ShrineProp.ease((age - fx.len()) / 22f));
        if (rise <= 0.001f) return;
        Vec3 dir = fx.aimDir();
        Vec3 f = new Vec3(dir.x, 0, dir.z).normalize();
        Vec3 origin = fx.getPosition(partial).subtract(f.scale(ShrineProp.BEHIND));
        ShrineProp.render(e, origin, (float) Math.toDegrees(Math.atan2(f.x, f.z)), rise, age);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFogColor(ViewportEvent.ComputeFogColor e) {
        if (!Interiors.in(INTERIOR)) return;
        float k = Interiors.fade((float) e.getPartialTick());
        e.setRed(Mth.lerp(k, e.getRed(), 0.30f));
        e.setGreen(Mth.lerp(k, e.getGreen(), 0.015f));
        e.setBlue(Mth.lerp(k, e.getBlue(), 0.02f));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onFog(ViewportEvent.RenderFog e) {
        if (!Interiors.in(INTERIOR)) return;
        e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance(), 24f));
        e.setFarPlaneDistance(Math.min(e.getFarPlaneDistance(), 140f));
        e.setCanceled(true);
    }

    // ---------------------------------------------------------------- GUI: split, takeover tint, finger pips

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class ModBus {
        @SubscribeEvent
        static void layers(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.HOTBAR, JjkCraft.id("shrine_fingers"), (g, dt) -> pips(g));
        }
    }

    @SubscribeEvent
    static void onGui(RenderGuiEvent.Pre e) {
        GuiGraphics g = e.getGuiGraphics();
        if (splitFrames > 0) {
            try {
                split(g);
            } catch (Throwable t) {
                JjkCraft.LOG.error("world cut screen split failed", t);
                splitFrames = 0;
            }
            splitFrames--;
        }
        if (takenOver()) tint(g, e.getPartialTick().getGameTimeDeltaPartialTick(true));
    }

    /** Copies the frame and draws it back as two halves pushed apart across a diagonal, with a black gap and a hairline. */
    static void split(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        var main = mc.getMainRenderTarget();
        int w = main.width, h = main.height;
        if (copy == null || copy.width != w || copy.height != h) {
            if (copy != null) copy.destroyBuffers();
            copy = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, w, h, 0, 0, w, h, GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        main.bindWrite(false);
        float gw = g.guiWidth(), gh = g.guiHeight();
        double a = Math.toRadians(splitAngle);
        float dx = (float) Math.cos(a), dy = (float) Math.sin(a);   // along the line
        float nx = -dy, ny = dx;                                     // across it
        float cx = gw / 2, cy = gh / 2;
        float push = 4f + 2.5f * splitFrames;
        g.fill(0, 0, (int) gw, (int) gh, 0xFF000000);
        g.flush();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, copy.getColorTextureId());
        RenderSystem.disableBlend();
        Matrix4f m = g.pose().last().pose();
        for (int side = -1; side <= 1; side += 2) {
            float[][] poly = clip(gw, gh, cx, cy, nx * side, ny * side);
            if (poly.length < 3) continue;
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_TEX);
            float ox = nx * side * push + dx * side * push * 0.5f, oy = ny * side * push + dy * side * push * 0.5f;
            for (float[] p : poly) b.addVertex(m, p[0] + ox, p[1] + oy, 0).setUv(p[0] / gw, 1 - p[1] / gh);
            MeshData md = b.build();
            if (md != null) BufferUploader.drawWithShader(md);
        }
        // the hairline down the gap
        float L = gw + gh;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float t = 0.6f;
        b.addVertex(m, cx - dx * L - nx * t, cy - dy * L - ny * t, 0).setColor(0.93f, 0.88f, 0.8f, 1f);
        b.addVertex(m, cx + dx * L - nx * t, cy + dy * L - ny * t, 0).setColor(0.93f, 0.88f, 0.8f, 1f);
        b.addVertex(m, cx + dx * L + nx * t, cy + dy * L + ny * t, 0).setColor(0.93f, 0.88f, 0.8f, 1f);
        b.addVertex(m, cx - dx * L + nx * t, cy - dy * L + ny * t, 0).setColor(0.93f, 0.88f, 0.8f, 1f);
        MeshData md = b.build();
        if (md != null) BufferUploader.drawWithShader(md);
        RenderSystem.enableBlend();
    }

    /** The screen rectangle clipped to the half-plane (p - c) . n >= 0. */
    static float[][] clip(float w, float h, float cx, float cy, float nx, float ny) {
        float[][] r = {{0, 0}, {w, 0}, {w, h}, {0, h}};
        java.util.List<float[]> out = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            float[] p = r[i], q = r[(i + 1) % 4];
            float dp = (p[0] - cx) * nx + (p[1] - cy) * ny, dq = (q[0] - cx) * nx + (q[1] - cy) * ny;
            if (dp >= 0) out.add(p);
            if ((dp >= 0) != (dq >= 0)) {
                float t = dp / (dp - dq);
                out.add(new float[]{p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t});
            }
        }
        return out.toArray(new float[0][]);
    }

    /** A body that is not yours: the view stained red, darkest at the edges, pulsing. */
    static void tint(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        float t = (mc.level.getGameTime() + partial) / 20f;
        float pulse = 0.5f + 0.5f * Mth.sin(t * 3.2f);
        int a = (int) (64 + 28 * pulse);
        g.fill(0, 0, w, h, (a << 24) | 0x5A0000);
        int edge = h / 4;
        g.fillGradient(0, 0, w, edge, 0xB0100000, 0x00100000);
        g.fillGradient(0, h - edge, w, h, 0x00100000, 0xB0100000);
        g.drawCenteredString(mc.font, Component.translatable("jjkcraft.hud.takeover"), w / 2, h / 2 - 40, 0xFFFF2A3D);
    }

    static void pips(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        if (d.origin != Origin.VESSEL) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int x0 = w / 2 - 91 - 8 - 20 * 4, y0 = h - 15;
        for (int i = 0; i < 20; i++) {
            boolean eaten = d.fingerMask != 0 ? (d.fingerMask & (1 << i)) != 0 : i < d.fingers;
            int x = x0 + i * 4;
            g.fill(x - 1, y0 - 1, x + 3, y0 + 7, 0xC0050000);
            g.fill(x, y0, x + 2, y0 + 6, eaten ? 0xFF8B0000 : 0xFF2A1A1A);
            if (eaten) g.fill(x, y0, x + 2, y0 + 1, 0xFFFF2A3D);
        }
        // the Takeover meter under the pips
        int len = 20 * 4 - 1;
        g.fill(x0 - 1, y0 + 8, x0 + len, y0 + 11, 0xC0050000);
        int fill = Math.round(len * Mth.clamp(d.takeover / 100f, 0, 1));
        g.fill(x0, y0 + 9, x0 + fill, y0 + 10, takenOver() ? 0xFFFF2A3D : 0xFFB0102A);
    }
}
