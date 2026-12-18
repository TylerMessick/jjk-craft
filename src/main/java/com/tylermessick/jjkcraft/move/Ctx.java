package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.anim.JjkAnimations;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Everything an executor gets about one cast: who, which move (and its params), where they looked, how long they
 * charged or held, the seed every client got in S2C_CastStart, and helpers that tie effects to the caster so they are
 * cleaned up with it ({@link #fx}, {@link #own}, {@link #schedule}, {@link #onCleanup}).
 */
public final class Ctx {
    public enum Phase { CHARGING, ACTIVE, RECOVERY, DONE }

    private final LivingEntity caster;
    private final ServerLevel level;
    private final MoveDef move;
    private final Params params;
    private final int seed;
    private final Vec3 look;
    private final int targetId;
    private final boolean hold;
    private final long castTick;
    private final RandomSource random;

    Phase phase = Phase.CHARGING;
    int chargeTicks;
    long activeStart = -1;
    boolean released;
    boolean inCinematic;
    float spent;

    public Ctx(LivingEntity caster, MoveDef move, Vec3 look, int targetId, boolean hold, int seed) {
        this.caster = caster;
        this.level = (ServerLevel) caster.level();
        this.move = move;
        this.params = new Params(move);
        this.look = look.lengthSqr() < 1e-6 ? caster.getLookAngle() : look.normalize();
        this.targetId = targetId;
        this.hold = hold;
        this.seed = seed;
        this.castTick = level.getGameTime();
        this.random = RandomSource.create(seed);
    }

    // ---------------------------------------------------------------- who and what

    public LivingEntity caster() { return caster; }

    /** The caster as a server player, or null for a non-player caster (bosses later reuse executors). */
    @Nullable
    public ServerPlayer player() { return caster instanceof ServerPlayer sp ? sp : null; }

    @Nullable
    public SorcererData data() { return caster instanceof Player p ? p.getData(ModAttachments.SORCERER) : null; }

    public ServerLevel level() { return level; }
    public MoveDef move() { return move; }
    public Params params() { return params; }
    /** Shorthand for params().f(key). */
    public float f(String key) { return params.f(key); }
    public int i(String key) { return params.i(key); }
    public boolean b(String key) { return params.b(key); }
    public String s(String key) { return params.s(key); }

    /** The technique id that owns the move ("limitless"): the SpellFx palette. */
    public String technique() { return move.technique(); }

    /** Shared seed: the clients got the same value in S2C_CastStart, so client VFX can match server randomness. */
    public int seed() { return seed; }
    /** A random source seeded with {@link #seed()}. */
    public RandomSource random() { return random; }

    /** The look direction the client sent with the request (unit vector). */
    public Vec3 look() { return look; }
    public Vec3 eye() { return caster.getEyePosition(); }

    /** The entity the client had under its crosshair (validated on the server), or null. */
    @Nullable
    public Entity target() {
        if (targetId < 0) return null;
        Entity e = level.getEntity(targetId);
        return e != null && e.isAlive() && e.distanceToSqr(caster) < 96 * 96 ? e : null;
    }

    /** True for the hold variant of a tap|hold move (or any hold-input move). */
    public boolean hold() { return hold; }
    public boolean isToggle() { return move.isToggle(); }
    /** True once the slot key was released (charge and hold moves). */
    public boolean released() { return released; }

    public Phase phase() { return phase; }
    /** Ticks spent charging before ACTIVE (0 for tap moves). */
    public int chargeTicks() { return chargeTicks; }
    /** Ticks since ACTIVE began (0 on the tick start runs). */
    public int activeTicks() { return activeStart < 0 ? 0 : (int) (level.getGameTime() - activeStart); }
    /** Ticks since the cast request was accepted. */
    public int castTicks() { return (int) (level.getGameTime() - castTick); }
    public long castTick() { return castTick; }
    /** True while the move's cinematic holds participants; Hit lets this cast's damage through the lock. */
    public boolean inCinematic() { return inCinematic; }
    /** CE this cast spent (refunds use it). */
    public float spent() { return spent; }

    /** Grade Output of the caster (1 for non-players). Hit.strike already applies it; use for non-damage scaling. */
    public float output() {
        SorcererData d = data();
        return d != null && d.origin.hasCe() ? GameData.grade(d.gradeIndex).output() : 1f;
    }

    // ---------------------------------------------------------------- animation timing

    /** The cast clip (hold clip for hold variants), or null if the move names none. */
    @Nullable
    public JjkAnimations.Clip clip() { return Moves.clip(move, hold); }

    /** Contact tick of the cast clip counted from the cast start (0 if no clip). */
    public int contactTick() {
        JjkAnimations.Clip c = clip();
        return c == null ? 0 : c.contact();
    }

    /** True on the tick the cast animation reaches its contact frame (hits should land here). */
    public boolean atContact() { return castTicks() == contactTick(); }

    /** True once the contact frame has been reached. */
    public boolean pastContact() { return castTicks() >= contactTick(); }

    // ---------------------------------------------------------------- effects tied to the caster

    /** Hit.strike for this cast. */
    public float hit(Entity target, float damage, String... tags) {
        return Hit.strike(this, target, damage, tags);
    }

    /** Plays one of the move's sound layers ("cast", "travel", "impact", "voice") at {@code pos}. */
    public void sound(String layer, Vec3 pos) {
        sound(layer, pos, 1f, 1f);
    }

    public void sound(String layer, Vec3 pos, float volume, float pitch) {
        String id = switch (layer) {
            case "cast" -> move.sounds().cast();
            case "travel" -> move.sounds().travel();
            case "impact" -> move.sounds().impact();
            case "voice" -> move.sounds().voice();
            default -> layer; // a full sound id
        };
        Moves.play(level, pos, id, volume, pitch);
    }

    public void sound(String layer) {
        sound(layer, caster.position().add(0, caster.getBbHeight() * 0.6, 0));
    }

    /** Registers an entity as this caster's, so technique change, death and logout discard it. */
    public <E extends Entity> E own(E e) {
        return Owned.add(caster.getUUID(), e);
    }

    /** Runs {@code r} when the caster's technique state is cleaned up (technique change, death, logout). */
    public void onCleanup(Runnable r) {
        Owned.onCleanup(caster.getUUID(), r);
    }

    /** Scheduler.schedule owned by the caster (cancelled on cleanup). */
    public Scheduler.Task schedule(int delay, Runnable fn) {
        return Scheduler.schedule(caster.getUUID(), delay, fn);
    }

    /** Scheduler.repeat owned by the caster (cancelled on cleanup). */
    public Scheduler.Task repeat(int every, int times, IntConsumer fn) {
        return Scheduler.repeat(caster.getUUID(), every, times, fn);
    }

    /** Starts a SpellFx shape of {@code kind} in this move's technique palette, owned by the caster. */
    public FxBuilder fx(String kind) {
        return new FxBuilder(SpellFx.create(level, kind, move.technique(), caster.position()));
    }

    /** Living entities the move should consider, excluding the caster. */
    public List<LivingEntity> around(Vec3 pos, double r) {
        return Fx.around(level, pos, r, caster);
    }

    public final class FxBuilder {
        private final SpellFx fx;

        FxBuilder(SpellFx fx) {
            this.fx = fx;
            fx.setOwner(caster);
        }

        public FxBuilder at(Vec3 p) { fx.setPos(p); return this; }
        public FxBuilder size(float v) { fx.setSize(v); return this; }
        public FxBuilder len(float v) { fx.setLen(v); return this; }
        /** Lifetime in ticks; 0 = until discarded (by the executor or cleanup). */
        public FxBuilder life(int v) { fx.setLife(v); return this; }
        public FxBuilder style(int v) { fx.setStyle(v); return this; }
        /** Blocks per tick along dir(). */
        public FxBuilder speed(float v) { fx.setSpeed(v); return this; }
        public FxBuilder follow(Entity e) { fx.setFollow(e); fx.setPos(e.position()); return this; }
        public FxBuilder dir(Vec3 d) { fx.setDir(d); return this; }
        public FxBuilder target(Vec3 t) { fx.setTarget(t); return this; }

        /** Adds it to the level, owned by the caster. */
        public SpellFx spawn() {
            if (fx.speed() > 0) fx.setDeltaMovement(fx.aimDir().scale(fx.speed()));
            level.addFreshEntity(fx);
            return own(fx);
        }
    }
}
