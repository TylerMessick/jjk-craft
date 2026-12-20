package com.tylermessick.jjkcraft.client.tools;

import com.tylermessick.jjkcraft.tool.forge.CursedForge;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Client wiring of the m5-e systems: the Cursed Forge screen, cursed tool effects, the Vows key and HUD. */
public final class ToolsClient {
    private ToolsClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterMenuScreensEvent.class, e -> e.register(CursedForge.MENU.get(), ForgeScreen::new));
        modBus.addListener(FMLClientSetupEvent.class, e -> e.enqueueWork(ToolKinds::register));
        com.tylermessick.jjkcraft.client.vow.VowClient.init(modBus);
    }
}
