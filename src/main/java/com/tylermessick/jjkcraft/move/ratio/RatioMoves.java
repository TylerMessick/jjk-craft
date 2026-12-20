package com.tylermessick.jjkcraft.move.ratio;

import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.move.techb.TechB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Ratio: precision melee. 7:3 Mark (line criticals), Overtime (after-hours Output), Collapse (a wall shattered at its
 * 7:3 point, cutscene), Cleaver Rush (four strokes, the last on the line). No domain.
 */
public final class RatioMoves {
    private RatioMoves() {}

    public static final String TECHNIQUE = "ratio";

    public static void init(IEventBus modBus) {
        TechB.init(modBus);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, LivingIncomingDamageEvent.class, RatioMarks::onDamage);
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> RatioMarks.clearOwner(e.getEntity().getUUID()));
    }

    public static void register() {
        Executors.register("mark", MarkExec::new);
        Executors.register("buff_window", Overtime::new);
        Executors.register("wall_collapse", Collapse::new);
        Executors.register("dash_combo", CleaverRush::new);
    }
}
