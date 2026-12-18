package com.tylermessick.jjkcraft.move;

import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a caster's techniques left in the world: summons, marks, SpellFx shapes, auras, barriers, plus cleanup callbacks.
 * {@link #clear} discards it all and cancels the owner's {@link Scheduler} tasks; the cast pipeline calls it on
 * technique change, death and logout (Build spec section 8, "clean up on state change").
 * Executors register through {@link Ctx#own(Entity)} and {@link Ctx#onCleanup(Runnable)}.
 */
public final class Owned {
    private Owned() {}

    private static final Map<UUID, List<Entity>> ENTITIES = new HashMap<>();
    private static final Map<UUID, List<Runnable>> CLEANUPS = new HashMap<>();

    public static <E extends Entity> E add(UUID owner, E e) {
        List<Entity> l = ENTITIES.computeIfAbsent(owner, k -> new ArrayList<>());
        l.removeIf(Entity::isRemoved);
        l.add(e);
        return e;
    }

    public static void onCleanup(UUID owner, Runnable r) {
        CLEANUPS.computeIfAbsent(owner, k -> new ArrayList<>()).add(r);
    }

    /** Live entities the owner has, optionally only those of a class. */
    public static <E extends Entity> List<E> entities(UUID owner, Class<E> type) {
        List<E> out = new ArrayList<>();
        List<Entity> l = ENTITIES.get(owner);
        if (l == null) return out;
        l.removeIf(Entity::isRemoved);
        for (Entity e : l) if (type.isInstance(e)) out.add(type.cast(e));
        return out;
    }

    public static void forget(UUID owner, Entity e) {
        List<Entity> l = ENTITIES.get(owner);
        if (l != null) l.remove(e);
    }

    /** Discards every owned entity, runs every cleanup callback and cancels the owner's scheduled tasks. */
    public static void clear(UUID owner) {
        List<Entity> l = ENTITIES.remove(owner);
        if (l != null) for (Entity e : l) if (!e.isRemoved()) e.discard();
        List<Runnable> c = CLEANUPS.remove(owner);
        if (c != null) for (Runnable r : c) {
            try {
                r.run();
            } catch (Throwable ex) {
                com.tylermessick.jjkcraft.JjkCraft.LOG.error("technique cleanup failed", ex);
            }
        }
        Scheduler.cancel(owner);
    }

    public static void clearAll() {
        ENTITIES.clear();
        CLEANUPS.clear();
    }
}
