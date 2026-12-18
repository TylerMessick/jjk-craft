package com.tylermessick.jjkcraft.cinematic;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.net.S2CCinematicEnd;
import com.tylermessick.jjkcraft.net.S2CCinematicStart;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Cinematic Lock (Build spec section 5): participants are frozen and take no non-cinematic damage for the cinematic's
 * length; queued damage lands at the 'impact' mark using the positions locked at trigger; release at 'release' or
 * length + 10t. Any player participant besides the caster forces SHORT, capped at 50t (PvP rule). FULL plays once per
 * 900t per caster, otherwise SHORT.
 */
public final class CinematicLock {
    private CinematicLock() {}

    public enum Mode { FULL, SHORT, OFF }

    public static final int PVP_MAX_T = 50;
    public static final int FULL_COOLDOWN_T = 900;

    private static final Map<UUID, Long> LAST_FULL = new HashMap<>();
    private static final List<Active> ACTIVE = new ArrayList<>();
    /** True while queued cinematic damage is being applied, so the damage event lets it through the lock. */
    public static boolean applying;

    public static final class Active {
        public final CinematicData data;
        public final Entity caster;
        public final List<Entity> participants;
        public final Mode mode;
        public final long start;
        public final int impactAt, endAt;
        final Runnable impact, release;
        boolean impacted;

        Active(CinematicData data, Entity caster, List<Entity> participants, Mode mode, long start, int impactAt, int endAt,
               Runnable impact, Runnable release) {
            this.data = data; this.caster = caster; this.participants = participants; this.mode = mode;
            this.start = start; this.impactAt = impactAt; this.endAt = endAt; this.impact = impact; this.release = release;
        }
    }

    /** Mode rules as a pure function, so tests can check them without a world. */
    public static Mode mode(Entity caster, List<Entity> participants, long now, String serverCap) {
        if ("off".equals(serverCap)) return Mode.OFF;
        boolean pvp = participants.stream().anyMatch(p -> p != caster && p instanceof Player);
        if (pvp || "short".equals(serverCap)) return Mode.SHORT;
        Long last = LAST_FULL.get(caster.getUUID());
        if (last != null && now - last < FULL_COOLDOWN_T) return Mode.SHORT;
        return Mode.FULL;
    }

    /**
     * Starts a cinematic. {@code impact} runs once on the impact mark (immediately if the cinematic is off or missing).
     * Returns the running cinematic, or null when it played instantly.
     */
    public static Active begin(String id, Entity caster, List<Entity> targets, Runnable impact) {
        return begin(id, caster, targets, impact, () -> {});
    }

    /** As {@link #begin(String, Entity, List, Runnable)}, plus {@code release} once everyone is unfrozen (e.g. knockback). */
    public static Active begin(String id, Entity caster, List<Entity> targets, Runnable impact, Runnable release) {
        ServerLevel level = (ServerLevel) caster.level();
        long now = level.getGameTime();
        CinematicData data = CinematicData.get(id).orElse(null);
        List<Entity> participants = new ArrayList<>();
        participants.add(caster);
        for (Entity t : targets) if (t != caster && !participants.contains(t)) participants.add(t);
        String cap = JjkConfig.SERVER_SPEC.isLoaded() ? JjkConfig.CINEMATIC_MAX_MODE.get() : "full";
        Mode mode = data == null ? Mode.OFF : mode(caster, participants, now, cap);
        if (mode == Mode.OFF) {
            applyImpact(impact);
            release.run();
            return null;
        }
        boolean shortMode = mode == Mode.SHORT;
        int endAt = data.ticks(shortMode);
        if (participants.stream().anyMatch(p -> p != caster && p instanceof Player)) endAt = Math.min(endAt, PVP_MAX_T);
        int impactAt = Math.min(data.impactTick(shortMode), endAt);
        if (mode == Mode.FULL) LAST_FULL.put(caster.getUUID(), now);
        for (Entity p : participants) Freeze.hold(p, now + endAt + 10, Freeze.Kind.CINEMATIC);
        Active a = new Active(data, caster, participants, mode, now, impactAt, endAt, impact, release);
        ACTIVE.add(a);
        int seed = (int) (now * 31 + caster.getId());
        S2CCinematicStart pkt = new S2CCinematicStart(data.id(), caster.getId(),
                participants.stream().map(Entity::getId).toList(), seed, mode.ordinal(), now);
        PacketDistributor.sendToPlayersNear(level, null, caster.getX(), caster.getY(), caster.getZ(), 64, pkt);
        if (impactAt == 0) fire(a);
        return a;
    }

    public static boolean isActive(Entity e) {
        for (Active a : ACTIVE) if (a.participants.contains(e)) return true;
        return false;
    }

    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        Iterator<Active> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Active a = it.next();
            if (a.caster.level() != level) continue;
            long t = now - a.start;
            if (!a.impacted && t >= a.impactAt) fire(a);
            if (t >= a.endAt || a.caster.isRemoved()) {
                it.remove();
                for (Entity p : a.participants) Freeze.release(p);
                if (!a.impacted) fire(a);
                a.release.run();
                PacketDistributor.sendToPlayersNear(level, null, a.caster.getX(), a.caster.getY(), a.caster.getZ(), 64,
                        new S2CCinematicEnd(a.data.id(), a.caster.getId()));
            }
        }
    }

    private static void fire(Active a) {
        a.impacted = true;
        applyImpact(a.impact);
    }

    private static void applyImpact(Runnable impact) {
        applying = true;
        try {
            impact.run();
        } finally {
            applying = false;
        }
    }

    /**
     * Ends {@code caster}'s running cinematic now (its domain collapsed under it): participants are let go, release runs,
     * clients are told; an impact not reached yet never fires.
     */
    public static void stop(Entity caster) {
        Iterator<Active> it = ACTIVE.iterator();
        while (it.hasNext()) {
            Active a = it.next();
            if (a.caster != caster && !a.caster.getUUID().equals(caster.getUUID())) continue;
            it.remove();
            for (Entity p : a.participants) if (Freeze.isLocked(p)) Freeze.release(p);
            a.impacted = true;
            a.release.run();
            if (caster.level() instanceof ServerLevel level) {
                PacketDistributor.sendToPlayersNear(level, null, caster.getX(), caster.getY(), caster.getZ(), 64,
                        new S2CCinematicEnd(a.data.id(), a.caster.getId()));
            }
        }
    }

    public static void clear() {
        ACTIVE.clear();
        LAST_FULL.clear();
    }

    public static void forget(ServerPlayer p) {
        LAST_FULL.remove(p.getUUID());
    }
}
