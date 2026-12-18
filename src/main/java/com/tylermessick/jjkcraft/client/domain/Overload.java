package com.tylermessick.jjkcraft.client.domain;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.spell.FxCanvas;
import com.tylermessick.jjkcraft.client.spell.SpellKinds;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Matrix4f;

import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.GLOW;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.Layer.HOT;
import static com.tylermessick.jjkcraft.client.spell.FxCanvas.argb;

/**
 * Unlimited Void's information overload ("uv_overload" SpellFx, following the frozen body for the freeze's length).
 * Seen on someone else: threads of light pouring into the head from every side and a ring of data glyphs turning round
 * it. On yourself: the info_flood screen over the whole view, streaks rushing in, columns of data and flashes of
 * scattered sights over a cold blue wash that never whites out (alpha capped at 0.8; Reduced Flashing slows it and
 * drops the flashes), easing in over 6 ticks and out over the last 6.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class Overload {
    private Overload() {}

    static final int PALE = 0xA8E6FF, WHITE = 0xEAF6FF, BLUE = 0x2E6BFF;

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    static final class Setup {
        @SubscribeEvent
        static void onClientSetup(FMLClientSetupEvent e) {
            e.enqueueWork(() -> {
                SpellKinds.register("uv_overload", Overload::world);
                SpellKinds.register("csg_floor", (fx, c) -> {}); // drawn by InkFloor with its shader
            });
        }
    }

    /** The overload as others see it: light pouring into the head. */
    static void world(SpellFx fx, FxCanvas c) {
        Minecraft mc = Minecraft.getInstance();
        Entity f = fx.follow();
        if (f == mc.player && !c.camera.isDetached()) return; // your own view gets the screen instead
        float fade = c.fade();
        if (fade <= 0) return;
        float h = Math.max(0.6f, fx.size());
        Vec3 head = new Vec3(0, h * 0.86, 0);
        float t = c.age / 20f;
        java.util.Random rnd = new java.util.Random(fx.getId() * 31L);
        int threads = 22;
        for (int i = 0; i < threads; i++) {
            double az = rnd.nextDouble() * Math.PI * 2, el = (rnd.nextDouble() - 0.35) * 1.4;
            Vec3 dir = new Vec3(Math.cos(el) * Math.cos(az), Math.sin(el), Math.cos(el) * Math.sin(az));
            float reach = h * (1.1f + rnd.nextFloat() * 1.3f);
            float speed = 1.6f + rnd.nextFloat() * 1.8f;
            for (int k = 0; k < 2; k++) {
                float ph = (t * speed + rnd.nextFloat() + k * 0.5f) % 1f;
                float a0 = 1 - ph, a1 = Math.max(0, a0 - 0.28f);
                Vec3 p0 = head.add(dir.scale(reach * a0)), p1 = head.add(dir.scale(reach * a1 + 0.05));
                float a = fade * (0.25f + 0.55f * ph);
                c.ribbon(GLOW, p0, p1, 0.07f, 0.03f, argb(a * 0.35f, BLUE), argb(a * 0.5f, PALE));
                c.ribbon(HOT, p0, p1, 0.022f, 0.012f, argb(a * 0.7f, PALE), argb(a, WHITE));
            }
        }
        // a slow ring of glyph cells turning round the head, tilted
        int cells = 16;
        float spin = t * 1.4f;
        for (int i = 0; i < cells; i++) {
            double a = spin + i * Math.PI * 2 / cells;
            double rr = h * 0.42;
            Vec3 p = head.add(Math.cos(a) * rr, Math.sin(a * 2 + t) * 0.06 + 0.12, Math.sin(a) * rr);
            float on = (Mth.sin(t * 9 + i * 2.3f) > -0.2f) ? 1 : 0.3f;
            c.billboard(HOT, p, 0.035f, 0, argb(fade * 0.6f * on, PALE));
        }
        c.billboard(GLOW, head, h * 0.32f, 0, argb(fade * 0.22f, PALE));
        c.billboard(HOT, head.add(0, 0.02, 0), h * 0.08f, 45, argb(fade * 0.35f, WHITE));
    }

    // ---------------------------------------------------------------- your own screen

    /** The local player's running overload shape, or null. */
    static SpellFx mine() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof SpellFx fx && "uv_overload".equals(fx.kind()) && fx.followId() == mc.player.getId()) return fx;
        }
        return null;
    }

    @SubscribeEvent
    static void onGui(RenderGuiEvent.Post e) {
        SpellFx fx = mine();
        // not over a locked cinematic (the expansion's title and reveal stay readable); it floods in when the lock ends
        if (fx == null || DomainShaders.infoFlood == null || com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.locked()) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        float age = fx.tickCount + partial;
        float len = Math.max(1, fx.len());
        float strength = Math.min(Mth.clamp(age / 6f, 0, 1), Mth.clamp((len - age) / 6f, 0, 1));
        if (strength <= 0) return;
        boolean reduced = JjkConfig.CLIENT_SPEC.isLoaded() && JjkConfig.REDUCED_FLASHING.get();
        var sh = DomainShaders.infoFlood;
        var w = Minecraft.getInstance().getWindow();
        DomainDraw.set(sh, "Time", Interiors.seconds(partial));
        DomainDraw.set(sh, "Strength", strength);
        DomainDraw.set(sh, "Reduced", reduced ? 1 : 0);
        DomainDraw.set(sh, "Aspect", (float) w.getWidth() / Math.max(1, w.getHeight()));
        e.getGuiGraphics().flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.addVertex(-1, -1, 0);
        b.addVertex(1, -1, 0);
        b.addVertex(1, 1, 0);
        b.addVertex(-1, 1, 0);
        DomainDraw.drawNow(b, new Matrix4f(), new Matrix4f(), sh);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** For the smoke log: strength of the local player's overload screen now (0 when none). */
    public static boolean screenOn() {
        return mine() != null;
    }
}
