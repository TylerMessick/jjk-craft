package com.tylermessick.jjkcraft.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

import java.util.Optional;

/**
 * Domain gem (Design tab, HUD): a faceted diamond left of the hotbar that fills with the technique's palette as the
 * pool reaches the domain's cost, glows when the domain can be expanded, drains with the domain's timer while yours is
 * up, and cracks during burnout (with the countdown above it). Also draws the sure-hit warning: red screen edges while
 * you stand inside someone else's active domain without a counter.
 */
public final class DomainGem implements LayeredDraw.Layer {
    public static final int R = 9;
    /** Crack path in gem-local pixels (from the top facet down to the lower right), drawn during burnout. */
    private static final int[][] CRACK = {{-1, -7}, {0, -5}, {-2, -3}, {-1, -1}, {1, 0}, {0, 2}, {2, 3}, {1, 5}, {3, 6}};
    private static final int[][] CRACK_B = {{-1, -1}, {-3, 0}, {-4, 2}, {-6, 3}};

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        float t = mc.gui.getGuiTicks() + delta.getGameTimeDeltaPartialTick(true);
        sureHitWarning(g, mc, d, t);
        Optional<DomainDef> def = Moves.technique(mc.level.registryAccess(), d).flatMap(tc -> tc.domain())
                .flatMap(id -> JjkRegistries.domain(mc.level.registryAccess(), id.contains(":") ? ResourceLocation.parse(id) : JjkCraft.id(id)));
        if (def.isEmpty()) return;
        int[] c = center(mc, g.guiWidth(), g.guiHeight());
        draw(g, mc, d, def.get(), c[0], c[1], t);
    }

    /** Gem centre for a GUI of w x h: left of the hotbar, clear of the off-hand slot and the attack indicator. */
    public static int[] center(Minecraft mc, int w, int h) {
        int x = w / 2 - 91 - 6 - R;
        boolean leftArm = mc.player != null && mc.player.getMainArm() == HumanoidArm.LEFT;
        if (mc.player != null && !mc.player.getOffhandItem().isEmpty() && !leftArm) x -= 29;
        if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR && leftArm) x -= 20;
        return new int[]{x, h - 11};
    }

    public static void draw(GuiGraphics g, Minecraft mc, SorcererData d, DomainDef def, int cx, int cy, float t) {
        long now = mc.level.getGameTime();
        Pal pal = Pal.of(def.technique());
        int unlock = Moves.get(mc.level.registryAccess(), "domain_expansion").map(m -> m.unlock().grade()).orElse(4);
        boolean locked = d.gradeIndex < unlock;
        boolean burnout = d.burnedOut(now);
        float cost = def.ce();
        float fill = cost <= 0 ? 1f : Mth.clamp(d.ce / cost, 0f, 1f);
        boolean mine = ClientDomainState.active() && ClientDomainState.ownerEntityId == mc.player.getId();
        boolean castable = !locked && !burnout && fill >= 1f && !d.simpleDomainOn && !d.amplificationOn && !mine;
        RenderSystem.enableBlend();

        // domain up: the gem drains with the timer in the accent colour
        int fillCol = pal.mid(), fillHi = pal.light();
        if (mine) {
            int ph = ClientDomainState.phase;
            if (ph == S2CDomainState.ACTIVE && ClientDomainState.endTick > ClientDomainState.startTick) {
                long left = ClientDomainState.endTick - now;
                long total = Math.max(1, ClientDomainState.endTick - ClientDomainState.phaseSince);
                fill = Mth.clamp(left / (float) total, 0f, 1f);
            } else fill = 1f;
            fillCol = Pal.lerp(pal.mid(), pal.accent(), 0.5f);
            fillHi = pal.accent();
        }

        // glow behind a castable gem (or a running domain): two soft diamond halos that breathe
        if (castable || mine) {
            float pulse = 0.55f + 0.45f * Mth.sin(t * 0.18f);
            diamond(g, cx, cy, R + 3, argb(0.10f * pulse, pal.light()));
            diamond(g, cx, cy, R + 2, argb(0.20f * pulse, pal.light()));
        }
        // rim, then the dark body
        int rim = locked ? 0x3A3C46 : burnout ? 0x6A6E78 : castable ? Pal.lerp(pal.mid(), pal.light(), 0.6f) : Pal.lerp(pal.dark(), pal.mid(), 0.6f);
        diamond(g, cx, cy, R, argb(0.95f, 0x05060A));
        diamond(g, cx, cy, R - 1, argb(0.9f, rim));
        diamond(g, cx, cy, R - 2, argb(0.92f, Pal.lerp(0x0A0B12, pal.dark(), burnout ? 0.1f : 0.45f)));

        // fill from the bottom up, brighter toward the surface, with a lit surface line
        if (!locked) {
            int inner = R - 2;
            int top = cy + inner - Math.round(fill * (2 * inner + 1)) + 1;
            for (int y = cy - inner; y <= cy + inner; y++) {
                if (y < top) continue;
                int hw = inner - Math.abs(y - cy);
                if (hw < 0) continue;
                float k = 1f - (y - top) / (float) Math.max(1, 2 * inner);
                int col = burnout ? Pal.lerp(0x2A2C34, 0x4A4D58, k) : Pal.lerp(Pal.shade(fillCol, 0.55f), fillCol, k);
                g.fill(cx - hw, y, cx + hw + 1, y + 1, argb(0.95f, col));
                if (y == top && fill < 1f && !burnout) {
                    float wave = 0.6f + 0.4f * Mth.sin(t * 0.3f);
                    g.fill(cx - hw, y, cx + hw + 1, y + 1, argb(0.75f * wave, fillHi));
                }
            }
        }
        // facets: a lit upper-left edge and a dark lower-right edge, and a small glint
        for (int i = 1; i < R - 2; i++) {
            g.fill(cx - i, cy - (R - 2) + i, cx - i + 1, cy - (R - 2) + i + 1, argb(burnout ? 0.18f : 0.45f, 0xFFFFFF));
            g.fill(cx + i, cy + (R - 2) - i, cx + i + 1, cy + (R - 2) - i + 1, argb(0.35f, 0x000000));
        }
        if (castable) {
            float gl = (t * 0.05f) % 1f;
            int gy = cy - (R - 3) + Math.round(gl * (2 * R - 6));
            int hw = Math.max(0, R - 3 - Math.abs(gy - cy));
            g.fill(cx - hw / 2, gy, cx + hw / 2 + 1, gy + 1, argb(0.5f * (1 - Math.abs(gl - 0.5f) * 2), 0xFFFFFF));
        }
        // burnout: cracked, with the countdown above it
        if (burnout) {
            crack(g, cx, cy, CRACK);
            crack(g, cx, cy, CRACK_B);
            int secs = (int) Math.ceil((d.burnoutUntil - now) / 20.0);
            String s = Integer.toString(secs);
            MiniFont.draw(g, s, cx - MiniFont.width(s) / 2, cy - R - 7, 0xFFFF5A5A, 0xC0000000);
        } else if (mine && ClientDomainState.phase == S2CDomainState.ACTIVE) {
            String s = Integer.toString((int) Math.ceil(Math.max(0, ClientDomainState.endTick - now) / 20.0));
            MiniFont.draw(g, s, cx - MiniFont.width(s) / 2, cy - R - 7, argb(1f, pal.light()), 0xC0000000);
        } else if (mine) {
            // casting, clashing or building: the full gem glows, no number
        } else if (locked) {
            MiniFont.draw(g, "G1", cx - MiniFont.width("G1") / 2, cy - R - 7, 0xFFB0866A, 0xC0000000);
        } else if (!castable) {
            String s = Integer.toString(Math.round(cost));
            MiniFont.draw(g, s, cx - MiniFont.width(s) / 2, cy - R - 7, d.ce >= cost ? 0xFFD8E2F0 : 0xFFFF5A5A, 0xC0000000);
        }
        MiniFont.draw(g, "G", cx + R - 3, cy + R - 4, locked ? 0x80E8ECF4 : 0xF0E8ECF4, 0xD0000000);
        RenderSystem.disableBlend();
        g.setColor(1f, 1f, 1f, 1f);
    }

    private static void crack(GuiGraphics g, int cx, int cy, int[][] pts) {
        for (int i = 0; i + 1 < pts.length; i++) {
            int x0 = pts[i][0], y0 = pts[i][1], x1 = pts[i + 1][0], y1 = pts[i + 1][1];
            int n = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
            for (int s = 0; s <= n; s++) {
                int x = cx + Math.round(Mth.lerp(n == 0 ? 0 : s / (float) n, x0, x1));
                int y = cy + Math.round(Mth.lerp(n == 0 ? 0 : s / (float) n, y0, y1));
                g.fill(x, y, x + 1, y + 1, 0xF0050608);
                g.fill(x + 1, y, x + 2, y + 1, 0x60C8CCD8);
            }
        }
    }

    /** A filled diamond of half-diagonal {@code r} centred on (cx, cy). */
    static void diamond(GuiGraphics g, int cx, int cy, int r, int argb) {
        for (int y = -r; y <= r; y++) {
            int hw = r - Math.abs(y);
            g.fill(cx - hw, cy + y, cx + hw + 1, cy + y + 1, argb);
        }
    }

    /** Red screen edges while inside an enemy domain's sure-hit with no counter up. */
    private static void sureHitWarning(GuiGraphics g, Minecraft mc, SorcererData d, float t) {
        if (ClientDomainState.phase != S2CDomainState.ACTIVE || ClientDomainState.ownerEntityId == mc.player.getId()) return;
        if (d.simpleDomainOn || d.amplificationOn || d.origin == Origin.HEAVENLY_RESTRICTION) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float pulse = 0.75f + 0.25f * Mth.sin(t * 0.314f);
        int depth = 14;
        RenderSystem.enableBlend();
        for (int i = 0; i < depth; i++) {
            float k = 1f - i / (float) depth;
            int c = argb(0.42f * k * k * pulse, 0xC8101A);
            g.fill(0, i, w, i + 1, c);
            g.fill(0, h - i - 1, w, h - i, c);
            g.fill(i, depth, i + 1, h - depth, c);
            g.fill(w - i - 1, depth, w - i, h - depth, c);
        }
        RenderSystem.disableBlend();
    }

    static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF);
    }
}
