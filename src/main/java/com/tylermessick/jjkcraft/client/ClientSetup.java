package com.tylermessick.jjkcraft.client;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.client.hud.CeBar;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = JjkCraft.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    private ClientSetup() {}

    @SubscribeEvent
    static void onGuiLayers(RegisterGuiLayersEvent e) {
        e.registerAbove(VanillaGuiLayers.FOOD_LEVEL, JjkCraft.id("ce_bar"), new CeBar());
    }
}
