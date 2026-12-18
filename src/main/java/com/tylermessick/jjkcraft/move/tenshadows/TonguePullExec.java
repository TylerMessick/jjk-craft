package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.entity.tenshadows.Toad;
import com.tylermessick.jjkcraft.entity.tenshadows.TsEntities;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * "tongue_pull" (Toad): the toad rises at the caster's right hand, already turned to the looked-at target, and
 * lashes its tongue. Standing: the target is reeled in to just in front of the caster and held bound for bind_t.
 * Sneaking: the target is bound where it stands for bind_t. No target in range: the lash misses and snaps back.
 */
public final class TonguePullExec implements MoveExecutor {
    @Override
    public void start(Ctx ctx) {
        long now = ctx.level().getGameTime();
        if (ctx.caster() instanceof Player p) {
            ShadowData sd = TenShadowsMoves.data(p);
            if (sd.destroyed("toad", now)) {
                Shadows.refuse(ctx, "jjkcraft.ten_shadows.gone", Component.translatable("entity.jjkcraft.toad"), Shadows.remaining(sd.until("toad"), now));
                return;
            }
        }
        for (Toad t : Shadows.live(ctx, Toad.class)) t.dispel();
        float range = ctx.f("range");
        LivingEntity target = SummonExec.target(ctx, range);
        Vec3 whiff = Fx.lookPoint(ctx.caster(), ctx.look(), range);
        boolean pull = !ctx.caster().isShiftKeyDown();
        Vec3 from = Shadows.feet(ctx);
        Vec3 at = Shadows.spot(ctx, 1.0, 1.5, 2.0f);
        Vec3 aim = (target != null ? target.position() : whiff).subtract(at);
        Vec3 hold = Shadows.spot(ctx, 2.2, 0, 0.6f);
        ctx.schedule(1, () -> Shadows.pool(ctx, at, 1.8f, 30, from, aim));
        ctx.schedule(4, () -> {
            Toad t = Shadows.spawn(ctx, TsEntities.TOAD.get(), at, Shadows.yaw(Fx.flat(aim)), -1, ctx.params().f("hp", 24),
                    x -> x.configure(target, whiff, pull, ctx.i("bind_t"), ctx.f("pull_strength"), hold));
            Shadows.emerge(ctx, t, 13);
        });
    }

    @Override
    public boolean tick(Ctx ctx) {
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity t = SummonExec.target(ctx, ctx.f("range"));
        return t == null ? List.of() : List.of(t);
    }
}
