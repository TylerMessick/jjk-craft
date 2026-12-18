package com.tylermessick.jjkcraft.client.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.hub.HubNet;
import com.tylermessick.jjkcraft.hub.Mission;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

import java.text.NumberFormat;
import java.util.List;

/**
 * The Jujutsu High mission board: today's three missions pinned as paper notices on a roofed wooden board (our own
 * procedural texture, textures/gui/mission_board.png), each with its goal, area, reward, progress and a button; the
 * footer shows grade, XP to next, yen and a due promotion exam.
 */
public class MissionBoardScreen extends Screen {
    static final ResourceLocation TEX = JjkCraft.id("textures/gui/mission_board.png");
    static final int W = 300, H = 186, TW = 512, TH = 256, CARD_W = 88, CARD_H = 118;

    private int left, top;

    public MissionBoardScreen() {
        super(Component.translatable("jjkcraft.board.title"));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = (height - H) / 2;
        rebuild();
    }

    void refresh() {
        rebuild();
    }

    private void rebuild() {
        clearWidgets();
        HubNet.S2CHubState s = HubClient.state;
        if (s == null) return;
        for (int i = 0; i < s.offers().size() && i < 3; i++) {
            int idx = i;
            int cx = cardX(i), by = top + 30 + CARD_H + 4;
            boolean done = (s.doneMask() & (1 << i)) != 0, active = s.active() == i;
            Mission m = s.offers().get(i);
            if (done) continue;
            if (active) {
                boolean complete = s.progress() >= m.count();
                if (complete) {
                    addRenderableWidget(Button.builder(Component.translatable("jjkcraft.board.turn_in"), b -> send(HubNet.C2SBoardAction.TURN_IN, idx))
                            .bounds(cx, by, CARD_W, 16).build());
                } else {
                    addRenderableWidget(Button.builder(Component.translatable("jjkcraft.board.abandon"), b -> send(HubNet.C2SBoardAction.ABANDON, idx))
                            .bounds(cx, by, CARD_W, 16).build());
                }
            } else {
                Button b = Button.builder(Component.translatable("jjkcraft.board.take"), x -> send(HubNet.C2SBoardAction.TAKE, idx))
                        .bounds(cx, by, CARD_W, 16).build();
                b.active = s.active() < 0;
                addRenderableWidget(b);
            }
        }
    }

    private int cardX(int i) {
        return left + 14 + i * (CARD_W + 8);
    }

    private void send(int action, int index) {
        PacketDistributor.sendToServer(new HubNet.C2SBoardAction(action, index));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float pt) {
        super.renderBackground(g, mx, my, pt);
        g.blit(TEX, left, top, 0, 0, W, H, TW, TH);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        HubNet.S2CHubState s = HubClient.state;
        g.drawCenteredString(font, title, left + W / 2, top + 9, 0xFFF1E4C8);
        if (s == null) return;
        NumberFormat nf = NumberFormat.getIntegerInstance();
        for (int i = 0; i < s.offers().size() && i < 3; i++) card(g, s, i, nf);
        // footer: grade, XP, yen, exam
        int fy = top + H - 18;
        Component grade = Component.translatable("grade.jjkcraft." + s.grade());
        String xp = s.xpNext() > 0 ? nf.format(s.xp()) + " / " + nf.format(s.xpNext()) : nf.format(s.xp());
        g.drawString(font, grade, left + 14, fy, 0xFFF1E4C8, false);
        int gx = left + 14 + font.width(grade) + 8;
        int bw = 70;
        g.fill(gx, fy + 2, gx + bw, fy + 6, 0xFF2A1A12);
        float f = s.xpNext() > 0 ? Math.min(1f, s.xp() / (float) s.xpNext()) : 1f;
        g.fill(gx, fy + 2, gx + Math.round(bw * f), fy + 6, 0xFFC9A24A);
        g.drawString(font, Component.translatable("jjkcraft.board.xp", xp), gx + bw + 5, fy, 0xFFD9CBB0, false);
        String yen = "\u00A5" + nf.format(s.yen());
        g.drawString(font, yen, left + W - 14 - font.width(yen), fy, 0xFFE8C66A, false);
        if (!s.examDue().isEmpty()) {
            Component c = Component.translatable("jjkcraft.board.exam_due", Component.translatable("grade.jjkcraft." + (s.grade() + 1)));
            g.drawCenteredString(font, c, left + W / 2, top + 20, 0xFFFF8A6A);
        }
    }

    private void card(GuiGraphics g, HubNet.S2CHubState s, int i, NumberFormat nf) {
        Mission m = s.offers().get(i);
        int x = cardX(i), y = top + 30;
        boolean done = (s.doneMask() & (1 << i)) != 0, active = s.active() == i;
        g.blit(TEX, x, y, 304, (i % 2) * 120, CARD_W, CARD_H, TW, TH);
        int ink = 0xFF2B1D14, soft = 0xFF6B5948, red = 0xFF8E1B2C;
        Component kind = Component.translatable("jjkcraft.mission.kind." + m.type());
        g.drawString(font, kind, x + (CARD_W - font.width(kind)) / 2, y + 10, red, false);
        g.fill(x + 10, y + 20, x + CARD_W - 10, y + 21, 0x55704030);
        int ty = y + 25;
        ty = wrap(g, HubClient.goal(m), x + 7, ty, CARD_W - 14, ink, 4);
        ty += 3;
        ty = wrap(g, HubClient.area(m), x + 7, ty, CARD_W - 14, soft, 3);
        int ry = y + CARD_H - 34;
        g.drawString(font, "+" + nf.format(m.xp()) + " XP", x + 7, ry, 0xFF3E5A2A, false);
        g.drawString(font, "\u00A5" + nf.format(m.yen()), x + 7, ry + 10, 0xFF7A5A16, false);
        if (active || done) {
            int p = done ? m.count() : Math.min(s.progress(), m.count());
            int bx = x + 7, bw = CARD_W - 14, by = y + CARD_H - 12;
            g.fill(bx, by, bx + bw, by + 4, 0x66402A1A);
            float f = "cleanse".equals(m.type()) ? (p >= m.count() ? 1 : 0) : p / (float) Math.max(1, m.count());
            g.fill(bx, by, bx + Math.round(bw * f), by + 4, f >= 1 ? 0xFF4E8A34 : red);
            String pt = HubClient.progressText(m, done ? m.count() : s.progress());
            g.drawString(font, pt, x + CARD_W - 7 - font.width(pt), ry + 10, ink, false);
        }
        if (done) g.blit(TEX, x + CARD_W - 50, y + 36, 400, 0, 48, 48, TW, TH);
        if (active && !done) g.blit(TEX, x + CARD_W / 2 - 6, y - 3, 452, 0, 12, 12, TW, TH);
    }

    private int wrap(GuiGraphics g, Component c, int x, int y, int w, int color, int maxLines) {
        List<FormattedCharSequence> lines = font.split(FormattedText.composite(c), w);
        for (int k = 0; k < lines.size() && k < maxLines; k++) {
            g.drawString(font, lines.get(k), x, y, color, false);
            y += 9;
        }
        return y;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
