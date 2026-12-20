package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.move.limitless.LimitlessMoves;
import com.tylermessick.jjkcraft.move.sentencing.SentencingMoves;
import com.tylermessick.jjkcraft.move.strawdoll.StrawDollMoves;
import com.tylermessick.jjkcraft.move.tenshadows.TenShadowsMoves;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** One entry point per technique package, so techniques are built independently. */
public final class TechniqueBootstrap {
    private TechniqueBootstrap() {}

    public static void init(IEventBus modBus) {
        LimitlessMoves.init(modBus);
        TenShadowsMoves.init(modBus);
        StrawDollMoves.init(modBus);
        SentencingMoves.init(modBus);
        com.tylermessick.jjkcraft.vow.VowSounds.init(modBus); // m5-e: vows, cursed tools, the Cursed Forge
        com.tylermessick.jjkcraft.vow.VowSystem.init();
        com.tylermessick.jjkcraft.tool.CursedTools.init(modBus);
        modBus.addListener(FMLCommonSetupEvent.class, e -> e.enqueueWork(() -> {
            LimitlessMoves.register();
            TenShadowsMoves.register();
            StrawDollMoves.register();
            SentencingMoves.register();
        }));
    }
}
