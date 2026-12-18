package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Nail Volley (executor "projectile"): the left hand tosses three nails up in front of the face, the hammer strikes
 * them on the clip's contact frame, and they fly where the caster looks in a tight, even fan (centre nail a hair
 * high, the outer two {@code spread_deg} either side), arcing slightly under {@code gravity} with the launch pitched
 * so they still meet the crosshair. Nails embed in what they hit and stay as marks (see {@link Nails}).
 */
final class NailVolley implements MoveExecutor {
    private boolean launched;

    @Override
    public void start(Ctx ctx) {
        Props.spawn(ctx, SdFx.PROP_HAMMER | SdFx.PROP_NAILS | SdFx.MOVE_VOLLEY, 3);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (launched) return false;
        if (!ctx.pastContact()) return true;
        launched = true;
        launch(ctx);
        return false;
    }

    private void launch(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = c.getLookAngle();
        float range = ctx.f("range"), speed = ctx.f("speed"), gravity = ctx.params().f("gravity", 0f);
        float spread = ctx.params().f("spread_deg", 5f), gap = ctx.params().f("lateral_gap", 0.2f);
        int count = Math.max(1, ctx.i("count"));
        Vec3 strike = Props.strikePoint(c, look, ctx);
        Vec3 aim = Fx.lookPoint(c, look, range);
        Vec3 right = Props.right(look);
        for (int i = 0; i < count; i++) {
            float k = count == 1 ? 0f : (i / (float) (count - 1)) * 2f - 1f; // -1 .. 1
            Vec3 from = strike.add(right.scale(k * gap));
            Vec3 d = aim.subtract(from);
            double dist = Math.max(1.0, d.length());
            d = Nails.rotY(d.normalize(), k * spread);
            // the centre nail a touch high, the outer two a touch low: an even, readable fan
            d = d.add(0, (k == 0f ? 1f : -0.5f) * Math.toRadians(spread) * 0.25, 0).normalize();
            double t = dist / speed;
            Vec3 vel = d.scale(speed).add(0, gravity * (t + 1) / 2.0, 0);
            Nails.launch(ctx, from, vel, ctx.params().f("nail_size", 1f));
        }
        ctx.fx(SdFx.LAUNCH).at(strike).dir(aim.subtract(strike)).size(1f).life(8).spawn();
        ctx.sound("travel", strike, 0.9f, 1f);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
