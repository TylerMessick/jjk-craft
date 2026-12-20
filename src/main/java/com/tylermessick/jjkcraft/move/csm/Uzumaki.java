package com.tylermessick.jjkcraft.move.csm;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Maximum: Uzumaki (executor "spiral_blast", cutscene): every curse at home in the roster pours out of the raised palm
 * into one vortex over {@code gather_t}, then the vortex is driven straight out to {@code range} (stopping at terrain),
 * {@code radius} wide. Damage = {@code damage_per_grade} x the sum of the consumed curses' grades (Grade 4 = 1 ..
 * Special = 5). The roster is spent (curses out fighting are not). The gather is drawn from cast start, ahead of the
 * cinematic's impact mark, so it plays with and without the cinematic.
 */
final class Uzumaki implements MoveExecutor {
    private boolean fired;
    private float damage;

    static List<TechBData.Entry> home(TechBData b) {
        List<TechBData.Entry> out = new ArrayList<>();
        for (TechBData.Entry e : b.roster) if (e.out == null) out.add(e);
        return out;
    }

    /** Up to 8 curses' grade tiers packed 3 bits each (for the gather's colours). */
    static int pack(List<TechBData.Entry> list) {
        int s = 0;
        for (int i = 0; i < Math.min(8, list.size()); i++) s |= (com.tylermessick.jjkcraft.entity.curse.CurseGrades.tier(list.get(i).grade) & 7) << (3 * i);
        return s;
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        List<TechBData.Entry> home = home(TechB.data(caster));
        if (home.isEmpty()) {
            caster.displayClientMessage(Component.translatable("jjkcraft.csm.roster_empty"), true);
            return CastPipeline.Reject.NEEDS;
        }
        Params p = new Params(move);
        ServerLevel l = caster.serverLevel();
        SpellFx fx = SpellFx.create(l, SmFx.GATHER, Csm.TECHNIQUE, caster.position());
        fx.setOwner(caster);
        fx.setFollow(caster);
        fx.setDir(caster.getLookAngle());
        fx.setLen(home.size());
        fx.setStyle(pack(home));
        fx.setLife(p.i("gather_t", 32) + 6);
        l.addFreshEntity(fx);
        Owned.add(caster.getUUID(), fx);
        return CastPipeline.Reject.NONE;
    }

    @Override
    public void start(Ctx ctx) {
        ServerPlayer p = ctx.player();
        if (p == null) return;
        TechBData b = TechB.data(p);
        int sum = 0;
        List<TechBData.Entry> home = home(b);
        for (TechBData.Entry e : home) sum += TechB.gradeNumber(e.grade);
        b.roster.removeAll(home);
        b.selected = 0;
        damage = ctx.f("damage_per_grade") * sum;
        TechB.sync(p, true);
    }

    static Vec3 palm(LivingEntity c, Vec3 look) {
        return c.getEyePosition().add(look.scale(0.9)).add(0, -0.25, 0);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (fired) return false;
        if (!ctx.inCinematic() && ctx.castTicks() < ctx.i("gather_t")) return true;
        fired = true;
        LivingEntity c = ctx.caster();
        Vec3 look = c.getLookAngle();
        Vec3 from = palm(c, look);
        float range = ctx.f("range"), r = ctx.f("radius");
        Vec3 end = Fx.rayEnd(c, look, range);
        float len = (float) end.distanceTo(from);
        ctx.fx(SmFx.BLAST).at(from).dir(look).len(len).size(r).life(ctx.i("blast_t") + 16).spawn();
        for (LivingEntity t : Fx.line(ctx.level(), from, end, r, c)) {
            if (Csm.friends(c, t)) continue;
            ctx.hit(t, damage);
            Fx.knock(t, look.add(0, 0.25, 0), 1.2);
        }
        ctx.sound("impact", from, 1.8f, 0.85f);
        ctx.sound("travel", from.add(look.scale(len * 0.5)), 1.4f, 0.9f);
        return false;
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 from = palm(c, ctx.look());
        return new ArrayList<>(Fx.line(ctx.level(), from, Fx.rayEnd(c, ctx.look(), ctx.f("range")), ctx.f("radius"), c));
    }
}
