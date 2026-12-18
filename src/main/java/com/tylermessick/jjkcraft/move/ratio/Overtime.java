package com.tylermessick.jjkcraft.move.ratio;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.techb.TechB;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Overtime (executor "buff_window", toggle): only after hours, 18:00 to 06:00 in-game (day time 12000 to 24000 in
 * Minecraft's clock, where 0 is 06:00). The tie comes off and Output rises by {@code output} (x1.5) for every hit the
 * caster deals, melee and technique alike (applied in {@link RatioMarks#onDamage}). Ends on a second press or at
 * 06:00.
 */
final class Overtime implements MoveExecutor {
    private SpellFx aura;

    static boolean afterHours(Level l, Params p) {
        long t = Math.floorMod(l.getDayTime(), 24000L);
        int from = p.i("from_time", 12000), to = p.i("to_time", 24000);
        return from <= to ? t >= from && t < to : t >= from || t < to;
    }

    static float output(ServerPlayer p) {
        return Moves.get(p.registryAccess(), "overtime").map(m -> new Params(m).f("output", 1.5f)).orElse(1.5f);
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        if (afterHours(caster.level(), new Params(move))) return CastPipeline.Reject.NONE;
        caster.displayClientMessage(Component.translatable("jjkcraft.ratio.not_overtime"), true);
        return CastPipeline.Reject.NEEDS;
    }

    @Override
    public void start(Ctx ctx) {
        ctx.fx(RaFx.OVERTIME_ON).follow(ctx.caster()).dir(ctx.look()).life(24).spawn();
        aura = ctx.fx(RaFx.OVERTIME).follow(ctx.caster()).life(0).spawn();
        if (ctx.player() != null) {
            TechB.OVERTIME.put(ctx.player().getUUID(), true);
            TechB.sync(ctx.player(), true);
        }
        ctx.sound("impact", ctx.caster().position().add(0, 1.4, 0), 0.8f, 1f);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (afterHours(ctx.level(), ctx.params())) return true;
        if (ctx.player() != null) ctx.player().displayClientMessage(Component.translatable("jjkcraft.ratio.overtime_over"), true);
        end(ctx);
        return false;
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        end(ctx);
    }

    private void end(Ctx ctx) {
        if (aura != null) aura.discard();
        aura = null;
        if (ctx.player() != null) {
            TechB.OVERTIME.remove(ctx.player().getUUID());
            TechB.sync(ctx.player(), true);
        }
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
