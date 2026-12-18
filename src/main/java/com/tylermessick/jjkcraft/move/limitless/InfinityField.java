package com.tylermessick.jjkcraft.move.limitless;

import com.tylermessick.jjkcraft.core.Tracked;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;

/**
 * infinity_field (Infinity, Z toggle). Switches the caster's {@link InfinitySystem} holder on for as long as the toggle
 * runs; the system does the stopping. On switch-on a faint grid of folded space sweeps once over the shell and is gone.
 * Params: stop_radius, bypass, melee_gap, slow_share, slow_zone, hang_t.
 */
final class InfinityField implements MoveExecutor {
    @Override
    public void start(Ctx ctx) {
        LivingEntity c = ctx.caster();
        InfinitySystem.enable(c, ctx.params().f("stop_radius", 1f), ctx.params().f("melee_gap", 0.55f),
                ctx.params().f("slow_share", 0.3f), ctx.params().f("slow_zone", 3f), ctx.params().i("hang_t", 100),
                ctx.params().list("bypass"));
        ctx.onCleanup(() -> InfinitySystem.disable(c));
        if (c instanceof ServerPlayer sp) Tracked.mark(sp);
        ctx.fx("infinity_on").follow(c).size(ctx.params().f("stop_radius", 1f)).life(18).dir(ctx.look()).spawn();
    }

    @Override
    public boolean tick(Ctx ctx) {
        LivingEntity c = ctx.caster();
        if (!c.isAlive()) return false;
        if (!InfinitySystem.active(c)) return false;
        if (ctx.activeTicks() > 0 && ctx.activeTicks() % 40 == 0) ctx.sound("travel", c.position().add(0, 1, 0), 0.25f, 1f);
        return true;
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        LivingEntity c = ctx.caster();
        InfinitySystem.disable(c);
        if (c instanceof ServerPlayer sp) Tracked.mark(sp);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
