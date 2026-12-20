package com.tylermessick.jjkcraft.client.vow;

import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.VowInstance;
import com.tylermessick.jjkcraft.data.Technique;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.tool.CursedToolItem;
import com.tylermessick.jjkcraft.vow.VowNet;
import com.tylermessick.jjkcraft.vow.Vows;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The Vows page of the Sorcerer Profile (Design tab: Binding Vows, Grade 2+): one card per vow with its condition and
 * bonus, Bind / Release, and for restricted_range the move it binds (cycled through your technique's moves); the
 * tool vow binds the cursed tool in your main hand. The breaking rule stands at the bottom.
 */
public class VowScreen extends Screen {
    private final List<String> ids = Vows.ids();
    private int moveIndex;

    public VowScreen() {
        super(Component.translatable("jjkcraft.vow.title"));
    }

    List<String> moves() {
        Minecraft mc = Minecraft.getInstance();
        List<String> out = new ArrayList<>();
        if (mc.player == null) return out;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        Technique t = Moves.technique(mc.player.registryAccess(), d).orElse(null);
        if (t != null) for (String m : t.slots().values()) if (!out.contains(m)) out.add(m);
        return out;
    }

    String param(String id) {
        Minecraft mc = Minecraft.getInstance();
        if (id.equals("restricted_range")) {
            List<String> m = moves();
            return m.isEmpty() ? "" : m.get(Math.floorMod(moveIndex, m.size()));
        }
        if (id.equals("tool_vow") && mc.player != null && mc.player.getMainHandItem().getItem() instanceof CursedToolItem t) return t.spec.id();
        return "";
    }

    @Override
    protected void init() {
        rebuild();
    }

    void rebuild() {
        clearWidgets();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        int cw = 300, x = (width - cw) / 2, y = 40;
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            VowInstance v = Vows.find(d, id);
            int cy = y + i * 46;
            boolean bound = v != null;
            Button b = Button.builder(Component.translatable(bound ? "jjkcraft.vow.release" : "jjkcraft.vow.bind"), btn -> {
                PacketDistributor.sendToServer(new VowNet.C2SVowAction(bound ? VowNet.C2SVowAction.DROP : VowNet.C2SVowAction.BIND, id, param(id)));
                onClose();
            }).bounds(x + cw - 66, cy + 12, 60, 18).build();
            b.active = bound || d.gradeIndex >= Vows.MIN_GRADE;
            addRenderableWidget(b);
            if (id.equals("restricted_range") && !bound) {
                addRenderableWidget(Button.builder(Component.literal("<"), btn -> { moveIndex--; }).bounds(x + cw - 92, cy + 12, 20, 18).build());
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        super.render(g, mx, my, partial);
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        SorcererData d = mc.player.getData(ModAttachments.SORCERER);
        long now = VowClient.serverNow();
        int cw = 300, x = (width - cw) / 2, y = 40;
        g.drawCenteredString(font, title.getString().toUpperCase(), width / 2, 16, 0xFFE8D9A8);
        if (d.gradeIndex < Vows.MIN_GRADE) g.drawCenteredString(font, Component.translatable("jjkcraft.vow.need_grade"), width / 2, 27, 0xFFB0A080);
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            VowInstance v = Vows.find(d, id);
            int cy = y + i * 46;
            g.fill(x - 1, cy - 1, x + cw + 1, cy + 41, v != null ? 0xFF8A7238 : 0xFF3A3480);
            g.fill(x, cy, x + cw, cy + 40, 0xE015121A);
            g.drawString(font, Component.translatable("jjkcraft.vow." + id), x + 6, cy + 4, 0xFFE8D9A8, false);
            g.drawString(font, Component.translatable("jjkcraft.vow." + id + ".condition"), x + 6, cy + 16, 0xFFB8B0C8, false);
            g.drawString(font, Component.translatable("jjkcraft.vow." + id + ".bonus"), x + 6, cy + 27, 0xFFD8C080, false);
            String p = v != null ? v.param() : param(id);
            if (id.equals("restricted_range") && !p.isEmpty())
                g.drawString(font, Component.translatable("jjkcraft.vow.param", Component.translatable("move.jjkcraft." + p)), x + 150, cy + 4, 0xFF9A90C0, false);
            if (id.equals("tool_vow") && !p.isEmpty())
                g.drawString(font, Component.translatable("jjkcraft.vow.param_tool", Component.translatable("item.jjkcraft." + p)), x + 150, cy + 4, 0xFF9A90C0, false);
            if (v != null) g.drawString(font, Component.translatable("jjkcraft.vow.since", VowClient.clock(now - v.since())), x + 150, cy + 27, 0xFF8A8098, false);
        }
        int by = y + ids.size() * 46 + 4;
        g.drawCenteredString(font, Component.translatable("jjkcraft.vow.penalty"), width / 2, by, 0xFFC87070);
        if (d.vowLockUntil > now) g.drawCenteredString(font, Component.translatable("jjkcraft.vow.locked", VowClient.clock(d.vowLockUntil - now)), width / 2, by + 12, 0xFFFF6060);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
