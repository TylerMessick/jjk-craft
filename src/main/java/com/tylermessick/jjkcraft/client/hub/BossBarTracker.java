package com.tylermessick.jjkcraft.client.hub;

import com.tylermessick.jjkcraft.JjkCraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Counts boss bars drawn this frame (from the overlay event), so the mission tracker steps aside during a boss fight. */
@EventBusSubscriber(modid = JjkCraft.MOD_ID, value = Dist.CLIENT)
final class BossBarTracker {
    private BossBarTracker() {}

    static int count, seen;

    @SubscribeEvent
    static void onBar(CustomizeGuiOverlayEvent.BossEventProgress e) {
        seen++;
    }

    @SubscribeEvent
    static void onFrame(RenderGuiEvent.Post e) {
        count = seen;
        seen = 0;
    }
}
