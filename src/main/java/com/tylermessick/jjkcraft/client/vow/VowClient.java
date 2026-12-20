package com.tylermessick.jjkcraft.client.vow;

import com.mojang.blaze3d.platform.InputConstants;
import com.tylermessick.jjkcraft.client.ClientNet;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.VowInstance;
import com.tylermessick.jjkcraft.move.sentencing.SentencingMoves;
import com.tylermessick.jjkcraft.vow.VowNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * Vows on the client: the key that opens the Vows screen (J), the HUD seals right of the hotbar (one knotted cord per
 * bound vow), the red band of a broken vow with the time techniques stay sealed, the Confiscated mark, and the flash
 * when a vow breaks.
 */
public final class VowClient {
    private VowClient() {}

    public static final KeyMapping KEY = new KeyMapping("key.jjkcraft.vows", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.jjkcraft");
    static long brokeAt = Long.MIN_VALUE;
    public static volatile int hudFrames;

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterKeyMappingsEvent.class, e -> e.register(KEY));
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> {
            Minecraft mc = Minecraft.getInstance();
            while (KEY.consumeClick()) if (mc.player != null && mc.screen == null) mc.setScreen(new VowScreen());
        });
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, VowClient::onGui);
    }

    public static void onEvent(VowNet.S2CVow e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.kind() == 0) mc.setScreen(new VowScreen());
        else if (mc.level != null) brokeAt = mc.level.getGameTime();
    }

    /** The server's game time as this client estimates it. */
    public static long serverNow() {
        Minecraft mc = Minecraft.getInstance();
        long c = mc.level == null ? 0 : mc.level.getGameTime();
        return ClientNet.serverTimeAtSync + (c - ClientNet.clientTickAtSync);
    }

    static String clock(long ticks) {
        long s = Math.max(0, ticks) / 20;
        return s >= 60 ? (s / 60) + ":" + String.format("%02d", s % 60) : s + "s";
    }

    static final char[] GLYPH = {'T', 'L', 'R', 'V'};

    static void onGui(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        GuiGraphics g = e.getGuiGraphics();
        long now = serverNow();
        int x = g.guiWidth() / 2 + 96, y = g.guiHeight() - 20;
        int i = 0;
        for (VowInstance v : d.vows) {
            int idx = com.tylermessick.jjkcraft.vow.Vows.ids().indexOf(v.id());
            seal(g, x + i * 14, y, idx < 0 ? '?' : GLYPH[idx], 0xFF8A7238, 0xFFE8D9A8);
            i++;
        }
        // above the heart rows (two rows at 40 HP) and the armour row, so the band never runs under them
        int rows = Math.max(1, net.minecraft.util.Mth.ceil((mc.player.getMaxHealth() + mc.player.getAbsorptionAmount()) / 20f));
        int bandY = g.guiHeight() - 39 - rows * 10 - (mc.player.getArmorValue() > 0 ? 10 : 0) - 12;
        if (d.vowLockUntil > now) {
            String t = Component.translatable("jjkcraft.vow.locked", clock(d.vowLockUntil - now)).getString();
            band(g, mc, t, bandY, 0xFF9A1E26);
            bandY -= 13;
        }
        if (d.sealedUntil > now && mc.player.getPersistentData().contains("jjkcraft_confiscated_since") || (d.sealedUntil - now > 80 && d.vowLockUntil <= now)) {
            band(g, mc, Component.translatable("jjkcraft.hud.confiscated").getString(), bandY, 0xFF3A3480);
            bandY -= 13;
        }
        boolean sword = false;
        for (var f : mc.level.getEntitiesOfClass(com.tylermessick.jjkcraft.entity.SpellFx.class, mc.player.getBoundingBox().inflate(1.5),
                f -> f.followId() == mc.player.getId() && SentencingMoves.FX_PROP.equals(f.kind()) && (f.style() & SentencingMoves.PROP_SWORD) != 0 && f.len() <= 0)) {
            band(g, mc, Component.translatable("jjkcraft.hud.sword", clock(f.life() - f.tickCount)).getString(), bandY, 0xFF6E5A2E);
            sword = true;
        }
        if (brokeAt != Long.MIN_VALUE && mc.level.getGameTime() - brokeAt < 30) {
            float a = 1 - (mc.level.getGameTime() - brokeAt) / 30f;
            int col = ((int) (a * 120) << 24) | 0x9A1E26;
            g.fill(0, 0, g.guiWidth(), 6, col);
            g.fill(0, g.guiHeight() - 6, g.guiWidth(), g.guiHeight(), col);
        }
        if (i > 0 || d.vowLockUntil > now || sword) hudFrames++;
    }

    /** A cord knot: a small brass lozenge with a parchment letter. */
    static void seal(GuiGraphics g, int x, int y, char c, int rim, int fg) {
        g.fill(x + 1, y, x + 11, y + 12, rim);
        g.fill(x, y + 1, x + 12, y + 11, rim);
        g.fill(x + 2, y + 2, x + 10, y + 10, 0xFF15121A);
        g.drawString(Minecraft.getInstance().font, String.valueOf(c), x + 4, y + 2, fg, false);
    }

    static void band(GuiGraphics g, Minecraft mc, String t, int y, int col) {
        int w = mc.font.width(t) + 12, x = (g.guiWidth() - w) / 2;
        g.fill(x, y, x + w, y + 11, col);
        g.fill(x + 1, y + 1, x + w - 1, y + 10, 0xE015121A);
        g.drawString(mc.font, t, x + 6, y + 2, 0xFFE8D9A8, false);
    }

    static float pulse() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 1 : 0.6f + 0.4f * Mth.sin(mc.level.getGameTime() * 0.2f);
    }
}
