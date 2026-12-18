package com.tylermessick.jjkcraft.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.spell.Pal;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.data.Technique;
import com.tylermessick.jjkcraft.move.Moves;
import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Technique bar (Design tab, UI and HUD): 5 slots (Z X C V B) to the right of the hotbar. Each slot shows the move's
 * 16x16 icon, a radial cooldown sweep with the seconds left, the CE cost below (red when you cannot afford it, "n/s"
 * for toggles), a bright rim while a toggle is on or the move is being cast (with a charge meter for charge moves),
 * a short flash when the cooldown ends, and a red flash when a cast is refused. Locked moves are dimmed with the grade
 * that unlocks them; burnout greys the bar and counts down above it. Falls back to sitting above the right-hand HUD
 * stack when the screen is too narrow for the hotbar row.
 */
public final class TechniqueBar implements LayeredDraw.Layer {
    public static final int SLOT = 20, GAP = 2, WIDTH = 5 * SLOT + 4 * GAP;
    private static final String[] GRADE = {"G4", "G3", "G2", "S1", "G1", "SP"};

    private static final Map<String, Boolean> WAS_COOLING = new HashMap<>();
    private static final Map<String, Long> READY_FLASH = new HashMap<>();

    public static ResourceLocation icon(String moveId) {
        return JjkCraft.id("textures/gui/move/" + moveId + ".png");
    }

