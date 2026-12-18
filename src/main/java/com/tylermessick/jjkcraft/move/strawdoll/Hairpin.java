package com.tylermessick.jjkcraft.move.strawdoll;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Hairpin (executor "detonate_marks"): a snap of the fingers, and every nail the caster has embedded within
 * {@code range} bursts. On the clip's contact frame each nail is primed (it flares), then they go off nearest first,
 * one ripple outward from the caster ({@code ripple_bpt} blocks per tick): a spike burst laid along the nail, 6 HP to
 * the body it is in, and the same to anything within {@code blast_radius} of a nail in a wall or the floor.
 * Refused, at no cost, when no nail is in range.
 */
final class Hairpin implements MoveExecutor {
    private boolean fired;

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        double range = new com.tylermessick.jjkcraft.move.Params(move).f("range");
        if (Nails.marks(caster.getUUID(), caster.getEyePosition(), range).isEmpty()) {
            Props.tell(caster, "jjkcraft.straw_doll.no_nails");
            return CastPipeline.Reject.NEEDS;
        }
        return CastPipeline.Reject.NONE;
    }

    @Override
    public void start(Ctx ctx) {
        Props.spawn(ctx, SdFx.PROP_SNAP | SdFx.MOVE_HAIRPIN, 2);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (fired) return false;
        if (!ctx.pastContact()) return true;
        fired = true;
        Vec3 eye = ctx.caster().getEyePosition();
        int prime = ctx.params().i("prime_t", 2);
        float ripple = Math.max(0.5f, ctx.params().f("ripple_bpt", 6f));
        for (Nails.Nail n : Nails.marks(ctx.caster().getUUID(), eye, ctx.f("range"))) {
            Nails.prime(n);
            int delay = prime + (int) Math.floor(n.worldTip().distanceTo(eye) / ripple);
            ctx.schedule(delay, () -> detonate(ctx, n));
        }
        return false;
    }

    private static void detonate(Ctx ctx, Nails.Nail n) {
        if (!n.alive()) return;
        Vec3 tip = n.worldTip(), dir = n.worldDir();
        // the nail is drawn NAIL_LEN * its size long (nail_size), so its middle and head sit that far back from the tip
        float nailLen = SdFx.NAIL_LEN * Math.max(0.1f, n.fx.size());
        Vec3 mid = tip.subtract(dir.scale(nailLen * 0.5));
        float damage = ctx.f("damage");
        double r = ctx.params().f("blast_radius", 2f);
        Entity host = n.host();
        SpellFx nailFx = n.fx;
        Ctx.FxBuilder burst = ctx.fx(SdFx.HAIRPIN).size(ctx.params().f("burst_size", 1f)).len(nailLen).life(12);
        if (n.state() == Nails.State.IN_ENTITY && host != null) {
            burst.follow(host).style(SdFx.NAIL_IN_ENTITY).target(nailFx.target()).dir(Fx.dir(nailFx.aimYaw(), nailFx.aimPitch()));
        } else {
            burst.at(tip).style(SdFx.NAIL_IN_BLOCK).dir(dir);
        }
        burst.spawn();
        List<LivingEntity> hit = new ArrayList<>();
        if (host instanceof LivingEntity le && le.isAlive()) {
            ctx.hit(le, damage);
            hit.add(le);
        }
        for (LivingEntity e : ctx.around(mid, r)) {
            if (hit.contains(e)) continue;
            ctx.hit(e, damage);
            Fx.knock(e, e.getBoundingBox().getCenter().subtract(mid), ctx.params().f("push", 0.35f));
            hit.add(e);
        }
        ctx.sound("impact", mid, 0.9f, 0.95f + ctx.random().nextFloat() * 0.15f);
        Nails.remove(n);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
