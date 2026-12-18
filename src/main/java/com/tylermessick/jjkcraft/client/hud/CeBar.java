package com.tylermessick.jjkcraft.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.util.Mth;

/**
 * The CE bar (Design tab, UI and HUD): a horizontal blue-black flame bar above the hunger bar with the exact number at
 * its right end; flickers under 20%. Drawn per pixel column, so the flame is our own procedural art, not a texture.
 * Core is darker than the edge (Textures, Palettes: base cursed energy #1B1F3B, #3A5BFF, #9DB4FF).
 */
public final class CeBar implements LayeredDraw.Layer {
    public static final int WIDTH = 81;
    private static final int BODY = 5;

    // base cursed energy palette and the colorblind yellow-black alternative
    private static final int[] BASE = {0x0C0F22, 0x1B1F3B, 0x3A5BFF, 0x9DB4FF, 0xDCE6FF};
    private static final int[] COLORBLIND = {0x0F0C00, 0x2A2300, 0xC9A600, 0xFFE66B, 0xFFF6C8};

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.isSpectator()) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        if (!d.origin.hasCe() || ClientNet.maxCe <= 0) return;

        int w = g.guiWidth(), h = g.guiHeight();
        int right = mc.gui.rightHeight;
        int x0 = w / 2 + 10;
        int y = h - right + 3; // top of the bar body, on the row above hunger
        mc.gui.rightHeight += 10;

        float t = mc.gui.getGuiTicks() + delta.getGameTimeDeltaPartialTick(true);
        float frac = Mth.clamp(d.ce / ClientNet.maxCe, 0f, 1f);
        boolean colorblind = JjkConfig.CLIENT_SPEC.isLoaded() && JjkConfig.CE_COLORBLIND_PALETTE.get();
        float scale = JjkConfig.CLIENT_SPEC.isLoaded() ? JjkConfig.HUD_SCALE.get().floatValue() : 1f;
        draw(g, mc.font, x0, y, frac, d.ce, d.gradeIndex, t, colorblind ? COLORBLIND : BASE, scale);
    }

    /** Draws the bar with its top-left body corner at (x0, y). Public so the smoke scene and previews share it. */
    public static void draw(GuiGraphics g, Font font, int x0, int y, float frac, float ce, int grade, float t, int[] pal, float scale) {
        g.pose().pushPose();
        if (scale != 1f) {
            g.pose().translate(x0, y + BODY, 0);
            g.pose().scale(scale, scale, 1f);
            g.pose().translate(-x0, -(y + BODY), 0);
        }
        RenderSystem.enableBlend();
        float alpha = 1f;
        if (frac < 0.2f) {
            // flicker: fast irregular dips, deeper the emptier the pool
            float n = noise(t * 0.9f) * 0.6f + noise(t * 2.3f + 7f) * 0.4f;
            alpha = 0.45f + 0.55f * Mth.clamp(n + frac * 2.5f, 0f, 1f);
        }

        // frame and empty track
        g.fill(x0 - 1, y - 1, x0 + WIDTH + 1, y + BODY + 1, argb(0.75f, 0x05060C));
        g.fill(x0, y, x0 + WIDTH, y + BODY, argb(0.55f, pal[1]));
        g.fill(x0, y + BODY - 1, x0 + WIDTH, y + BODY, argb(0.35f, pal[0]));

        int len = Math.round(WIDTH * frac);
        for (int i = 0; i < len; i++) {
            int x = x0 + i;
            float edge = i >= len - 3 ? 1f : 0f;
            float flow = noise(i * 0.42f - t * 0.33f) * 0.55f + noise(i * 0.17f + t * 0.21f + 3f) * 0.45f;
            float shimmer = frac >= 0.999f && ((i - t * 1.2f) % 70 + 70) % 70 < 3 ? 1f : 0f;
            // body: bright rim on top, dark core in the middle, mid rim underneath (darker core than edge)
            g.fill(x, y, x + 1, y + 1, argb(alpha, lerp(pal[3], pal[4], Math.max(edge, shimmer) * 0.85f + flow * 0.15f)));
            g.fill(x, y + 1, x + 1, y + 2, argb(alpha, lerp(pal[2], pal[3], 0.2f + flow * 0.5f)));
            g.fill(x, y + 2, x + 1, y + 3, argb(alpha, lerp(pal[0], pal[1], 0.55f + flow * 0.45f)));
            g.fill(x, y + 3, x + 1, y + 4, argb(alpha, lerp(pal[1], pal[2], 0.3f + flow * 0.35f)));
            g.fill(x, y + 4, x + 1, y + 5, argb(alpha, lerp(pal[2], pal[3], 0.25f)));
            // flame tongues: sharp peaks, mid at the base fading to a light, thin tip
            float peak = flow * flow * 1.25f;
            int tip = Math.round(peak * 5.5f + edge * 1.5f + shimmer);
            for (int k = 1; k <= tip; k++) {
                float f = (float) k / (tip + 1);
                int c = k == tip ? lerp(pal[3], pal[4], 0.3f) : lerp(pal[2], pal[3], f);
                g.fill(x, y - k, x + 1, y - k + 1, argb(alpha * (0.9f - 0.65f * f), c));
            }
        }
        if (len > 0 && len < WIDTH) {
            // soft glow just past the leading edge
            g.fill(x0 + len, y, x0 + len + 1, y + BODY, argb(alpha * 0.45f, pal[3]));
        }
        // embers: a few sparks that peel off the flame and drift up
        if (len > 4) {
            for (int s = 0; s < 4; s++) {
                float cycle = 36f + s * 7f;
                float phase = ((t + s * 13.7f) % cycle) / cycle;
                int seed = (int) Math.floor((t + s * 13.7f) / cycle) * 31 + s * 977;
                int col = Math.floorMod(seed * 2654435 + 12345, len);
                float rise = phase * 10f;
                float drift = Mth.sin(phase * 6.28f + s) * 1.5f;
                int ex = x0 + col + Math.round(drift), ey = y - 3 - Math.round(rise);
                g.fill(ex, ey, ex + 1, ey + 1, argb(alpha * (1f - phase) * 0.9f, s % 2 == 0 ? pal[3] : pal[4]));
            }
        }

        // grade seal: a small diamond left of the bar
        int sx = x0 - 10, sy = y + 2;
        for (int r = -6; r <= 6; r++) {
            int half = 6 - Math.abs(r);
            g.fill(sx - half, sy + r, sx + half + 1, sy + r + 1, argb(0.9f, Math.abs(r) >= 5 ? pal[3] : pal[1]));
        }
        for (int r = -5; r <= 5; r++) {
            int half = 5 - Math.abs(r);
            g.fill(sx - half, sy + r, sx + half + 1, sy + r + 1, argb(0.95f, pal[0]));
        }
        String gl = switch (grade) { case 0 -> "4"; case 1 -> "3"; case 2 -> "2"; case 3 -> "S1"; case 4 -> "1"; default -> "S"; };
        float gs = gl.length() == 1 ? 1f : 0.7f;
        g.pose().pushPose();
        g.pose().translate(sx + 0.5f, sy + 0.5f - 3.5f * gs, 0);
        g.pose().scale(gs, gs, 1f);
        g.drawString(font, gl, -(font.width(gl) - 1) / 2f, 0, 0xFF000000 | pal[3], false);
        g.pose().popPose();

        // exact number at the right end
        String num = Integer.toString((int) Math.floor(ce));
        g.drawString(font, num, x0 + WIDTH + 3, y - 2, argb(Math.max(alpha, 0.6f), pal[3]), true);
        RenderSystem.disableBlend();
        g.pose().popPose();
    }

    private static float noise(float x) {
        // smooth value noise in 0..1 from three incommensurate sines
        return (Mth.sin(x) * 0.5f + Mth.sin(x * 1.73f + 1.1f) * 0.3f + Mth.sin(x * 3.11f + 2.7f) * 0.2f) * 0.5f + 0.5f;
    }

    private static int lerp(int a, int b, float f) {
        f = Mth.clamp(f, 0f, 1f);
        int r = (int) Mth.lerp(f, (a >> 16) & 255, (b >> 16) & 255);
        int gg = (int) Mth.lerp(f, (a >> 8) & 255, (b >> 8) & 255);
        int bb = (int) Mth.lerp(f, a & 255, b & 255);
        return (r << 16) | (gg << 8) | bb;
    }

    private static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF);
    }
}
