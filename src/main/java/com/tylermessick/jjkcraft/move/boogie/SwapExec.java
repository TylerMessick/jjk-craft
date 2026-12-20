package com.tylermessick.jjkcraft.move.boogie;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Swap Self and Swap Pair (executor "swap"). The palms meet on the bw_clap clip's contact frame (tick 3) and the swap is
 * instant: {@code targets} "self+crosshair" swaps the caster with the thing under the crosshair, "last_two_tagged" the
 * two things the caster tagged last (by a hit or a look). Each body keeps its own momentum.
 */
final class SwapExec implements MoveExecutor {
    private Entity a, b;
    private boolean done;

    private boolean resolve(ServerPlayer p, Params prm, Vec3 look) {
        double range = prm.f("range", 30f);
        if ("last_two_tagged".equals(prm.s("targets", "self+crosshair"))) {
            List<Entity> two = Boogie.lastTwo(p, range, prm.i("tag_t", 600));
            if (two.size() != 2) return false;
            a = two.get(0);
            b = two.get(1);
            return true;
        }
        Entity t = Boogie.pick(p, look, range, prm.f("pick_inflate", 0.6f));
        if (t == null) return false;
        a = p;
        b = t;
        return true;
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        Params prm = new Params(move);
        if (resolve(caster, prm, caster.getLookAngle())) return CastPipeline.Reject.NONE;
        caster.displayClientMessage(Component.translatable("last_two_tagged".equals(prm.s("targets", ""))
                ? "jjkcraft.boogie_woogie.need_tags" : "jjkcraft.boogie_woogie.no_target"), true);
        return CastPipeline.Reject.NEEDS;
    }

    @Override
    public void start(Ctx ctx) {
        ctx.fx(BwFx.CLAP).follow(ctx.caster()).dir(ctx.look()).life(9).spawn();
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.pastContact()) return true;
        done = true;
        double range = ctx.f("range");
        if (!Boogie.swappable(b, ctx.caster(), range) || (a != ctx.caster() && !Boogie.swappable(a, ctx.caster(), range))) return false;
        swapWithFx(ctx, a, b);
        return false;
    }

    /** Swaps a and b with the swap shapes at both ends and the impact sound at each. */
    static void swapWithFx(Ctx ctx, Entity a, Entity b) {
        Vec3 pa = a.position(), pb = b.position();
        ctx.fx(BwFx.SWAP).at(pa).target(pb).size(a.getBbHeight()).len(a.getBbWidth()).life(12).spawn();
        ctx.fx(BwFx.SWAP).at(pb).target(pa).size(b.getBbHeight()).len(b.getBbWidth()).style(1).life(12).spawn();
        Boogie.swap(a, b);
        ctx.sound("impact", pa.add(0, 1, 0), 0.9f, 1.05f);
        ctx.sound("impact", pb.add(0, 1, 0), 0.9f, 0.95f);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        List<Entity> out = new ArrayList<>();
        if (b != null) out.add(b);
        return out;
    }
}
