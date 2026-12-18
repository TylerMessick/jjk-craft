package com.tylermessick.jjkcraft.move.tenshadows;

import com.tylermessick.jjkcraft.entity.tenshadows.MaxElephant;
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
 * "flood_wave" (Max Elephant): a wide pool opens in front of the caster, the elephant rises out of it facing the
 * caster's flat look, stamps, and floods the ground ahead (the elephant runs the wave; see {@link MaxElephant}).
 */
public final class FloodWaveExec implements MoveExecutor {
    @Override
    public void start(Ctx ctx) {
        long now = ctx.level().getGameTime();
        if (ctx.caster() instanceof Player p) {
            ShadowData sd = TenShadowsMoves.data(p);
            if (sd.destroyed("max_elephant", now)) {
                Shadows.refuse(ctx, "jjkcraft.ten_shadows.gone", Component.translatable("entity.jjkcraft.max_elephant"),
                        Shadows.remaining(sd.until("max_elephant"), now));
                return;
            }
        }
        for (MaxElephant m : Shadows.live(ctx, MaxElephant.class)) m.dispel();
        Vec3 dir = Shadows.fwd(ctx);
        Vec3 from = Shadows.feet(ctx);
        Vec3 at = Shadows.spot(ctx, 3.0, 0, 2.0f);
        ctx.schedule(SummonExec.POOL_T, () -> Shadows.pool(ctx, at, 2.8f, 44, from, dir));
        ctx.schedule(SummonExec.RISE_T, () -> {
            MaxElephant m = Shadows.spawn(ctx, TsEntities.MAX_ELEPHANT.get(), at, Shadows.yaw(dir), -1, ctx.params().f("hp", 120),
                    x -> x.configure(dir, ctx.f("damage"), ctx.f("width"), ctx.f("range"), ctx.f("knockback"), ctx.params().i("travel_t", 22)));
            Shadows.emerge(ctx, m, 18);
        });
    }

    @Override
    public boolean tick(Ctx ctx) {
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        Vec3 start = ctx.caster().position().add(Shadows.fwd(ctx).scale(5.4));
        List<LivingEntity> l = Fx.alongGround(ctx.level(), start, Shadows.fwd(ctx), ctx.f("range"), ctx.f("width"), ctx.caster());
        return List.copyOf(l);
    }
}
