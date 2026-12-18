package com.tylermessick.jjkcraft.move.csm;

import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Release (executor "release_summon"): the selected roster curse climbs out of a rift {@code ahead} blocks in front and
 * fights for its master for {@code dur_t} (60 s), then goes home to its slot. Costs {@code ce_per_grade} x its grade
 * (Grade 4 = 1 .. Special = 5), discounted by Control like any move cost; the move file itself costs nothing.
 */
final class ReleaseExec implements MoveExecutor {
    private TechBData.Entry entry;
    private float cost;
    private boolean done;

    static float cost(ServerPlayer p, TechBData.Entry e, Params prm) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        return TechB.discounted(d, prm.f("ce_per_grade", 20f) * TechB.gradeNumber(e.grade));
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        TechBData b = TechB.data(caster);
        entry = b.selectedEntry();
        if (entry == null || entry.out != null) {
            caster.displayClientMessage(Component.translatable(entry == null ? "jjkcraft.csm.roster_empty" : "jjkcraft.csm.already_out"), true);
            return CastPipeline.Reject.NEEDS;
        }
        cost = cost(caster, entry, new Params(move));
        if (caster.getData(ModAttachments.SORCERER).ce < cost) return CastPipeline.Reject.LOW_CE;
        return CastPipeline.Reject.NONE;
    }

    @Override
    public void start(Ctx ctx) {
        ServerPlayer p = ctx.player();
        if (p == null || entry == null) return;
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.ce = Math.max(0, d.ce - cost);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.pastContact()) return true;
        done = true;
        ServerPlayer p = ctx.player();
        if (p == null || entry == null || entry.out != null) return false;
        Vec3 flat = Fx.flat(ctx.look());
        Vec3 spot = Fx.surface(ctx.level(), p.position().add(flat.scale(ctx.f("ahead"))).add(0, 1.5, 0));
        CurseEntity c = Csm.spawn(p, entry, spot, ctx.i("dur_t"), 1f, false);
        if (c == null) return false;
        ctx.fx(SmFx.RELEASE).at(spot).size(c.getBbHeight()).len(c.getBbWidth()).style(entry.grade).life(ctx.i("rise_t") + 12).spawn();
        ctx.fx(SmFx.BOUND).follow(c).size(c.getBbWidth()).len(c.getBbHeight()).life(ctx.i("dur_t")).spawn();
        c.playAction("spawn");
        ctx.sound("impact", spot.add(0, 1, 0), 1f, 0.9f);
        TechBData.Entry en = entry;
        ctx.onCleanup(() -> {
            if (c.isAlive()) c.discard();
            en.out = null;
        });
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
