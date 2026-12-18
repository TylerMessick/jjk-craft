package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.JjkCraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.function.IntConsumer;

/**
 * Server-tick task scheduler (Build spec section 7: Scheduler.schedule(t, fn), Scheduler.repeat(every, times, fn)).
 * Tasks run at the end of the server tick. Tasks given an owner are cancelled when that owner's technique state is
 * cleaned up (technique change, death, logout); {@link Ctx#schedule} and {@link Ctx#repeat} set the owner for you.
 * A task that throws is logged and dropped; it never takes the server down.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class Scheduler {
    private Scheduler() {}

    public static final class Task {
        final @Nullable UUID owner;
        final int every;
        int left;
        long due;
        final IntConsumer fn;
        int run;
        boolean cancelled;

        Task(@Nullable UUID owner, long due, int every, int times, IntConsumer fn) {
            this.owner = owner; this.due = due; this.every = every; this.left = times; this.fn = fn;
        }

        public void cancel() {
            cancelled = true;
        }

        public boolean done() {
            return cancelled || left <= 0;
        }
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Task> ADDED = new ArrayList<>();
    private static long tick;

    /** Runs {@code fn} once, {@code delay} ticks from now (0 = at the end of this tick). */
    public static Task schedule(int delay, Runnable fn) {
        return schedule(null, delay, fn);
    }

    public static Task schedule(@Nullable UUID owner, int delay, Runnable fn) {
        return add(new Task(owner, tick + Math.max(0, delay), 1, 1, i -> fn.run()));
    }

    /** Runs {@code fn(i)} for i = 0..times-1, the first now (end of this tick), then every {@code every} ticks. */
    public static Task repeat(int every, int times, IntConsumer fn) {
        return repeat(null, every, times, fn);
    }

    public static Task repeat(@Nullable UUID owner, int every, int times, IntConsumer fn) {
        return add(new Task(owner, tick, Math.max(1, every), times, fn));
    }

    private static Task add(Task t) {
        synchronized (ADDED) {
            ADDED.add(t);
        }
        return t;
    }

    /** Cancels every pending task of {@code owner}. */
    public static void cancel(UUID owner) {
        synchronized (ADDED) {
            for (Task t : ADDED) if (owner.equals(t.owner)) t.cancel();
        }
        for (Task t : TASKS) if (owner.equals(t.owner)) t.cancel();
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post e) {
        synchronized (ADDED) {
            TASKS.addAll(ADDED);
            ADDED.clear();
        }
        Iterator<Task> it = TASKS.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (t.done()) {
                it.remove();
                continue;
            }
            if (tick < t.due) continue;
            try {
                t.fn.accept(t.run++);
            } catch (Throwable ex) {
                JjkCraft.LOG.error("scheduled technique task failed", ex);
                t.cancel();
            }
            t.left--;
            t.due = tick + t.every;
            if (t.done()) it.remove();
        }
        tick++;
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        TASKS.clear();
        synchronized (ADDED) {
            ADDED.clear();
        }
    }
}
