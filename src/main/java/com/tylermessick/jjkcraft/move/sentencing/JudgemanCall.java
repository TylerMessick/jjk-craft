package com.tylermessick.jjkcraft.move.sentencing;

import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.sentencing.Judgeman;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Judgeman (executor "decoy"): the caster raises the gavel and strikes it down into the ground in front (antic 10, the
 * summon-with-sign class); on the strike Judgeman rises from a pool of parchment-gold light {@code ahead} blocks in
 * front, facing the caster's foes, for {@code dur_t} ticks, drawing every hostile within 16 blocks (taunt).
 */
final class JudgemanCall implements MoveExecutor {
    private boolean called;

    @Override
    public void start(Ctx ctx) {
        int life = ctx.clip() == null ? 18 : ctx.clip().lengthTicks() + 2;
        ctx.fx(SentencingMoves.FX_PROP).follow(ctx.caster()).style(SentencingMoves.PROP_GAVEL | SentencingMoves.PROP_CALL).size(1).life(life).spawn();
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (called) return false;
        if (!ctx.pastContact()) return true;
        called = true;
        LivingEntity c = ctx.caster();
        Vec3 flat = Fx.flat(c.getLookAngle());
        Vec3 at = Fx.surface(ctx.level(), c.position().add(flat.scale(ctx.params().f("ahead", 2.2f))).add(0, 1.5, 0)).add(0, 0.15, 0);
        Judgeman j = SentencingMoves.JUDGEMAN.get().create(ctx.level());
        if (j == null) return false;
        float yaw = (float) Math.toDegrees(Math.atan2(-flat.x, flat.z));
        j.moveTo(at.x, at.y, at.z, yaw, 0);
        j.setYHeadRot(yaw);
        j.setYBodyRot(yaw);
        int dur = ctx.params().i("dur_t", 200);
        j.decoy(c, dur);
        ctx.level().addFreshEntity(j);
        ctx.own(j);
        ctx.fx(SentencingMoves.FX_JUDGEMAN).at(at).dir(flat).size(1).life(22).spawn();
        ctx.sound("impact", at, 1.1f, 1f);
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
