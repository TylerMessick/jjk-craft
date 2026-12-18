package com.tylermessick.jjkcraft.client.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.hub.HubNet;
import com.tylermessick.jjkcraft.hub.HubReg;
import com.tylermessick.jjkcraft.hub.Mission;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Client side of the hub: the latest board state, the mission tracker under the boss bars, the examiner renderer. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HubClient {
    private HubClient() {}

    public static volatile HubNet.S2CHubState state;
    /** Smoke hook: how many times the board screen was opened. */
    public static int opened;

    public static void onState(HubNet.S2CHubState s) {
        state = s;
        Minecraft mc = Minecraft.getInstance();
        if (s.open()) {
            if (mc.screen instanceof MissionBoardScreen b) b.refresh();
            else {
                mc.setScreen(new MissionBoardScreen());
                opened++;
            }
        }
    }

    @SubscribeEvent
    static void onRenderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(HubReg.EXAMINER.get(), ExaminerRenderer::new);
    }

    @SubscribeEvent
    static void onLayers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, JjkCraft.id("mission_tracker"), new Tracker());
    }

    // ---------------------------------------------------------------- text

    /** "Exorcise 3 Grade 4 curses" etc. */
    public static MutableComponent goal(Mission m) {
        Component grade = Component.translatable("grade.jjkcraft." + m.grade());
        return switch (m.type()) {
            case "cleanse" -> Component.translatable("jjkcraft.mission.goal.cleanse", m.count());
            case "deliver" -> Component.translatable("jjkcraft.mission.goal.deliver", m.count(),
                    Component.translatable(net.minecraft.Util.makeDescriptionId("item", ResourceLocation.parse(m.item()))));
            default -> Component.translatable("jjkcraft.mission.goal.exorcise", m.count(), grade);
        };
    }

    /** "Plains, 320 m northeast" from the server's "biome|distance|dir". */
    public static MutableComponent area(Mission m) {
        if (m.area().isEmpty()) return Component.translatable("jjkcraft.mission.area.board");
        String[] p = m.area().split("\\|");
        ResourceLocation b = ResourceLocation.parse(p[0]);
        return Component.translatable("jjkcraft.mission.area", Component.translatable("biome." + b.getNamespace() + "." + b.getPath()),
                p.length > 1 ? p[1] : "?", Component.translatable("jjkcraft.dir." + (p.length > 2 ? p[2] : "n")));
    }

    public static String progressText(Mission m, int progress) {
        if ("cleanse".equals(m.type())) return progress >= m.count() ? "1/1" : "0/1";
        return Math.min(progress, m.count()) + "/" + m.count();
    }

    /** Active mission (and exam) line under the boss bars, top centre. */
    static final class Tracker implements LayeredDraw.Layer {
        @Override
        public void render(GuiGraphics g, DeltaTracker delta) {
            Minecraft mc = Minecraft.getInstance();
            HubNet.S2CHubState s = state;
            if (s == null || mc.options.hideGui || mc.player == null) return;
            int w = g.guiWidth();
            int y = 4;
            if (BossBarTracker.count > 0) return; // a boss fight keeps the top of the screen
            if (!s.exam().isEmpty()) {
                Component c = Component.translatable("jjkcraft.hub.tracker_exam", Component.translatable("grade.jjkcraft." + (s.grade() + 1)));
                banner(g, mc, c, w / 2, y, 0xFFE0C068);
                return;
            }
            if (s.active() < 0 || s.active() >= s.offers().size()) return;
            Mission m = s.offers().get(s.active());
            boolean done = "cleanse".equals(m.type()) ? s.progress() >= m.count() : s.progress() >= m.count();
            MutableComponent line = goal(m).append("  ").append(Component.literal(progressText(m, s.progress()))
                    .withStyle(done ? ChatFormatting.GREEN : ChatFormatting.WHITE));
            banner(g, mc, line, w / 2, y, 0xFFEDE3CF);
            if (!m.area().isEmpty() || done) {
                Component sub = done ? Component.translatable("jjkcraft.mission.return") : area(m);
                g.drawCenteredString(mc.font, sub, w / 2, y + 13, done ? 0xFF9BD67E : 0xFFB8AE9C);
            }
        }

        private static void banner(GuiGraphics g, Minecraft mc, Component c, int cx, int y, int color) {
            int tw = mc.font.width(c);
            g.fill(cx - tw / 2 - 8, y - 2, cx + tw / 2 + 8, y + 10, 0x9A120E0C);
            g.fill(cx - tw / 2 - 8, y + 10, cx + tw / 2 + 8, y + 11, 0xCC8E1B2C);
            g.drawCenteredString(mc.font, c, cx, y, color);
        }
    }
}
