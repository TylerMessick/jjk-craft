package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.MoveDef;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Runs a technique move's executor for a non-player caster (the M6 disaster bosses cast Disaster Flames and Idle
 * Transfiguration moves with the very executors players use). No CE, cooldown or clip: the boss's own state machine
 * telegraphs the move and calls {@link #cast} at its release; the executor then ticks here until it returns false, the
 * caster dies or {@link #cleanup} is called. Effects the executor owns are cleaned up with the caster (Owned).
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class BossCast {
    private BossCast() {}

    private record Run(Ctx ctx, MoveExecutor exec) {}

    private static final List<Run> RUNS = new ArrayList<>();

    /** Starts {@code moveId} for {@code caster}, aimed along {@code look} at {@code target}. False if the move is unknown. */
    public static boolean cast(LivingEntity caster, String moveId, Vec3 look, @Nullable Entity target) {
        Optional<MoveDef> m = Moves.get(caster.level().registryAccess(), moveId);
        if (m.isEmpty()) {
            JjkCraft.LOG.warn("boss cast: no move {}", moveId);
            return false;
        }
        MoveExecutor exec = Executors.create(m.get().executor(), m.get().id());
        if (exec == null) return false;
        Ctx ctx = new Ctx(caster, m.get(), look, target == null ? -1 : target.getId(), false, caster.getRandom().nextInt());
        ctx.phase = Ctx.Phase.ACTIVE;
        ctx.activeStart = caster.level().getGameTime();
        Run r = new Run(ctx, exec);
        if (!safe(r, () -> exec.start(ctx))) return false;
        RUNS.add(r);
        return true;
    }

    /** True while {@code caster} has a move running. */
    public static boolean running(LivingEntity caster, String moveId) {
        for (Run r : RUNS) if (r.ctx.caster() == caster && r.ctx.move().id().equals(moveId)) return true;
        return false;
    }

    /** Stops every move of {@code caster} and removes what they own. */
    public static void cleanup(LivingEntity caster) {
        stop(caster);
        Owned.clear(caster.getUUID());
    }

    /** Stops every running move of {@code caster}; what they summoned stays. */
    public static void stop(LivingEntity caster) {
        for (Run r : List.copyOf(RUNS)) {
            if (r.ctx.caster() != caster) continue;
            RUNS.remove(r);
            safe(r, () -> r.exec.stop(r.ctx, MoveExecutor.StopReason.CLEANUP));
            r.ctx.phase = Ctx.Phase.DONE;
        }
    }

    @SubscribeEvent
    static void onServerTick(ServerTickEvent.Post e) {
        if (RUNS.isEmpty()) return;
        for (Run r : List.copyOf(RUNS)) {
            LivingEntity c = r.ctx.caster();
            if (c.isRemoved() || !c.isAlive()) {
                RUNS.remove(r);
                safe(r, () -> r.exec.stop(r.ctx, MoveExecutor.StopReason.CLEANUP));
                r.ctx.phase = Ctx.Phase.DONE;
                continue;
            }
            boolean[] more = {false};
            if (!safe(r, () -> more[0] = r.exec.tick(r.ctx)) || !more[0]) {
                RUNS.remove(r);
                r.ctx.phase = Ctx.Phase.DONE;
            }
        }
    }

    private static boolean safe(Run r, Runnable fn) {
        try {
            fn.run();
            return true;
        } catch (Throwable ex) {
            JjkCraft.LOG.error("boss cast of {} by {} failed", r.ctx.move().id(), r.ctx.caster().getName().getString(), ex);
            RUNS.remove(r);
            return false;
        }
    }
}
