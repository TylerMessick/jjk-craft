package com.tylermessick.jjkcraft.world;

import net.neoforged.bus.api.IEventBus;

/** M4 world registries: the chunk Negative Energy attachment and the Cursed Cores. Called from the mod constructor. */
public final class WorldSetup {
    private WorldSetup() {}

    public static void init(IEventBus modBus) {
        NegativeEnergy.ATTACHMENTS.register(modBus);
        WorldItems.init(modBus);
    }
}
