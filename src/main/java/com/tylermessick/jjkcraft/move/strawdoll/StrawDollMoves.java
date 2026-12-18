package com.tylermessick.jjkcraft.move.strawdoll;

import net.neoforged.bus.api.IEventBus;

/**
 * StrawDoll technique: everything server/common for its moves. init() runs in the mod constructor (own DeferredRegisters,
 * mod-bus listeners); register() runs in common setup (Executors.register calls).
 */
public final class StrawDollMoves {
    private StrawDollMoves() {}

    public static void init(IEventBus modBus) {
    }

    public static void register() {
    }
}
