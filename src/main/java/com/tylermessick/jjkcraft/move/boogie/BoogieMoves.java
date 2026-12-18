package com.tylermessick.jjkcraft.move.boogie;

import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.move.techb.TechB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Boogie Woogie: position swaps on a clap. Swap Self, Swap Pair (last two tagged), Fake Clap (no swap; mobs dodge),
 * Brother Rush (three swaps, three punches). No domain.
 */
public final class BoogieMoves {
    private BoogieMoves() {}

    public static void init(IEventBus modBus) {
        TechB.init(modBus);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, Boogie::onTick);
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, Boogie::onHurt);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> Boogie.forget(e.getEntity().getUUID()));
    }

    public static void register() {
        Executors.register("swap", SwapExec::new);
        Executors.register("fake_clap", FakeClap::new);
        Executors.register("swap_combo", BrotherRush::new);
    }
}
