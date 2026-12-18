package com.tylermessick.jjkcraft.client.counters;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.net.TrackedState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * HUD state icons for the counters, drawn on the state-icon row above the CE bar (after The Zone and the
 * reinforcement pip): Simple Domain on, Domain Amplification on, and RCT with its Fatigue meter (0..60, gold to red)
 * or, while burnt out, a red lock with its countdown. Icons are 9x9 pixel art (tools/art/gen_move_icons.py).
 */
public final class CounterHud {
    private CounterHud() {}

    static final ResourceLocation SD = JjkCraft.id("textures/gui/state/simple_domain.png");
    static final ResourceLocation AMP = JjkCraft.id("textures/gui/state/amplification.png");
    static final ResourceLocation RCT = JjkCraft.id("textures/gui/state/rct.png");
    static final ResourceLocation RCT_LOCK = JjkCraft.id("textures/gui/state/rct_locked.png");

    /** Draws the counter icons starting at x on the row at y; returns the x after them (x unchanged = nothing drawn). */
    public static int draw(GuiGraphics g, Minecraft mc, SorcererData d, int x, int y, long now, float t) {
        if (d.simpleDomainOn) {
            float pulse = 0.75f + 0.25f * Mth.sin(t * 0.25f);
            g.setColor(1f, 1f, 1f, pulse);
            g.blit(SD, x, y - 1, 0, 0, 9, 9, 9, 9);
            g.setColor(1f, 1f, 1f, 1f);
            x += 12;
        }
        if (d.amplificationOn) {
            g.blit(AMP, x, y - 1, 0, 0, 9, 9, 9, 9);
            x += 12;
        }
        boolean locked = d.rctLockUntil > now;
        TrackedState ts = mc.player == null ? null : ClientNet.tracked(mc.player.getId());
        boolean healing = ts != null && (ts.flags() & TrackedState.RCT) != 0;
        if (locked) {
            g.blit(RCT_LOCK, x, y - 1, 0, 0, 9, 9, 9, 9);
            String s = (int) Math.ceil((d.rctLockUntil - now) / 20.0) + "s";
            g.drawString(mc.font, s, x + 11, y, 0xFFE0482A, true);
            x += 11 + mc.font.width(s) + 6;
        } else if (healing || d.rctFatigue > 0) {
            float glow = healing ? 0.8f + 0.2f * Mth.sin(t * 0.5f) : 0.7f;
            g.setColor(1f, 1f, 1f, glow);
            g.blit(RCT, x, y - 1, 0, 0, 9, 9, 9, 9);
            g.setColor(1f, 1f, 1f, 1f);
            // Fatigue meter: 24 px wide, a 60-step brain burn; gold, warming to red past two thirds
            int w = 24, bx = x + 11, by = y + 2;
            g.fill(bx - 1, by - 1, bx + w + 1, by + 4, 0xB0100C08);
            float f = Mth.clamp(d.rctFatigue / 60f, 0f, 1f);
            int fill = Math.round(w * f);
            int col = f < 0.66f ? 0xFFFFC35A : f < 0.85f ? 0xFFFF8A3A : 0xFFE8402A;
            g.fill(bx, by, bx + fill, by + 3, col);
            g.fill(bx, by, bx + fill, by + 1, f < 0.66f ? 0xFFFFEBC0 : 0xFFFFB080);
            for (int k = 1; k < 3; k++) g.fill(bx + w * k / 3, by, bx + w * k / 3 + 1, by + 3, 0x60000000);
            x += 11 + w + 6;
        }
        return x;
    }
}
