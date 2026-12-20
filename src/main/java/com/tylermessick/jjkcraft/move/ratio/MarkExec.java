package com.tylermessick.jjkcraft.move.ratio;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 7:3 Mark (executor "mark"): the left hand frames the target (ra_mark clip, contact 4) and a ruler of ten divisions
 * is laid down its body with the line at seven tenths. The target is the body under the crosshair within {@code range},
 * else the nearest in a {@code cone_deg} cone. The mark lasts {@code mark_t}; recasting moves it.
 */
final class MarkExec implements MoveExecutor {
    private boolean done;

    @Nullable
    static LivingEntity pick(LivingEntity c, Vec3 look, Params p) {
        float range = p.f("range", 16f);
        LivingEntity t = Fx.lookTarget(c, look, range);
        if (t != null) return t;
        List<LivingEntity> cone = Fx.cone(c.level(), c.getEyePosition(), look, p.f("cone_deg", 10f), range, c);
        return cone.isEmpty() ? null : cone.get(0);
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        if (pick(caster, caster.getLookAngle(), new Params(move)) != null) return CastPipeline.Reject.NONE;
        caster.displayClientMessage(Component.translatable("jjkcraft.ratio.no_target"), true);
        return CastPipeline.Reject.NEEDS;
    }

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.pastContact()) return true;
        done = true;
        LivingEntity t = pick(ctx.caster(), ctx.caster().getLookAngle(), ctx.params());
        if (t == null) t = pick(ctx.caster(), ctx.look(), ctx.params());
        if (t == null || ctx.player() == null) return false;
        Params p = ctx.params();
        int life = p.i("mark_t", 300);
        float line = p.f("line", 0.7f);
        SpellFx fx = ctx.fx(RaFx.MARK).follow(t).size(t.getBbWidth()).len(t.getBbHeight()).style(Math.round(line * 1000)).life(life).spawn();
        RatioMarks.mark(ctx.player(), t, life, line, p.f("tolerance", 0.11f), p.f("tolerance_min", 0.22f), p.f("crit_mult", 2f), fx.getId());
        ctx.sound("impact", t.position().add(0, t.getBbHeight() * line, 0), 0.7f, 1.4f);
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity t = pick(ctx.caster(), ctx.look(), ctx.params());
        return t == null ? List.of() : List.of(t);
    }
}
