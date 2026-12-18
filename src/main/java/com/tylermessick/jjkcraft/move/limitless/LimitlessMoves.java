package com.tylermessick.jjkcraft.move.limitless;

import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.move.Hit;
import net.neoforged.bus.api.IEventBus;

/**
 * Limitless technique: everything server/common for its moves. init() runs in the mod constructor (own DeferredRegisters,
 * mod-bus listeners); register() runs in common setup (Executors.register calls).
 * <ul>
 * <li>infinity_field: Infinity (Z), {@link InfinityField} + {@link InfinitySystem}</li>
 * <li>pull_field: Blue tap/hold (X) and Maximum Blue (V), {@link PullField}</li>
 * <li>push_beam: Red (C), {@link RedBeam}</li>
 * <li>beam: Hollow Purple (B), {@link PurpleBeam}</li>
 * </ul>
 */
public final class LimitlessMoves {
    private LimitlessMoves() {}

    private static boolean registered;

    public static void init(IEventBus modBus) {
    }

    public static void register() {
        Executors.register("infinity_field", InfinityField::new);
        Executors.register("pull_field", PullField::new);
        Executors.register("push_beam", RedBeam::new);
        Executors.register("beam", PurpleBeam::new);
        if (!registered) {
            registered = true;
            Hit.addBlocker(InfinitySystem::blocksTechnique);
        }
    }
}
