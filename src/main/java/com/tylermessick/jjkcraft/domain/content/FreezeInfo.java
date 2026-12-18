package com.tylermessick.jjkcraft.domain.content;

import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.domain.Counters;
import com.tylermessick.jjkcraft.domain.DomainView;
import com.tylermessick.jjkcraft.domain.SureHit;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Unlimited Void's sure-hit, "freeze_info": infinite information pours into every occupant without a counter.
 * Players are frozen player_on_t (80 t) with the information-overload screen, then free player_off_t (20 t), on a cycle
 * that starts at their first sure-hit; mobs are frozen for the rest of the domain (mob_freeze "full", or a tick count).
 * Each freeze is a {@link Freeze} hold (position held, no AI) plus a "uv_overload" SpellFx that follows the target: the
 * client draws the light pouring into its head and, for the frozen player, the overload screen. Owner immune: the
 * domain's owner takes no damage from anyone it has frozen (rule owner_immune_from_frozen, {@link DomainContent}).
 */
public final class FreezeInfo implements SureHit {
    public static final String NAME = "freeze_info";

    static final class Held {
        final LivingEntity entity;
        long until;
        SpellFx fx;

        Held(LivingEntity e) { this.entity = e; }
    }

    static final class State {
        final Map<UUID, Long> cycleStart = new HashMap<>();
        final Map<UUID, Held> held = new HashMap<>();
    }

    static final Map<DomainView, State> ACTIVE = new IdentityHashMap<>();

    @Override
    public void start(DomainView d, Map<String, JsonElement> params) {
        ACTIVE.put(d, new State());
    }

    @Override
    public void apply(DomainView d, LivingEntity occ, Map<String, JsonElement> params) {
        State s = ACTIVE.computeIfAbsent(d, k -> new State());
        ServerLevel level = d.level();
        long now = level.getGameTime();
        long until;
        if (occ instanceof Player) {
            int on = Math.max(1, i(params, "player_on_t", 80)), off = Math.max(0, i(params, "player_off_t", 20));
            long c0 = s.cycleStart.computeIfAbsent(occ.getUUID(), k -> now);
            long ph = (now - c0) % (on + off);
            if (ph >= on) return; // the free second
            until = now + (on - ph);
        } else {
            JsonElement mf = params.get("mob_freeze");
            boolean full = mf == null || !mf.isJsonPrimitive() || !mf.getAsJsonPrimitive().isNumber();
            until = full ? Math.max(d.endTick(), now + 20) : now + mf.getAsInt();
        }
        freeze(d, s, occ, until, now);
    }

    @Override
    public void tick(DomainView d, Map<String, JsonElement> params) {
        State s = ACTIVE.get(d);
        if (s == null) return;
        long now = d.level().getGameTime();
        Iterator<Held> it = s.held.values().iterator();
        while (it.hasNext()) {
            Held h = it.next();
            LivingEntity e = h.entity;
            boolean gone = e.isRemoved() || !e.isAlive() || e.level() != d.level();
            // a counter switched on (Domain Amplification) frees them at once; the hold also simply runs out
            if (gone || now >= h.until || Counters.blocksSureHit(e, d.owner())) {
                if (!gone && now < h.until) release(e);
                if (h.fx != null && !h.fx.isRemoved()) h.fx.discard();
                it.remove();
                continue;
            }
            // something else let go of the hold early (a cinematic lock ending releases its participants): hold again
            if (!Freeze.isFrozen(e)) Freeze.hold(e, h.until, Freeze.Kind.HITSTOP);
        }
    }

    @Override
    public void stop(DomainView d, Map<String, JsonElement> params) {
        State s = ACTIVE.remove(d);
        if (s == null) return;
        for (Held h : s.held.values()) {
            if (!h.entity.isRemoved()) release(h.entity);
            if (h.fx != null && !h.fx.isRemoved()) h.fx.discard();
        }
        s.held.clear();
    }

    private static void freeze(DomainView d, State s, LivingEntity e, long until, long now) {
        Held h = s.held.get(e.getUUID());
        boolean fresh = h == null || h.until <= now;
        if (h == null) {
            h = new Held(e);
            s.held.put(e.getUUID(), h);
        }
        if (until <= h.until && !fresh) return;
        h.until = until;
        Freeze.hold(e, until, Freeze.Kind.HITSTOP);
        e.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
        if (fresh || h.fx == null || h.fx.isRemoved()) {
            if (h.fx != null && !h.fx.isRemoved()) h.fx.discard();
            SpellFx fx = SpellFx.create(d.level(), "uv_overload", "limitless", e.position());
            fx.setFollow(e).setOwner(d.owner()).setLife((int) (until - now) + 2).setSize(e.getBbHeight())
                    .setStyle(e instanceof Player ? 1 : 0).setLen(until - now);
            d.level().addFreshEntity(fx);
            h.fx = fx;
            d.level().playSound(null, e.getX(), e.getY() + e.getBbHeight() * 0.8, e.getZ(), DomainSounds.UV_PULSE.value(),
                    SoundSource.PLAYERS, 0.9f, e instanceof Player ? 1f : 0.85f);
        } else {
            h.fx.setLife(h.fx.tickCount + (int) (until - now) + 2);
        }
    }

    /** Lets go of a freeze_info hold, never a cinematic lock that started on top of it. */
    private static void release(LivingEntity e) {
        if (!Freeze.isLocked(e)) Freeze.release(e);
    }

    /** True while {@code e} is held by an Unlimited Void (any running one). */
    public static boolean frozen(Entity e) {
        for (State s : ACTIVE.values()) {
            Held h = s.held.get(e.getUUID());
            if (h != null && h.until > e.level().getGameTime()) return true;
        }
        return false;
    }

    /** True while {@code attacker} is held by a running Unlimited Void that {@code owner} cast. */
    static boolean frozenBy(Entity attacker, Entity owner) {
        for (Map.Entry<DomainView, State> en : ACTIVE.entrySet()) {
            if (en.getKey().owner() != owner) continue;
            Held h = en.getValue().held.get(attacker.getUUID());
            if (h != null && h.until > attacker.level().getGameTime()) return true;
        }
        return false;
    }

    static int i(Map<String, JsonElement> p, String k, int def) {
        JsonElement e = p.get(k);
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsInt() : def;
    }

    static void clearAll() {
        for (State s : ACTIVE.values()) for (Held h : s.held.values()) if (h.fx != null && !h.fx.isRemoved()) h.fx.discard();
        ACTIVE.clear();
    }
}
