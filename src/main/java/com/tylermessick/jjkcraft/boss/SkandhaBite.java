package com.tylermessick.jjkcraft.boss;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/**
 * Horizon of the Captivating Skandha's sure-hit, "skandha_bite": every interval a shikigami fish leaps out of the
 * domain's shallows at each occupant and bites ({@code damage} as sure-hit damage; counters protect as usual, the owner
 * is never touched). Each bite is a tw_bite shape: the fish breaks the water beside the occupant, arcs over and snaps.
 */
public final class SkandhaBite implements SureHit {
    public static final String NAME = "skandha_bite";

    @Override
    public void apply(DomainView d, LivingEntity occ, Map<String, JsonElement> params) {
        if (occ == d.owner() || !occ.isAlive()) return;
        JsonElement e = params.get("damage");
        float dmg = e != null && e.isJsonPrimitive() ? e.getAsFloat() : 4f;
        Hit.strike(d.owner(), null, occ, dmg, List.of(Hit.SURE_HIT));
        int seed = occ.getId() * 31 + (int) (d.level().getGameTime() / 10);
        double a = (seed % 360) * Math.PI / 180;
        Vec3 from = occ.position().add(Math.sin(a) * 2.2, 0, Math.cos(a) * 2.2);
        SpellFx fx = SpellFx.create(d.level(), "tw_bite", "", from);
        fx.setFollow(occ).setOwner(d.owner()).setLife(14).setSize(occ.getBbHeight()).setStyle(seed);
        d.level().addFreshEntity(fx);
        SoundEvent s = BossReg.sound("tidewyrm.bite");
        if (s != null) d.level().playSound(null, occ.getX(), occ.getY(), occ.getZ(), s, SoundSource.HOSTILE, 0.8f, 0.9f + (seed % 5) * 0.05f);
    }
}
