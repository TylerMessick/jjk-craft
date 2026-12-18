package com.tylermessick.jjkcraft.move.flames;

import com.tylermessick.jjkcraft.domain.SureHits;
import com.tylermessick.jjkcraft.move.Executors;
import net.neoforged.bus.api.IEventBus;

/**
 * Disaster Flames: area denial with fire. Fire from this kit is technique damage, so Fire Resistance does not stop it
 * (the burning it sets is the vanilla one on top).
 * <ul>
 *   <li>Ember Insects (homing_swarm): five fire insects that home in and explode on contact.</li>
 *   <li>Volcano (eruption): the ground cracks and glows for telegraph_t, then erupts, launches and leaves a lava pool.</li>
 *   <li>Flame Breath (breath_cone, hold): a cone of fire from the mouth while held, CE per second.</li>
 *   <li>Maximum: Meteor (meteor, cinematic): a molten rock from 80 blocks up, a crater and a fire field.</li>
 *   <li>Coffin of the Iron Mountain (domain, sure-hit area_dot): volcanic heat on everyone inside.</li>
 * </ul>
 */
public final class FlameMoves {
    private FlameMoves() {}

    public static final String TECHNIQUE = "disaster_flames";

    public static void init(IEventBus modBus) {
        SureHits.register(AreaDot.NAME, new AreaDot());
    }

    public static void register() {
        Executors.register("homing_swarm", EmberInsects::new);
        Executors.register("eruption", Volcano::new);
        Executors.register("breath_cone", FlameBreath::new);
        Executors.register("meteor", Meteor::new);
    }
}
