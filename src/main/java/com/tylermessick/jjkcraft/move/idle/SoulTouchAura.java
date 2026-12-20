package com.tylermessick.jjkcraft.move.idle;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Self-Embodiment of Perfection's sure-hit, "soul_touch_aura": Soul Touch on every occupant each interval (the domain
 * core skips anyone a counter protects; Domain Amplification fully blocks it): {@code damage} on the soul (armor does
 * nothing) and one more stack of slowness (amplifier = stacks - 1). At {@code stacks} the body is transfigured: a mob
 * dies, a player takes {@code player_damage}. The owner is never touched. A cyan soul mark shows the stacks (it_soul_mark).
 */
public final class SoulTouchAura implements SureHit {
    public static final String NAME = "soul_touch_aura";

    static final Map<DomainView, Map<UUID, Integer>> STACKS = new IdentityHashMap<>();
    static final Map<DomainView, Map<UUID, SpellFx>> MARKS = new IdentityHashMap<>();

    @Override
    public void start(DomainView d, Map<String, JsonElement> params) {
        STACKS.put(d, new HashMap<>());
        MARKS.put(d, new HashMap<>());
    }

    /** Current stacks on {@code e} in any running domain (tests, HUD). */
    public static int stacks(LivingEntity e) {
        int s = 0;
        for (Map<UUID, Integer> m : STACKS.values()) s = Math.max(s, m.getOrDefault(e.getUUID(), 0));
        return s;
    }

    @Override
    public void apply(DomainView d, LivingEntity occ, Map<String, JsonElement> params) {
        if (occ == d.owner() || !occ.isAlive()) return;
        Map<UUID, Integer> st = STACKS.computeIfAbsent(d, k -> new HashMap<>());
        int max = i(params, "stacks", 5);
        int n = st.merge(occ.getUUID(), 1, Integer::sum);
        float dmg = f(params, "damage", 8f);
        Hit.strike(d.owner(), null, occ, dmg, List.of(Hit.SURE_HIT, Hit.SOUL));
        occ.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, i(params, "slow_t", 40) + 20, Math.min(n, max) - 1, false, true));
        mark(d, occ, n);
        Moves.play(occ, "jjkcraft:domain.sep_pulse", 0.8f, 0.85f + n * 0.06f);
        if (n >= max && occ.isAlive()) {
            st.remove(occ.getUUID());
            if (occ instanceof Player) {
                Hit.strike(d.owner(), null, occ, f(params, "player_damage", 30f), List.of(Hit.SURE_HIT, Hit.SOUL, Hit.RAW));
            } else {
                Hit.strike(d.owner(), null, occ, Math.max(occ.getHealth() + occ.getAbsorptionAmount(), 1f) * 4f + 100f,
                        List.of(Hit.SURE_HIT, Hit.SOUL, Hit.RAW));
            }
            SpellFx fx = SpellFx.create(d.level(), ItFx.TRANSFIG, IdleMoves.TECHNIQUE, occ.position());
            fx.setFollow(occ).setOwner(d.owner()).setLife(14).setSize(occ.getBbHeight()).setLen(12);
            d.level().addFreshEntity(fx);
            Moves.play(occ, "jjkcraft:transfigured_humans.impact", 1f, 0.8f);
        }
    }

    private static void mark(DomainView d, LivingEntity occ, int n) {
        Map<UUID, SpellFx> m = MARKS.computeIfAbsent(d, k -> new HashMap<>());
        SpellFx fx = m.get(occ.getUUID());
        if (fx == null || fx.isRemoved()) {
            fx = SpellFx.create(d.level(), ItFx.SOUL_MARK, IdleMoves.TECHNIQUE, occ.position());
            fx.setFollow(occ).setOwner(d.owner()).setLife(0).setSize(occ.getBbHeight());
            d.level().addFreshEntity(fx);
            m.put(occ.getUUID(), fx);
        }
        fx.setStyle(n);
        fx.setLen(d.level().getGameTime() % 100000);
    }

    @Override
    public void tick(DomainView d, Map<String, JsonElement> params) {
        Map<UUID, SpellFx> m = MARKS.get(d);
        if (m == null) return;
        Iterator<Map.Entry<UUID, SpellFx>> it = m.entrySet().iterator();
        while (it.hasNext()) {
            SpellFx fx = it.next().getValue();
            if (fx.isRemoved()) it.remove();
        }
    }

    @Override
    public void stop(DomainView d, Map<String, JsonElement> params) {
        STACKS.remove(d);
        Map<UUID, SpellFx> m = MARKS.remove(d);
        if (m != null) for (SpellFx fx : m.values()) fx.discard();
    }

    static float f(Map<String, JsonElement> p, String k, float def) {
        JsonElement e = p.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsFloat() : def;
    }

    static int i(Map<String, JsonElement> p, String k, int def) {
        return (int) f(p, k, def);
    }
}
