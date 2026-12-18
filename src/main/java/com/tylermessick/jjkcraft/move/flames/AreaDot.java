package com.tylermessick.jjkcraft.move.flames;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.Map;

/**
 * Coffin of the Iron Mountain's sure-hit, "area_dot": volcanic heat on every occupant each interval (the domain core
 * skips anyone a counter protects): {@code damage} as technique damage, which Fire Resistance does not stop, and
 * {@code burn_t} ticks ablaze. The owner is never touched. Each pulse a sheet of fire clings to the body (df_sear).
 */
public final class AreaDot implements SureHit {
    public static final String NAME = "area_dot";

    @Override
    public void apply(DomainView d, LivingEntity occ, Map<String, JsonElement> params) {
        if (occ == d.owner() || !occ.isAlive()) return;
        float dmg = f(params, "damage", 7f);
        Hit.strike(d.owner(), null, occ, dmg, List.of(Hit.SURE_HIT));
        occ.igniteForTicks((int) f(params, "burn_t", 60));
        SpellFx fx = SpellFx.create(d.level(), DfFx.SEAR, FlameMoves.TECHNIQUE, occ.position());
        fx.setFollow(occ).setOwner(d.owner()).setLife(18).setSize(occ.getBbHeight()).setStyle(occ.getId());
        d.level().addFreshEntity(fx);
        Moves.play(occ, "jjkcraft:domain.cim_pulse", 0.7f, 0.9f + (occ.getId() % 5) * 0.04f);
    }

    static float f(Map<String, JsonElement> p, String k, float def) {
        JsonElement e = p.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsFloat() : def;
    }
}
