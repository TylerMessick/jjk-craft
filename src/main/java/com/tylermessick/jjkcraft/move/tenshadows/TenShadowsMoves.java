package com.tylermessick.jjkcraft.move.tenshadows;

import net.neoforged.bus.api.IEventBus;

/**
 * TenShadows technique: everything server/common for its moves. init() runs in the mod constructor (own DeferredRegisters,
 * mod-bus listeners); register() runs in common setup (Executors.register calls).
 */
public final class TenShadowsMoves {
    private TenShadowsMoves() {}

    public static void init(IEventBus modBus) {
    }

    public static void register() {
    }
}
