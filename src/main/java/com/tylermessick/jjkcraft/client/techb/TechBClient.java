package com.tylermessick.jjkcraft.client.techb;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.handsign.HandSigns;
import com.tylermessick.jjkcraft.client.hud.MiniFont;
import com.tylermessick.jjkcraft.client.hud.TechniqueBar;
import com.tylermessick.jjkcraft.client.spell.techb.Shrapnel;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.boogie.BwFx;
import com.tylermessick.jjkcraft.move.ratio.RaFx;
import com.tylermessick.jjkcraft.net.TechBNet.S2CTechB;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Client side of the M5-b techniques: the owner's HUD state (Throat Strain and silence, the Curse Roster, Overtime),
 * Sleep's blackout, the clap hand sign on every Boogie Woogie clap (Brother Rush claps three times in one cast), and
 * the real block models of Collapse's shrapnel.
 */
public final class TechBClient {
    private TechBClient() {}

    public record RosterEntry(String curse, int grade, boolean out) {}

    public static int strain;
    public static long silenceEnd;
    public static final List<RosterEntry> ROSTER = new ArrayList<>();
    public static int selected;
    public static boolean overtime;
    private static long blackoutStart = -1;
    private static int blackoutLen;

    private static final Set<Integer> CLAPS = new HashSet<>();

