package com.tylermessick.jjkcraft.client.hud;

import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * State icons above the CE bar: The Zone (a black-red spark with its timer) and CE Reinforcement (a blue flame pip).
 */
public final class ZoneIcon implements LayeredDraw.Layer {
    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        if (!d.awakened()) return;
        long now = mc.level.getGameTime();
        int x = g.guiWidth() / 2 + 10, y = g.guiHeight() - mc.gui.rightHeight + 1;
        boolean drew = false;
        if (d.zoneUntil > now) {
            spark(g, x + 4, y + 4, now, mc.gui.getGuiTicks() + delta.getGameTimeDeltaPartialTick(true));
            int secs = (int) Math.ceil((d.zoneUntil - now) / 20.0);
            g.drawString(mc.font, secs + "s", x + 11, y, 0xFFFF2A2A, true);
            x += 11 + mc.font.width(secs + "s") + 6;
            drew = true;
        }
        if (d.reinforcing) {
            float t = mc.gui.getGuiTicks() + delta.getGameTimeDeltaPartialTick(true);
            for (int i = 0; i < 7; i++) {
                int hh = 2 + (int) (3 * (0.5f + 0.5f * Mth.sin(t * 0.5f + i * 1.3f)));
                g.fill(x + i, y + 8 - hh, x + i + 1, y + 8, i == 3 ? 0xFF9DB4FF : 0xFF3A5BFF);
            }
            x += 11;
            drew = true;
        }
        // M3 counters: Simple Domain, Amplification, RCT fatigue
        int after = com.tylermessick.jjkcraft.client.counters.CounterHud.draw(g, mc, d, x, y, now,
                mc.gui.getGuiTicks() + delta.getGameTimeDeltaPartialTick(true));
        if (after != x) drew = true;
        if (drew) mc.gui.rightHeight += 10;
    }

    private static void spark(GuiGraphics g, int cx, int cy, long now, float t) {
        RandomSource r = RandomSource.create(now / 2);
        // black core with red rim, jagged rays that re-fork every other tick
        for (int i = 0; i < 5; i++) {
            double a = r.nextDouble() * Math.PI * 2;
            int len = 3 + r.nextInt(3);
            int px = cx, py = cy;
            for (int s = 1; s <= len; s++) {
                int nx = cx + (int) Math.round(Math.cos(a) * s + (r.nextFloat() - 0.5f));
                int ny = cy + (int) Math.round(Math.sin(a) * s + (r.nextFloat() - 0.5f));
                g.fill(nx - 1, ny - 1, nx + 2, ny + 2, 0x99FF1E1E);
                g.fill(nx, ny, nx + 1, ny + 1, 0xFF000000);
                px = nx;
                py = ny;
            }
        }
        g.fill(cx - 2, cy - 2, cx + 3, cy + 3, 0xFFFF1E1E);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, 0xFF000000);
    }
}
