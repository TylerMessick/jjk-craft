package com.tylermessick.jjkcraft.entity.curse.high;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Server-side moving parts of the high-grade curses: projectiles (a point with velocity and gravity, drawn by a SpellFx
 * that rides it), delayed and repeating tasks (eruptions along a path, fields that tick while they last). Each belongs
 * to a curse and stops with it (death, discard, unload). Ticked once per level tick; nothing here is saved, so a reload
 * simply drops whatever was in flight.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class HighWorld {
    private HighWorld() {}

    /** A projectile. onHit gets the entity it touched, or null when it struck the ground or a block. */
    public static final class Proj {
        final CurseEntity owner;
        Vec3 pos, vel;
        final double gravity, radius;
        int life;
        @Nullable final SpellFx fx;
        final BiConsumer<Proj, LivingEntity> onHit;
        boolean done;

        Proj(CurseEntity owner, Vec3 pos, Vec3 vel, double gravity, double radius, int life, @Nullable SpellFx fx, BiConsumer<Proj, LivingEntity> onHit) {
            this.owner = owner;
            this.pos = pos;
            this.vel = vel;
            this.gravity = gravity;
            this.radius = radius;
            this.life = life;
            this.fx = fx;
            this.onHit = onHit;
        }

        public Vec3 pos() { return pos; }
        public Vec3 vel() { return vel; }
        public CurseEntity owner() { return owner; }
    }

    /** A task that runs every tick for {@code life} ticks (step gets the tick index), then ends. */
    public static final class Task {
        final CurseEntity owner;
        final ServerLevel level;
        int t, delay;
        final int life;
        final Consumer<Integer> step;
        final boolean survivesOwner;

        Task(CurseEntity owner, int delay, int life, Consumer<Integer> step, boolean survivesOwner) {
            this.owner = owner;
            this.level = (ServerLevel) owner.level();
            this.delay = delay;
            this.life = life;
            this.step = step;
            this.survivesOwner = survivesOwner;
        }
    }

    private static final List<Proj> PROJ = new ArrayList<>();
    private static final List<Task> TASKS = new ArrayList<>();

    /** Launches a projectile; its fx (if any) is moved with it and discarded when it ends. */
    public static Proj shoot(CurseEntity owner, Vec3 from, Vec3 vel, double gravity, double radius, int life, @Nullable SpellFx fx,
                             BiConsumer<Proj, LivingEntity> onHit) {
        Proj p = new Proj(owner, from, vel, gravity, radius, life, fx, onHit);
        if (fx != null) {
            fx.setPos(from);
            fx.setDir(vel);
            fx.setDeltaMovement(vel);
        }
        PROJ.add(p);
        return p;
    }

    /** Runs {@code step} each tick for {@code life} ticks after {@code delay}; stops early if the owner is gone. */
    public static Task every(CurseEntity owner, int delay, int life, Consumer<Integer> step) {
        Task t = new Task(owner, delay, life, step, false);
        TASKS.add(t);
        return t;
    }

    /** Runs once after {@code delay} ticks unless the owner is gone. */
    public static void later(CurseEntity owner, int delay, Runnable r) {
        TASKS.add(new Task(owner, delay, 1, i -> r.run(), false));
    }

    /** Like {@link #later} but runs even if the owner died meanwhile (an eruption already on its way). */
    public static void laterAlways(CurseEntity owner, int delay, Runnable r) {
        TASKS.add(new Task(owner, delay, 1, i -> r.run(), true));
    }

    /** Ends every projectile and task of a curse (death and discard). */
    public static void clear(CurseEntity owner) {
        for (Proj p : PROJ) if (p.owner == owner) end(p);
        TASKS.removeIf(t -> t.owner == owner && !t.survivesOwner);
    }

    private static void end(Proj p) {
        p.done = true;
        if (p.fx != null) p.fx.discard();
    }

    @SubscribeEvent
    static void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e) {
        PROJ.clear();
        TASKS.clear();
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel level)) return;
        if (!PROJ.isEmpty()) {
            Iterator<Proj> it = PROJ.iterator();
            List<Proj> live = new ArrayList<>();
            while (it.hasNext()) {
                Proj p = it.next();
                if (p.owner.level() != level) continue;
                it.remove();
                if (!p.done) live.add(p);
            }
            for (Proj p : live) {
                tickProj(level, p);
                if (!p.done) PROJ.add(p);
            }
        }
        if (!TASKS.isEmpty()) {
            List<Task> run = new ArrayList<>();
            for (Task t : TASKS) if (t.level == level) run.add(t);
            for (Task t : run) {
                if (!t.survivesOwner && (t.owner.isRemoved() || !t.owner.isAlive())) {
                    TASKS.remove(t);
                    continue;
                }
                if (t.delay > 0) {
                    t.delay--;
                    continue;
                }
                try {
                    t.step.accept(t.t);
                } catch (RuntimeException ex) {
                    JjkCraft.LOG.warn("curse task failed: {}", ex.toString());
                    t.t = t.life;
                }
                if (++t.t >= t.life) TASKS.remove(t);
            }
        }
    }

    private static void tickProj(ServerLevel level, Proj p) {
        if (p.owner.isRemoved() || --p.life <= 0) {
            end(p);
            return;
        }
        Vec3 next = p.pos.add(p.vel);
        // entities along the step
        AABB sweep = new AABB(p.pos, next).inflate(p.radius);
        for (LivingEntity le : level.getEntitiesOfClass(LivingEntity.class, sweep, x -> x.isAlive() && !(x instanceof CurseEntity) && !x.isSpectator())) {
            p.onHit.accept(p, le);
            end(p);
            return;
        }
        // blocks: sample the step in a few points
        int n = Math.max(1, (int) Math.ceil(p.vel.length() / 0.4));
        for (int i = 1; i <= n; i++) {
            Vec3 q = p.pos.add(p.vel.scale(i / (double) n));
            var bp = net.minecraft.core.BlockPos.containing(q);
            var st = level.getBlockState(bp);
            if (!st.getCollisionShape(level, bp).isEmpty()) {
                p.pos = q;
                p.onHit.accept(p, null);
                end(p);
                return;
            }
        }
        p.pos = next;
        p.vel = p.vel.add(0, -p.gravity, 0);
        if (p.fx != null) {
            p.fx.setPos(p.pos);
            p.fx.setDeltaMovement(p.vel);
            p.fx.setDir(p.vel);
        }
    }
}
