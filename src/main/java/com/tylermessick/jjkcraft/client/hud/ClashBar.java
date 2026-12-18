package com.tylermessick.jjkcraft.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.domain.ClientClash;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.net.S2CClashState;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Domain Clash bar (Design tab: center-screen tug bar; cinematic list: both casters side by side, barriers grinding at
 * the seam). Side A pushes from the left in its technique's palette, side B from the right; the seam between them is a
 * jagged ink fault that throws sparks of both colours and moves with the bar. Each beat is a pair of closing brackets
 * that travel in from both ends and meet on the seam at the beat tick; inside the +-3t window the seam and brackets
 * light up. Twelve beat pips under the bar record who landed each beat. Casters' faces and domain names sit at the
 * ends; the result is stamped over the bar when the clash ends.
 */
public final class ClashBar implements LayeredDraw.Layer {
    public static final int HALF_W = 84, BAR_H = 8;

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || !ClientClash.showing()) return;
        S2CClashState s = ClientClash.state();
        if (s == null) return;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        draw(g, mc, s, g.guiWidth() / 2, g.guiHeight() / 2 - 62, partial);
    }

    public static void draw(GuiGraphics g, Minecraft mc, S2CClashState s, int cx, int top, float partial) {
        Font font = mc.font;
        long cnow = mc.level.getGameTime();
        float tt = cnow + partial;
        Pal pa = pal(mc, s.aDomain()), pb = pal(mc, s.bDomain());
        if (pa.equals(pb)) pb = counter(pb); // the same technique on both sides: B takes the palette's accent so the seam reads
        int me = ClientClash.side(s);
        boolean over = s.winner() >= 0;
        float elapsed = ClientClash.elapsed(partial);
        int x0 = cx - HALF_W, x1 = cx + HALF_W, by = top + 16;
        RenderSystem.enableBlend();

        // backing plate: a dark ink slab with ragged ends, so the bar reads over any sky
        for (int y = top - 2; y < by + BAR_H + 22; y++) {
            int rag = (int) (2 + 2 * Math.abs(Mth.sin(y * 1.7f)));
            g.fill(x0 - 34 + rag, y, x1 + 34 - rag, y + 1, argb(0.48f, 0x05050A));
        }
        // title
        Component title = Component.translatable("jjkcraft.clash.title");
        g.drawString(font, title, cx - font.width(title) / 2, top, 0xFFF2EEE6, true);

        // the bar: A's fill from the left to the seam, B's from the right; brighter where they press together
        float seamF = Mth.clamp(s.bar() / 100f, -1f, 1f);
        int seam = cx + Math.round(seamF * HALF_W);
        for (int x = x0; x <= x1; x++) {
            boolean aSide = x < seam;
            Pal p = aSide ? pa : pb;
            float toSeam = 1f - Math.min(1f, Math.abs(x - seam) / 60f);
            int col = Pal.lerp(Pal.shade(p.dark(), 1.1f), p.mid(), 0.35f + 0.65f * toSeam);
            int taper = (x - x0 < 3 || x1 - x < 3) ? 1 : 0;
            g.fill(x, by + taper, x + 1, by + BAR_H - taper, argb(0.95f, col));
            if (toSeam > 0.6f) g.fill(x, by + 1, x + 1, by + 2, argb((toSeam - 0.6f) * 1.6f, p.light()));
        }
        // outline
        g.fill(x0 - 1, by - 1, x1 + 2, by, 0xE0000000);
        g.fill(x0 - 1, by + BAR_H, x1 + 2, by + BAR_H + 1, 0xE0000000);
        // centre tick
        g.fill(cx, by - 3, cx + 1, by, 0x90FFFFFF);
        g.fill(cx, by + BAR_H, cx + 1, by + BAR_H + 3, 0x90FFFFFF);

        // beat window glow and the closing brackets
        if (!over) {
            int k = (int) Math.floor(elapsed / s.beatT()) + 1;
            float beatAt = k * s.beatT();
            float prevAt = (k - 1) * s.beatT();
            boolean inWindow = (k <= s.beats() && beatAt - elapsed <= s.window()) || (k - 1 >= 1 && elapsed - prevAt <= s.window());
            if (inWindow) {
                float glow = 1f - Math.min(Math.abs(elapsed - beatAt), Math.abs(elapsed - prevAt)) / (s.window() + 1f);
                for (int i = 0; i < 6; i++) {
                    float a = 0.35f * glow * (1 - i / 6f);
                    g.fill(seam - 4 - i, by - 3 - i / 2, seam + 5 + i, by + BAR_H + 3 + i / 2, argb(a * 0.5f, 0xFFF4D0));
                }
            }
            if (k <= s.beats()) {
                float p = Mth.clamp(1f - (beatAt - elapsed) / s.beatT(), 0f, 1f);
                p = p * p * (3 - 2 * p);
                int lx = Math.round(Mth.lerp(p, x0 - 6, seam - 3));
                int rx = Math.round(Mth.lerp(p, x1 + 6, seam + 3));
                int col = inWindow ? 0xFFF4D26A : Pal.lerp(0x9098A8, 0xFFFFFF, p);
                float a = 0.35f + 0.65f * p;
                bracket(g, lx, by + BAR_H / 2, true, argb(a, col));
                bracket(g, rx, by + BAR_H / 2, false, argb(a, col));
            }
        }

        // the seam: a jagged ink fault, offset each tick so it grinds, with sparks of both colours thrown off it
        int jitter = ((int) cnow * 7) % 3 - 1;
        for (int y = by - 5; y < by + BAR_H + 5; y++) {
            int zig = ((y + (int) cnow) % 4 < 2 ? 1 : -1) + (y % 3 == 0 ? jitter : 0);
            g.fill(seam + zig - 1, y, seam + zig + 2, y + 1, 0xF0050508);
            g.fill(seam + zig - 2, y, seam + zig - 1, y + 1, argb(0.7f, pa.light()));
            g.fill(seam + zig + 2, y, seam + zig + 3, y + 1, argb(0.7f, pb.light()));
        }
        long cleanA = cnow - ClientClash.aCleanAt, cleanB = cnow - ClientClash.bCleanAt;
        for (int i = 0; i < 14; i++) {
            float life = ((tt * 0.9f + i * 3.7f) % 9f) / 9f;
            float burst = (i % 2 == 0 ? (cleanA < 8 ? 2.2f : 1f) : (cleanB < 8 ? 2.2f : 1f));
            int dir = i % 2 == 0 ? -1 : 1;
            float vx = (3 + (i * 37 % 7)) * burst, vy = ((i * 53 % 9) - 4) * 0.9f;
            int sx = seam + Math.round(dir * vx * life * 2.2f);
            int sy = by + BAR_H / 2 + Math.round(vy * life * 2f + 6 * life * life);
            Pal p = dir < 0 ? pa : pb;
            g.fill(sx, sy, sx + 1, sy + 1, argb(0.9f * (1 - life), p.light()));
        }

        // beat pips: who landed each beat (A colour left half, B colour right half; red for a miss)
        int py = by + BAR_H + 5;
        int span = 2 * HALF_W - 20;
        for (int k = 1; k <= s.beats(); k++) {
            int px = x0 + 10 + Math.round((k - 1) * span / (float) (s.beats() - 1));
            int m = k < ClientClash.BEAT_MARKS.length ? ClientClash.BEAT_MARKS[k] : 0;
            boolean past = elapsed >= k * s.beatT() + s.window();
            int base = past ? 0x343844 : 0x1A1C24;
            DomainGem.diamond(g, px, py, 2, argb(0.95f, 0x000000));
            DomainGem.diamond(g, px, py, 1, argb(0.95f, base));
            if ((m & 1) != 0) g.fill(px - 1, py - 1, px + 1, py + 2, argb(1f, pa.light()));
            if ((m & 2) != 0) g.fill(px, py - 1, px + 2, py + 2, argb(1f, pb.light()));
            if ((m & 4) != 0 && (m & 1) == 0) g.fill(px - 1, py, px, py + 1, 0xFFE03030);
            if ((m & 8) != 0 && (m & 2) == 0) g.fill(px + 1, py, px + 2, py + 1, 0xFFE03030);
        }

        // casters at the ends: face (players) or an emblem, the domain's name, refinement
        caster(g, mc, s.aCaster(), s.aDomain(), s.aRefinement(), pa, x0 - 30, by - 4, true, me == ClientClash.SIDE_A, cnow - ClientClash.aMissAt < 10);
        caster(g, mc, s.bCaster(), s.bDomain(), s.bRefinement(), pb, x1 + 14, by - 4, false, me == ClientClash.SIDE_B, cnow - ClientClash.bMissAt < 10);

        // hint or result
        Component line;
        int col = 0xFFD8DCE6;
        if (over) {
            boolean tie = s.winner() == 2;
            boolean won = !tie && ((s.winner() == 0 && me == ClientClash.SIDE_A) || (s.winner() == 1 && me == ClientClash.SIDE_B));
            line = Component.translatable(tie ? "jjkcraft.clash.tie" : won ? "jjkcraft.clash.won" : "jjkcraft.clash.lost");
            col = tie ? 0xFFE8D088 : won ? 0xFFA8F0C0 : 0xFFFF6A6A;
            float stamp = Mth.clamp((cnow - ClientClash.endedAt + partial) / 4f, 0f, 1f);
            float sc = 1.6f - 0.6f * stamp;
            int tw = font.width(line) / 2 + 6;
            for (int i = 0; i < 4; i++) g.fill(cx - tw - i * 3, by - 3 + i / 2, cx + tw + i * 3, by + BAR_H + 3 - i / 2, argb(0.55f * stamp * (1 - i / 4f), 0x05050A));
            g.pose().pushPose();
            g.pose().translate(cx, by + BAR_H / 2f, 0);
            g.pose().scale(sc, sc, 1);
            g.drawString(font, line, -font.width(line) / 2, -4, argb(stamp, col & 0xFFFFFF), true);
            g.pose().popPose();
        } else if (me != ClientClash.NONE) {
            line = Component.translatable("jjkcraft.clash.hint");
            g.pose().pushPose();
            g.pose().translate(cx, py + 6, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.drawString(font, line, -font.width(line) / 2, 0, col, true);
            g.pose().popPose();
        }
        RenderSystem.disableBlend();
        g.setColor(1f, 1f, 1f, 1f);
    }

    /** A bracket 12 px tall with 2 px hooks: "[" opening toward the seam from the left, "]" from the right. */
    private static void bracket(GuiGraphics g, int x, int cy, boolean left, int c) {
        int shadow = 0xA0000000;
        g.fill(x - 1, cy - 7, x + 2, cy + 7, shadow);
        g.fill(x, cy - 6, x + 1, cy + 6, c);
        int hx = left ? x + 1 : x - 2;
        g.fill(hx, cy - 6, hx + 2, cy - 5, c);
        g.fill(hx, cy + 5, hx + 2, cy + 6, c);
    }

    private static void caster(GuiGraphics g, Minecraft mc, int entityId, String domainId, int refinement, Pal p, int x, int y,
                               boolean left, boolean you, boolean missFlash) {
        Font font = mc.font;
        Entity e = mc.level.getEntity(entityId);
        int frame = you ? p.light() : p.mid();
        g.fill(x - 1, y - 1, x + 17, y + 17, argb(0.95f, frame));
        g.fill(x, y, x + 16, y + 16, 0xFF08090E);
        PlayerInfo info = e instanceof Player pl && mc.getConnection() != null ? mc.getConnection().getPlayerInfo(pl.getUUID()) : null;
        if (info != null) {
            PlayerFaceRenderer.draw(g, info.getSkin(), x, y, 16);
        } else {
            DomainGem.diamond(g, x + 8, y + 8, 6, argb(1f, p.mid()));
            DomainGem.diamond(g, x + 8, y + 8, 3, argb(1f, p.light()));
        }
        if (missFlash) g.fill(x, y, x + 16, y + 16, 0x80E02020);
        Component name = Component.translatable("domain.jjkcraft." + domainId);
        g.pose().pushPose();
        g.pose().translate(left ? x + 8 : x + 8, y + 19, 0);
        g.pose().scale(0.5f, 0.5f, 1);
        g.drawString(font, name, -font.width(name) / 2, 0, argb(1f, p.light()), true);
        String ref = "REF " + refinement;
        g.pose().popPose();
        MiniFont.draw(g, ref, x + 8 - MiniFont.width(ref) / 2, y + 25, 0xFFD8E2F0, 0xC0000000);
        if (you) { // a small chevron over your own side
            for (int i = 0; i < 3; i++) g.fill(x + 8 - 2 + i, y - 6 + i, x + 8 + 3 - i, y - 5 + i, argb(1f, p.light()));
        }
    }

    /** A second palette for side B when both casters share a technique: built on the accent instead of the mid tone. */
    static Pal counter(Pal p) {
        return new Pal(Pal.shade(p.accent(), 0.35f), p.accent(), Pal.lerp(p.accent(), 0xFFFFFF, 0.55f), p.mid());
    }

    private static Pal pal(Minecraft mc, String domainId) {
        ResourceLocation id = domainId.contains(":") ? ResourceLocation.parse(domainId) : JjkCraft.id(domainId);
        DomainDef def = JjkRegistries.domain(mc.level.registryAccess(), id).orElse(null);
        return def == null ? Pal.BASE : Pal.of(def.technique());
    }

    static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF);
    }
}