    public static void onState(S2CTechB p) {
        Minecraft mc = Minecraft.getInstance();
        CompoundTag t = p.tag();
        if (p.kind() == S2CTechB.BLACKOUT) {
            blackoutStart = mc.level == null ? 0 : mc.level.getGameTime();
            blackoutLen = t.getInt("t");
            return;
        }
        strain = t.getInt("strain");
        silenceEnd = t.contains("silenceEnd") ? t.getLong("silenceEnd") : 0;
        ROSTER.clear();
        for (Tag x : t.getList("roster", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            ROSTER.add(new RosterEntry(c.getString("curse"), c.getInt("grade"), c.getBoolean("out")));
        }
        selected = t.getInt("selected");
        overtime = t.getBoolean("overtime");
    }

    static String technique(Minecraft mc) {
        if (mc.player == null) return "";
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        return d.technique == null ? "" : d.technique.getPath();
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Mod {
        @SubscribeEvent
        static void layers(RegisterGuiLayersEvent e) {
            e.registerAbove(VanillaGuiLayers.HOTBAR, JjkCraft.id("techb_hud"), TechBClient::hud);
            e.registerBelow(VanillaGuiLayers.CROSSHAIR, JjkCraft.id("techb_blackout"), TechBClient::blackout);
        }
    }

    @EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
    public static final class Game {
        @SubscribeEvent
        static void tick(ClientTickEvent.Post e) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                CLAPS.clear();
                return;
            }
            // every Boogie Woogie clap shows the clap sign on its caster (a cast's first clap also starts it from the move file)
            for (Entity x : mc.level.entitiesForRendering()) {
                if (!(x instanceof SpellFx fx) || !BwFx.CLAP.equals(fx.kind()) || fx.ownerId() < 0) continue;
                if (CLAPS.add(fx.getId()) && fx.tickCount < 4) HandSigns.start(fx.ownerId(), "clap", fx.getId());
            }
            if (CLAPS.size() > 256) CLAPS.clear();
        }

        // ------------------------------------------------------------ Collapse shrapnel: the real blocks

        @SubscribeEvent
        static void onRenderStage(RenderLevelStageEvent e) {
            if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
            Vec3 cam = e.getCamera().getPosition();
            PoseStack pose = e.getPoseStack();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
            boolean any = false;
            pose.pushPose();
            if (new Matrix4f(RenderSystem.getModelViewMatrix()).equals(new Matrix4f(), 1e-5f)) pose.mulPose(e.getModelViewMatrix());
            for (Entity en : mc.level.entitiesForRendering()) {
                if (!(en instanceof SpellFx fx) || !RaFx.SHRAPNEL.equals(fx.kind())) continue;
                BlockState state = Block.stateById(fx.style());
                if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) continue;
                float age = fx.tickCount + partial;
                Shrapnel.State s = Shrapnel.at(fx, age);
                float sc = s.scale();
                if (sc <= 0.01f || s.pos().distanceToSqr(cam) > 64 * 64) continue;
                Vec3 ax = Shrapnel.spinAxis(fx);
                pose.pushPose();
                pose.translate(s.pos().x - cam.x, s.pos().y - cam.y, s.pos().z - cam.z);
                pose.mulPose(Axis.of(new Vector3f((float) ax.x, (float) ax.y, (float) ax.z)).rotationDegrees(s.spin()));
                pose.scale(sc, sc, sc);
                pose.translate(-0.5, -0.5, -0.5);
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(s.pos()));
                int block = Math.max(LightTexture.block(light), 8), sky = LightTexture.sky(light);
                try {
                    mc.getBlockRenderer().renderSingleBlock(state, pose, buf, LightTexture.pack(block, sky), OverlayTexture.NO_OVERLAY);
                    any = true;
                } catch (Throwable t) {
                    // a block model that cannot draw loose is skipped
                }
                pose.popPose();
            }
            pose.popPose();
            if (any) buf.endBatch();
        }
    }

    // ---------------------------------------------------------------- HUD

    private static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    /** Roster ball colours by curse tier (Grade 4 .. Special): curse green rising into the technique's violet. */
    public static final int[] TIER = {0x5E7F62, 0x3FD18A, 0x7FD6C2, 0x9B6FD0, 0xD25BE0};

    static void hud(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) return;
        String tech = technique(mc);
        int[] o = TechniqueBar.origin(mc, g.guiWidth(), g.guiHeight());
        int x = o[0], y = o[1] - 9;
        long now = mc.level.getGameTime();
        float t = mc.gui.getGuiTicks() + delta.getGameTimeDeltaPartialTick(true);
        switch (tech) {
            case "cursed_speech" -> strainBar(g, mc, x, y, now, t);
            case "cursed_spirit_manipulation" -> roster(g, mc, x, y - 4, t);
            case "ratio" -> {
                if (overtime) {
                    float pulse = 0.75f + 0.25f * Mth.sin(t * 0.25f);
                    label(g, mc, Component.translatable("jjkcraft.hud.overtime"), x, y, argb(pulse, 0xE0B040));
                }
            }
            default -> {}
        }
    }

    private static void strainBar(GuiGraphics g, Minecraft mc, int x, int y, long now, float t) {
        int w = TechniqueBar.WIDTH, h = 4;
        boolean silenced = silenceEnd > now;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xC0080C10);
        g.fill(x, y, x + w, y + h, 0xFF101820);
        float f = Mth.clamp(strain / 100f, 0, 1);
        int fw = Math.round(w * f);
        for (int i = 0; i < fw; i++) {
            float k = i / (float) w;
            int c = k < 0.6f ? lerp(0x2F6F6A, 0x7FC8B8, k / 0.6f) : k < 0.85f ? lerp(0x7FC8B8, 0xE0C060, (k - 0.6f) / 0.25f) : lerp(0xE0C060, 0xD8402E, (k - 0.85f) / 0.15f);
            g.fill(x + i, y, x + i + 1, y + h, 0xFF000000 | c);
        }
        for (int q = 1; q < 4; q++) g.fill(x + w * q / 4, y, x + w * q / 4 + 1, y + h, 0x60000000);
        if (silenced) {
            float pulse = 0.65f + 0.35f * Mth.sin(t * 0.3f);
            g.fill(x, y, x + w, y + h, argb(0.55f * pulse, 0x6A0E10));
            long s = (silenceEnd - now + 19) / 20;
            label(g, mc, Component.translatable("jjkcraft.hud.silenced", s), x, y - 8, argb(1, 0xE8564A));
        } else {
            label(g, mc, Component.translatable("jjkcraft.hud.strain", strain), x, y - 8, argb(0.9f, strain >= 85 ? 0xE8564A : 0xBDEBE4));
        }
    }

    private static void roster(GuiGraphics g, Minecraft mc, int x, int y, float t) {
        int cell = 12, gap = 1;
        int slot = 0;
        for (int i = 0; i < ROSTER.size() && slot < 8; i++) {
            RosterEntry e = ROSTER.get(i);
            int span = e.grade() >= 5 ? 2 : 1;
            int cx = x + slot * (cell + gap), cw = span * cell + (span - 1) * gap;
            boolean sel = i == Math.floorMod(selected, Math.max(1, ROSTER.size()));
            g.fill(cx, y, cx + cw, y + cell, sel ? 0xE0D9C8F0 : 0xB0140E1C);
            g.fill(cx + 1, y + 1, cx + cw - 1, y + cell - 1, 0xFF0E0A14);
            int tier = com.tylermessick.jjkcraft.entity.curse.CurseGrades.tier(e.grade());
            int col = TIER[tier];
            float a = e.out() ? 0.35f : 1f;
            int mx = cx + cw / 2, my = y + cell / 2;
            // a small shaded ball: dark rim, body, highlight
            g.fill(mx - 3, my - 3, mx + 3, my + 3, argb(a, lerp(col, 0x0E0A14, 0.55f)));
            g.fill(mx - 3, my - 2, mx + 3, my + 2, argb(a, col));
            g.fill(mx - 2, my - 3, mx + 2, my + 3, argb(a, col));
            g.fill(mx - 2, my - 2, mx, my, argb(a, lerp(col, 0xFFFFFF, 0.45f)));
            if (e.out()) MiniFont.draw(g, "OUT", cx + 1, y + cell - 5, 0xFFB89BD9, 0);
            slot += span;
        }
        for (; slot < 8; slot++) {
            int cx = x + slot * (cell + gap);
            g.fill(cx, y, cx + cell, y + cell, 0x70140E1C);
            g.fill(cx + 1, y + 1, cx + cell - 1, y + cell - 1, 0x500E0A14);
        }
        if (!ROSTER.isEmpty()) {
            RosterEntry e = ROSTER.get(Math.floorMod(selected, ROSTER.size()));
            label(g, mc, Component.translatable("entity.jjkcraft." + e.curse()), x, y - 8, 0xFFB89BD9);
        }
    }

    /** A small (0.75 scale) shadowed text label with its top-left at (x, y). */
    private static void label(GuiGraphics g, Minecraft mc, Component text, int x, int y, int argb) {
        PoseStack ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 0);
        ps.scale(0.75f, 0.75f, 1);
        g.drawString(mc.font, text, 0, 0, argb, true);
        ps.popPose();
    }

    static int lerp(int a, int b, float k) {
        k = Mth.clamp(k, 0, 1);
        int r = (int) Mth.lerp(k, (a >> 16) & 255, (b >> 16) & 255), gg = (int) Mth.lerp(k, (a >> 8) & 255, (b >> 8) & 255), bl = (int) Mth.lerp(k, a & 255, b & 255);
        return (r << 16) | (gg << 8) | bl;
    }

    // ---------------------------------------------------------------- Sleep's blackout

    static void blackout(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (blackoutStart < 0 || mc.level == null) return;
        float t = mc.level.getGameTime() - blackoutStart + delta.getGameTimeDeltaPartialTick(true);
        if (t > blackoutLen + 8) {
            blackoutStart = -1;
            return;
        }
        float a = t < 3 ? t / 3 : t < blackoutLen ? 1 : 1 - (t - blackoutLen) / 8;
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), argb(Mth.clamp(a, 0, 1) * 0.97f, 0x020304));
    }

    public static void clear() {
        ROSTER.clear();
        strain = 0;
        silenceEnd = 0;
        overtime = false;
        blackoutStart = -1;
    }
}
