package com.tylermessick.jjkcraft.client.world;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.net.S2CNegativeEnergy;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/** Client side of the Negative Energy map: the value under the player (from the server) on the F3 screen. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
public final class WorldClient {
    private WorldClient() {}

    /** Last readout from the server, or null before the first one. */
    public static S2CNegativeEnergy ne;
    /** Client game time of the last readout. */
    public static long neAt;

    public static void onNegativeEnergy(S2CNegativeEnergy p) {
        ne = p;
        Minecraft mc = Minecraft.getInstance();
        neAt = mc.level == null ? 0 : mc.level.getGameTime();
    }

    public static int value() {
        return ne == null ? -1 : ne.value();
    }

    @SubscribeEvent
    static void onDebugText(CustomizeGuiOverlayEvent.DebugText e) {
        Minecraft mc = Minecraft.getInstance();
        if (ne == null || mc.player == null || !mc.getDebugOverlay().showDebugScreen()) return;
        // near the top of the left column, under the version and fps lines, where it is read at a glance
        var left = e.getLeft();
        int at = Math.min(2, left.size());
        left.add(at, "");
        left.add(at + 1, readout(ne).getString());
        left.add(at + 2, ne.pinned() ? "  (pinned by /jjk ne set)" : String.format("  villagers +%d, deaths +%d, night +%d, structures +%d, exorcised -%d",
                ne.villagers(), ne.deaths(), ne.night(), ne.structures(), ne.relief()));
    }

    /** "Negative Energy 42 / 100: Grade 3 curses" */
    public static Component readout(S2CNegativeEnergy p) {
        int tier = CurseGrades.band(p.value());
        return Component.translatable("jjkcraft.ne.readout", p.value(), Component.translatable(CurseGrades.tierKey(tier)))
                .withStyle(tier >= CurseGrades.TIER_G1 ? ChatFormatting.RED : tier >= CurseGrades.TIER_G2 ? ChatFormatting.GOLD : ChatFormatting.WHITE);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        ne = null;
    }
}