    /** Where the bar's top-left corner goes for a GUI of w x h (also used by the smoke scene's crop). */
    public static int[] origin(Minecraft mc, int w, int h) {
        int x = w / 2 + 91 + 6;
        if (mc.player != null && !mc.player.getOffhandItem().isEmpty() && mc.player.getMainArm() == HumanoidArm.LEFT) x += 29;
        if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) x += 20;
        int y = h - SLOT - 10;
        if (x + WIDTH > w - 2) { // too narrow: above the right-hand HUD stack instead
            x = w / 2 + 91 - WIDTH;
            y = h - mc.gui.rightHeight - SLOT - 12;
        }
        return new int[]{x, y};
    }

    @Override
    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        Optional<Technique> tech = Moves.technique(mc.level.registryAccess(), d);
        if (tech.isEmpty() || tech.get().slots().isEmpty()) return;
        int[] o = origin(mc, g.guiWidth(), g.guiHeight());
        float scale = JjkConfig.CLIENT_SPEC.isLoaded() ? JjkConfig.HUD_SCALE.get().floatValue() : 1f;
        float t = mc.gui.getGuiTicks() + delta.getGameTimeDeltaPartialTick(true);
        draw(g, mc, d, tech.get(), o[0], o[1], t, scale);
    }

    public static void draw(GuiGraphics g, Minecraft mc, SorcererData d, Technique tech, int x0, int y0, float t, float scale) {
        long now = mc.level.getGameTime();
        Pal pal = Pal.of(tech.id());
        g.pose().pushPose();
        if (scale != 1f) {
            g.pose().translate(x0, y0 + SLOT, 0);
            g.pose().scale(scale, scale, 1f);
            g.pose().translate(-x0, -(y0 + SLOT), 0);
        }
        RenderSystem.enableBlend();
        boolean burnout = d.burnedOut(now);
        for (int i = 0; i < Moves.SLOTS.size(); i++) {
            String slot = Moves.SLOTS.get(i);
            int x = x0 + i * (SLOT + GAP);
            Optional<MoveDef> om = Moves.inSlot(mc.level.registryAccess(), d, slot, false);
            boolean hasHold = om.map(MoveDef::tapOrHold).orElse(false) || Moves.holdVariant(mc.level.registryAccess(), d, slot).isPresent();
            slot(g, d, slot, om.orElse(null), hasHold, x, y0, pal, now, t, burnout);
        }
        if (burnout) {
            int secs = (int) Math.ceil((d.burnoutUntil - now) / 20.0);
            String s = "BURNOUT " + secs;
            MiniFont.draw(g, s, x0 + (WIDTH - MiniFont.width(s)) / 2, y0 - 8, 0xFFFF5A5A, 0xC0000000);
        }
        RenderSystem.disableBlend();
        g.setColor(1f, 1f, 1f, 1f);
        g.pose().popPose();
    }

    private static void slot(GuiGraphics g, SorcererData d, String slot, MoveDef m, boolean hasHold, int x, int y, Pal pal,
                             long now, float t, boolean burnout) {
        CastClient.Fizzle fz = CastClient.fizzle(slot);
        float fizz = fz == null ? 0f : Mth.clamp((fz.until() - now) / (float) CastClient.FIZZLE_T, 0f, 1f);
        if (fizz > 0.5f) x += ((int) (t * 2) % 2 == 0) ? 1 : -1; // a quick shudder
        // frame: dark body, palette rim
        g.fill(x, y, x + SLOT, y + SLOT, argb(0.78f, 0x07080E));
        g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, argb(0.82f, Pal.lerp(0x10121C, pal.dark(), 0.35f)));
        int rim = Pal.lerp(pal.dark(), pal.mid(), 0.55f);
        float rimA = 0.85f;
        if (m == null) {
            border(g, x, y, argb(0.5f, rim));
            key(g, slot, x, y, 0.45f);
            return;
        }
        boolean locked = !Moves.unlocked(d, m);
        boolean grey = burnout && !m.tags().contains("tool");
        boolean toggled = CastClient.toggleOn(m.id());
        boolean casting = m.id().equals(CastClient.casting());
        if (toggled || casting) {
            float pulse = 0.65f + 0.35f * Mth.sin(t * 0.35f);
            rim = Pal.lerp(pal.mid(), pal.light(), pulse);
            g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, argb(0.22f * pulse, pal.mid()));
        }

        // icon
        int ix = x + 2, iy = y + 2;
        if (locked) g.setColor(0.30f, 0.30f, 0.34f, 0.85f);
        else if (grey) g.setColor(0.42f, 0.42f, 0.46f, 1f);
        g.blit(icon(m.id()), ix, iy, 0, 0, 16, 16, 16, 16);
        g.setColor(1f, 1f, 1f, 1f);

        // cooldown sweep: dark wedge for the time left, clockwise from 12 o'clock, with a light leading edge
        Long ready = d.cooldowns.get(Moves.key(m));
        float left = ready == null || m.cooldownT() <= 0 ? 0f : Mth.clamp((ready - now) / (float) m.cooldownT(), 0f, 1f);
        if (!locked && left > 0) {
            float open = 1f - left;
            for (int py = 0; py < 16; py++) {
                for (int px = 0; px < 16; px++) {
                    double a = Math.atan2(px + 0.5 - 8, -(py + 0.5 - 8)) / (Math.PI * 2);
                    if (a < 0) a += 1;
                    if (a >= open) g.fill(ix + px, iy + py, ix + px + 1, iy + py + 1, argb(0.66f, 0x04050A));
                    else if (open - a < 0.025 && Math.hypot(px + 0.5 - 8, py + 0.5 - 8) < 8.5)
                        g.fill(ix + px, iy + py, ix + px + 1, iy + py + 1, argb(0.55f, pal.light()));
                }
            }
            String secs = Integer.toString((int) Math.ceil((ready - now) / 20.0));
            MiniFont.draw(g, secs, x + SLOT - 2 - MiniFont.width(secs), y + SLOT - 7, 0xFFFFFFFF, 0xE0000000);
        }
        boolean cooling = left > 0;
        if (Boolean.TRUE.equals(WAS_COOLING.put(slot + m.id(), cooling)) && !cooling) READY_FLASH.put(slot, now + 8);
        Long rf = READY_FLASH.get(slot);
        if (rf != null && rf > now) {
            float k = (rf - now) / 8f;
            g.fill(ix, iy, ix + 16, iy + 16, argb(0.35f * k, pal.light()));
            rim = Pal.lerp(rim, pal.light(), k);
        }

        // charge meter while a charge move is held
        if (casting && "charge".equals(m.input()) && m.chargeT() > 0) {
            float p = Mth.clamp((now - CastClient.castStart()) / (float) m.chargeT(), 0f, 1f);
            g.fill(x + 2, y + SLOT - 3, x + 2 + Math.round(16 * p), y + SLOT - 2, argb(0.95f, pal.light()));
        }

        // refused: red flash
        if (fizz > 0) {
            g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, argb(0.55f * fizz, 0xFF2A2A));
            rim = Pal.lerp(rim, 0xFF3B3B, fizz);
            rimA = 1f;
        }
        border(g, x, y, argb(rimA, rim));
        if (hasHold && !locked) g.fill(x + SLOT - 4, y + 2, x + SLOT - 2, y + 4, argb(0.9f, pal.light()));
        key(g, slot, x, y, locked ? 0.5f : 0.95f);

        // under the slot: CE cost, or the grade that unlocks it
        String label;
        int col;
        if (locked) {
            label = m.unlock().fingers() > 0 ? "F" + m.unlock().fingers() : GRADE[Mth.clamp(m.unlock().grade(), 0, 5)];
            col = 0xFFB0866A;
        } else {
            float cost = m.isToggle() ? m.cost().cePerS() : CeMath.moveCost(m.cost().ce(), ClientNet.control, 1f);
            label = m.isToggle() ? Math.round(cost) + "/s" : Integer.toString(Math.round(cost));
            boolean afford = m.isToggle() ? d.ce > 0 : d.ce >= cost;
            col = grey ? 0xFF8A8A92 : afford ? 0xFFD8E2F0 : 0xFFFF5A5A;
        }
        MiniFont.draw(g, label, x + (SLOT - MiniFont.width(label)) / 2, y + SLOT + 2, col, 0xC0000000);
    }

    private static void key(GuiGraphics g, String slot, int x, int y, float a) {
        MiniFont.draw(g, slot.toUpperCase(java.util.Locale.ROOT), x + 2, y + 2, argb(a, 0xE8ECF4), argb(a * 0.9f, 0x000000));
    }

    private static void border(GuiGraphics g, int x, int y, int c) {
        g.fill(x, y, x + SLOT, y + 1, c);
        g.fill(x, y + SLOT - 1, x + SLOT, y + SLOT, c);
        g.fill(x, y + 1, x + 1, y + SLOT - 1, c);
        g.fill(x + SLOT - 1, y + 1, x + SLOT, y + SLOT - 1, c);
    }

    private static int argb(float a, int rgb) {
        return ((int) (Mth.clamp(a, 0f, 1f) * 255) << 24) | (rgb & 0xFFFFFF);
    }
}
