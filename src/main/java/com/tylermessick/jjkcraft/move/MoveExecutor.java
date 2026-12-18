package com.tylermessick.jjkcraft.move;

import net.minecraft.world.entity.Entity;

import java.util.List;

/**
 * One move's server behaviour (Build spec section 7). The cast pipeline makes a fresh instance per cast through the
 * factory registered in {@link Executors}, so an executor may keep per-cast state in fields.
 *
 * <p>Lifecycle: {@link #start} once when the cast goes ACTIVE (after any charge), then {@link #tick} every server tick
 * until it returns false. Returning false frees the caster (RECOVERY, then IDLE); effects that outlive that (summons,
 * fields, marks) live on as entities or {@link Scheduler} tasks registered through the {@link Ctx}, so they are cleaned
 * up with the caster. Toggle moves (input "toggle") tick until toggled off, out of CE, or until tick returns false.
 */
public interface MoveExecutor {
    void start(Ctx ctx);

    /** One server tick of the ACTIVE phase; ctx.activeTicks() is 0 on the first call after start. Return false when done. */
    boolean tick(Ctx ctx);

    /** Who the move will hit if cast now: used as the Cinematic Lock participants. */
    List<Entity> previewTargets(Ctx ctx);

    /**
     * Called once when the cast ends early or a toggle switches off: interrupted while charging, toggled off, out of CE,
     * technique change, death, logout. Not called after a normal finish (tick returned false). Undo state flags here.
     */
    default void stop(Ctx ctx, StopReason reason) {}

    /**
     * A move's own requirement, checked after VALIDATE and before anything is spent (Resonance needs a Remnant, Hairpin
     * a nail to detonate). Anything but NONE refuses the cast like a VALIDATE failure. Runs on this cast's instance.
     */
    default CastPipeline.Reject precheck(net.minecraft.server.level.ServerPlayer caster, com.tylermessick.jjkcraft.data.MoveDef move) {
        return CastPipeline.Reject.NONE;
    }

    /** The CHARGING phase, every tick before ACTIVE (charge and hold inputs only). For charge-up VFX. */
    default void chargeTick(Ctx ctx) {}

    enum StopReason { INTERRUPTED, TOGGLED_OFF, OUT_OF_CE, CLEANUP }
}
