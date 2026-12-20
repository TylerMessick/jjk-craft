package com.tylermessick.jjkcraft.move.flames;

import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Volcano (executor "eruption"). The caster slams a palm down; at the look point on the ground (up to {@code range})
 * the earth cracks open in glowing seams for {@code telegraph_t} ticks (df_mark, the dodge window), then erupts: a
 * column of magma and dark smoke (df_eruption), {@code damage} to every body within {@code radius} and a launch of about
 * {@code launch} blocks, and a pool of lava (df_lava, {@code lava_r}) that burns whoever stands in it for {@code lava_t}
 * ticks ({@code lava_dps}, set ablaze). No lava blocks are placed: the pool is the technique's own.
 */
final class Volcano implements MoveExecutor {
    private Vec3 at;
    private boolean marked, erupted;
    private int markTick;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (!marked) {
            if (!ctx.pastContact()) return true;
            marked = true;
            markTick = ctx.activeTicks();
            LivingEntity c = ctx.caster();
            Vec3 look = SpellKit.look(ctx);
            at = SpellKit.ground(ctx.level(), Fx.lookPoint(c, look, ctx.f("range")));
            ctx.fx(DfFx.MARK).at(at).size(ctx.f("radius")).len(ctx.i("telegraph_t")).life(ctx.i("telegraph_t") + 6).spawn();
            ctx.sound("travel", at, 1f, 1f);
            return true;
        }
        if (!erupted && ctx.activeTicks() - markTick >= ctx.i("telegraph_t")) {
            erupted = true;
            erupt(ctx);
            return false;
        }
        return !erupted;
    }

    private void erupt(Ctx ctx) {
        float r = ctx.f("radius");
        double up = SpellKit.launchSpeed(ctx.f("launch"));
        for (LivingEntity t : ctx.around(at.add(0, 1, 0), r + 0.5)) {
            if (Math.abs(t.getY() - at.y) > 3) continue;
            ctx.hit(t, ctx.f("damage"));
            t.igniteForTicks(ctx.i("burn_t"));
            Vec3 away = t.position().subtract(at).multiply(1, 0, 1);
            Vec3 push = away.lengthSqr() > 1e-4 ? away.normalize().scale(0.15) : Vec3.ZERO;
            SpellKit.shove(t, new Vec3(push.x, up, push.z));
        }
        ctx.fx(DfFx.ERUPTION).at(at).size(r).life(34).spawn();
        int lavaT = ctx.i("lava_t");
        float lr = ctx.f("lava_r");
        ctx.fx(DfFx.LAVA).at(at).size(lr).life(lavaT + 10).spawn();
        ctx.sound("impact", at, 1.4f, 0.9f);
        float per = ctx.f("lava_dps") / 2f;
        int burn = ctx.i("burn_t");
        Vec3 pool = at;
        ctx.repeat(10, lavaT / 10, i -> {
            for (LivingEntity t : Fx.around(ctx.level(), pool, lr, ctx.caster())) {
                if (t.getY() - pool.y > 1.2 || pool.y - t.getY() > 1.5) continue;
                ctx.hit(t, per);
                t.igniteForTicks(burn);
            }
        });
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return new ArrayList<>();
    }
}
