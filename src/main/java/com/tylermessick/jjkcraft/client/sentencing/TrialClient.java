package com.tylermessick.jjkcraft.client.sentencing;

import com.tylermessick.jjkcraft.sentencing.Trial;
import com.tylermessick.jjkcraft.sentencing.TrialNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The court on the client: the trial state (TrialNet.S2CTrial), the court panel at the top of the screen (the charge,
 * the record, who you are in it, the time left), the answer screen for the defendant and the prosecutor while the
 * court waits for their answers, and the verdict stamp (Guilty: Confiscation / Guilty: Death Penalty / Not Guilty)
 * slammed across the screen when the gavel lands.
 */
public final class TrialClient {
    private TrialClient() {}

    public static volatile TrialNet.S2CTrial state;
    /** Client game time the verdict landed (phase DONE arrived), for the stamp. */
    static long verdictAt = Long.MIN_VALUE;
    static int verdict = -1;
    static boolean answered;
    /** Smoke diagnostics. */
    public static volatile int stampFrames, panelFrames;

    static void init() {
        NeoForge.EVENT_BUS.addListener(RenderGuiEvent.Post.class, TrialClient::onGui);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, e -> tick());
    }

    public static void onState(TrialNet.S2CTrial s) {
        Minecraft mc = Minecraft.getInstance();
        TrialNet.S2CTrial prev = state;
        if (s.phase() < 0) {
            state = null;
            if (mc.screen instanceof AnswerScreen) mc.setScreen(null);
            return;
        }
        if (prev == null || prev.phase() != s.phase()) answered = false;
        if (s.phase() == Trial.DONE && (prev == null || prev.phase() != Trial.DONE) && mc.level != null) {
            verdictAt = mc.level.getGameTime();
            verdict = s.verdict();
        }
        state = s;
        if (s.phase() != Trial.ANSWER && mc.screen instanceof AnswerScreen) mc.setScreen(null);
    }

    /** My role: 1 defendant, 2 prosecutor, 0 watching. */
    static int role() {
        Minecraft mc = Minecraft.getInstance();
        TrialNet.S2CTrial s = state;
        if (s == null || mc.player == null) return 0;
        if (s.defendantId() == mc.player.getId()) return 1;
        if (s.ownerId() == mc.player.getId()) return 2;
        return 0;
    }

    static boolean myAnswerPending() {
        TrialNet.S2CTrial s = state;
        if (s == null || s.phase() != Trial.ANSWER || answered) return false;
        int r = role();
        return (r == 1 && s.defAnswer() < 0) || (r == 2 && s.proAnswer() < 0);
    }

    /** Smoke and keyboard: answer for this client (0..3). */
    public static void answer(int a) {
        answered = true;
        PacketDistributor.sendToServer(new TrialNet.C2STrialAnswer(a));
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AnswerScreen) mc.setScreen(null);
    }

    /** Set by the smoke scene: do not open the answer screen on its own. */
    public static boolean noAutoScreen;

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (state == null || mc.player == null) return;
        if (myAnswerPending() && mc.screen == null && !noAutoScreen) mc.setScreen(new AnswerScreen());
    }

    static String charge(String k) {
        return k.isEmpty() ? Component.translatable("jjkcraft.trial.charge.none").getString() : Component.translatable("jjkcraft.trial.charge." + k).getString();
    }

    // ------------------------------------------------------------------ the court panel and the stamp

    static final int INK = 0xFF15121A, BRASS = 0xFF8A7238, PARCH = 0xFFE8D9A8, INDIGO = 0xFF3A3480, RED = 0xFF9A1E26;

    static void onGui(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        TrialNet.S2CTrial s = state;
        if (mc.level == null || mc.options.hideGui) return;
        GuiGraphics g = e.getGuiGraphics();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (s != null && s.phase() <= Trial.ANSWER) panel(mc, g, s);
        if (verdict >= 0 && mc.level.getGameTime() - verdictAt < 80) stamp(mc, g, verdict, mc.level.getGameTime() - verdictAt + partial);
    }

    static void panel(Minecraft mc, GuiGraphics g, TrialNet.S2CTrial s) {
        Font f = mc.font;
        int w = 240, x = (g.guiWidth() - w) / 2, y = 6;
        int lines = 3 + Math.min(4, s.evidence().size());
        int h = 18 + lines * 11;
        g.fill(x - 2, y - 2, x + w + 2, y + h + 2, BRASS);
        g.fill(x, y, x + w, y + h, 0xF0E8D9A8);
        g.fill(x, y, x + w, y + 13, INK);
        g.drawCenteredString(f, Component.translatable("jjkcraft.trial.title").getString().toUpperCase(), x + w / 2, y + 3, PARCH);
        int ty = y + 17;
        g.drawString(f, Component.translatable("jjkcraft.trial.charge").getString() + ": " + charge(s.charge()), x + 6, ty, INK, false);
        ty += 11;
        for (int i = 0; i < Math.min(4, s.evidence().size()); i++) {
            String[] p = s.evidence().get(i).split("\\|", -1);
            if (p.length < 5) continue;
            String line = "  " + charge(p[0]) + " x" + p[1] + (p[4].isEmpty() ? "" : "  (" + p[4] + ")")
                    + ("0".equals(p[3]) ? "" : "  " + Component.translatable("jjkcraft.trial.provoked", p[3]).getString());
            g.drawString(f, f.plainSubstrByWidth(line, w - 10), x + 6, ty, 0xFF3A2E1A, false);
            ty += 11;
        }
        int role = role();
        String who = Component.translatable(role == 1 ? "jjkcraft.trial.you_defend" : role == 2 ? "jjkcraft.trial.you_prosecute" : "jjkcraft.trial.watching").getString();
        if (s.phase() == Trial.READ) who = Component.translatable("jjkcraft.trial.reading").getString();
        else if (!myAnswerPending() && role != 0) who = Component.translatable("jjkcraft.trial.answered").getString();
        g.drawString(f, who, x + 6, ty, INDIGO, false);
        long left = Math.max(0, s.deadline() - mc.level.getGameTime());
        String t = Component.translatable("jjkcraft.trial.time", (left + 19) / 20).getString();
        g.drawString(f, t, x + w - 6 - f.width(t), ty, RED, false);
        // the time bar
        int bw = (int) (w * Mth.clamp(left / (float) (s.phase() == Trial.READ ? 40 : 200), 0f, 1f));
        g.fill(x, y + h - 2, x + bw, y + h, INDIGO);
        panelFrames++;
    }

    /** The verdict stamped across the screen: it drops in large, slams to size with a shake, holds, fades. */
    static void stamp(Minecraft mc, GuiGraphics g, int v, float t) {
        String text = Component.translatable("jjkcraft.trial.verdict." + v).getString().toUpperCase();
        float in = Mth.clamp(t / 4f, 0f, 1f);
        float scale = 4.2f - 1.6f * (1 - (1 - in) * (1 - in));
        float alpha = in * (1 - Mth.clamp((t - 60f) / 20f, 0f, 1f));
        float shake = t < 8 ? (8 - t) * 0.6f * Mth.sin(t * 7f) : 0;
        int col = v == 0 ? 0xE8D9A8 : 0xC8202C;
        int a = (int) (alpha * 255) << 24;
        var pose = g.pose();
        pose.pushPose();
        pose.translate(g.guiWidth() / 2f + shake, g.guiHeight() * 0.42f, 0);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-6));
        pose.scale(scale, scale, 1);
        int w = mc.font.width(text) + 10;
        g.fill(-w / 2 - 2, -9, w / 2 + 2, 9, a | (col & 0xFFFFFF));
        g.fill(-w / 2, -7, w / 2, 7, a | 0x15121A);
        g.drawCenteredString(mc.font, text, 0, -4, a | col);
        pose.popPose();
        stampFrames++;
    }

    // ------------------------------------------------------------------ the answer screen

    static final class AnswerScreen extends Screen {
        AnswerScreen() {
            super(Component.translatable("jjkcraft.trial.title"));
        }

        @Override
        protected void init() {
            int role = role();
            String pre = role == 1 ? "jjkcraft.trial.def." : "jjkcraft.trial.pro.";
            int bw = 200, x = (width - bw) / 2, y = height / 2 - 10;
            for (int i = 0; i < 4; i++) {
                int a = i;
                addRenderableWidget(Button.builder(Component.translatable(pre + i), b -> answer(a)).bounds(x, y + i * 24, bw, 20).build());
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
            g.fill(0, 0, width, height, 0x66000000);
        }

        @Override
        public void tick() {
            if (!myAnswerPending()) onClose();
        }
    }
}
