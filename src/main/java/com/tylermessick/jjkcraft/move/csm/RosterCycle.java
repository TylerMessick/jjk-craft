package com.tylermessick.jjkcraft.move.csm;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.List;

/** Roster swap (executor "roster_cycle"): select the next stored curse; its ball turns over in the palm. */
final class RosterCycle implements MoveExecutor {
    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        if (!TechB.data(caster).roster.isEmpty()) return CastPipeline.Reject.NONE;
        caster.displayClientMessage(Component.translatable("jjkcraft.csm.roster_empty"), true);
        return CastPipeline.Reject.NEEDS;
    }

    @Override
    public void start(Ctx ctx) {
        ServerPlayer p = ctx.player();
        if (p == null) return;
        TechBData b = TechB.data(p);
        if (b.roster.isEmpty()) return;
        b.selected = Math.floorMod(b.selected + 1, b.roster.size());
        TechBData.Entry e = b.roster.get(b.selected);
        ctx.fx(SmFx.CYCLE).follow(p).style(e.grade).life(14).spawn();
        p.displayClientMessage(Component.translatable("jjkcraft.csm.selected", Component.translatable("entity.jjkcraft." + e.curse),
                b.selected + 1, b.roster.size()), true);
        TechB.sync(p, true);
    }

    @Override
    public boolean tick(Ctx ctx) {
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
