package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * Sure-hit counters, checked per occupant per sure-hit tick, in this order (Build spec section 5): Heavenly
 * Restriction origin, amplificationOn, simpleDomainOn or holding Hollow Wicker Basket (M5 item), party member of the
 * owner (same scoreboard team in v1). Any match = no sure-hit. The domain core calls this; the counters agent owns it.
 */
public final class Counters {
    private Counters() {}

    public static boolean blocksSureHit(LivingEntity occupant, Entity owner) {
        if (occupant == owner) return true;
        if (occupant instanceof Player p) {
            SorcererData d = p.getData(ModAttachments.SORCERER);
            if (d.origin == Origin.HEAVENLY_RESTRICTION) return true;
            if (d.amplificationOn) return true;
            if (d.simpleDomainOn) return true;
        }
        return owner != null && occupant.isAlliedTo(owner);
    }
}
