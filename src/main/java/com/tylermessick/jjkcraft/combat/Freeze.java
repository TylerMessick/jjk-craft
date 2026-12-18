package com.tylermessick.jjkcraft.combat;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side holds: hitstop, stagger and the Cinematic Lock all freeze entities in place for a number of ticks.
 * A frozen mob gets no AI; every frozen entity keeps its stored position and has no motion.
 */
public final class Freeze {
    private Freeze() {}

    public enum Kind { HITSTOP, STAGGER, CINEMATIC }

    private static final class Entry {
        Entity entity;
        long until;
        Vec3 pos;
        final float yRot, xRot;
        final boolean prevNoAi, prevNoGravity;
        Kind kind;

        Entry(Entity e, long until, Kind kind) {
            this.entity = e;
            this.until = until;
            this.kind = kind;
            this.pos = e.position();
            this.yRot = e.getYRot();
            this.xRot = e.getXRot();
            this.prevNoAi = e instanceof Mob m && m.isNoAi();
            this.prevNoGravity = e.isNoGravity();
        }
    }

    private static final Map<UUID, Entry> FROZEN = new HashMap<>();

    /** Freezes {@code e} until level time {@code until}. Re-freezing keeps the original stored position. */
    public static void hold(Entity e, long until, Kind kind) {
        Entry prev = FROZEN.get(e.getUUID());
        if (prev != null) {
            prev.until = Math.max(prev.until, until);
            if (kind.ordinal() > prev.kind.ordinal()) prev.kind = kind;
            return;
        }
        Entry en = new Entry(e, until, kind);
        FROZEN.put(e.getUUID(), en);
        if (e instanceof Mob m) m.setNoAi(true);
        if (kind != Kind.STAGGER) {
            e.setNoGravity(true);
            e.setDeltaMovement(Vec3.ZERO);
        }
    }

    /**
     * Re-anchors a hold after {@code from} was moved to another place or dimension (a domain instance moves its
     * occupants; a mob that changes dimension is a new entity with the same UUID), so the hold keeps {@code to} at its
     * new spot instead of pulling it back.
     */
    public static void moved(Entity from, Entity to) {
        Entry en = FROZEN.get(from.getUUID());
        if (en == null) return;
        en.entity = to;
        en.pos = to.position();
    }

    public static boolean isFrozen(Entity e) {
        return FROZEN.containsKey(e.getUUID());
    }

    public static boolean isLocked(Entity e) {
        Entry en = FROZEN.get(e.getUUID());
        return en != null && en.kind == Kind.CINEMATIC;
    }

    public static void release(Entity e) {
        Entry en = FROZEN.remove(e.getUUID());
        if (en != null) restore(en);
    }

    private static void restore(Entry en) {
        Entity e = en.entity;
        if (e instanceof Mob m) m.setNoAi(en.prevNoAi);
        e.setNoGravity(en.prevNoGravity);
    }

    public static void tick(ServerLevel level) {
        long now = level.getGameTime();
        Iterator<Entry> it = FROZEN.values().iterator();
        while (it.hasNext()) {
            Entry en = it.next();
            Entity e = en.entity;
            if (e.level() != level) continue;
            if (e.isRemoved() || now >= en.until) {
                it.remove();
                if (!e.isRemoved()) restore(en);
                continue;
            }
            if (en.kind == Kind.STAGGER) continue; // stagger only takes away AI; the knockback still flies
            e.setDeltaMovement(Vec3.ZERO);
            if (e instanceof ServerPlayer sp) {
                if (e.position().distanceToSqr(en.pos) > 0.0025) sp.connection.teleport(en.pos.x, en.pos.y, en.pos.z, sp.getYRot(), sp.getXRot());
            } else {
                e.setPos(en.pos);
                e.setYRot(en.yRot);
                e.setXRot(en.xRot);
            }
        }
    }

    /** Clears every hold (server stop, tests). */
    public static void clear() {
        FROZEN.values().forEach(en -> { if (!en.entity.isRemoved()) restore(en); });
        FROZEN.clear();
    }
}
