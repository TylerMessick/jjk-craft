package com.tylermessick.jjkcraft.move.limitless;

import net.neoforged.bus.api.IEventBus;

/**
 * Limitless technique: everything server/common for its moves. init() runs in the mod constructor (own DeferredRegisters,
 * mod-bus listeners); register() runs in common setup (Executors.register calls).
 */
public final class LimitlessMoves {
    private LimitlessMoves() {}

    public static void init(IEventBus modBus) {
    }

    public static void register() {
    }
}
