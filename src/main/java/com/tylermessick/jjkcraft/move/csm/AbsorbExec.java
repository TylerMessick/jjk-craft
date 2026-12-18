package com.tylermessick.jjkcraft.move.csm;

import com.tylermessick.jjkcraft.combat.Freeze;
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
import com.tylermessick.jjkcraft.world.Exorcism;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Absorb (executor "absorb_curse"): any curse of the caster's grade or lower, under {@code hp_below} of its health and
 * within {@code range}, is wrung down into a ball, drawn into the open palm and swallowed into the Curse Roster
 * (8 slots, Special grade takes two). It counts as exorcised (XP and Negative Energy as a kill) but leaves no body or drops.
 * Timeline: palm out (sm_absorb clip, contact 6), the curse is pulled in over {@code pull_t}, then swallowed.
 */
final class AbsorbExec implements MoveExecutor {
    private CurseEntity curse;
    private int phase;
    private long pullEnd;

    /** Why the curse in sight cannot be absorbed (a lang key), or null if it can. */
    @Nullable
    static String refuse(ServerPlayer p, CurseEntity c, Params prm) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        if (c.grade() > d.gradeIndex) return "jjkcraft.csm.too_strong";
        if (c.getHealth() > c.getMaxHealth() * prm.f("hp_below", 0.2f)) return "jjkcraft.csm.not_weak";
        TechBData b = TechB.data(p);
        if (b.usedSlots() + (c.grade() >= 5 ? 2 : 1) > prm.i("roster", TechBData.ROSTER_SLOTS)) return "jjkcraft.csm.roster_full";
        return null;
    }

    @Nullable
    static CurseEntity pick(LivingEntity c, Vec3 look, Params prm) {
        float range = prm.f("range", 6f);
        LivingEntity t = Fx.lookTarget(c, look, range);
        if (t instanceof CurseEntity ce && !ce.isDeadOrDying()) return ce;
        for (LivingEntity x : Fx.cone(c.level(), c.getEyePosition(), look, prm.f("cone_deg", 30f), range, c))
            if (x instanceof CurseEntity ce && !ce.isDeadOrDying()) return ce;
        return null;
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        Params prm = new Params(move);
        curse = pick(caster, caster.getLookAngle(), prm);
        String why = curse == null ? "jjkcraft.csm.no_curse" : refuse(caster, curse, prm);
        if (why == null) return CastPipeline.Reject.NONE;
        caster.displayClientMessage(Component.translatable(why), true);
        return CastPipeline.Reject.NEEDS;
    }

    @Override
    public void start(Ctx ctx) {
        if (curse == null) return;
        long now = ctx.level().getGameTime();
        Freeze.hold(curse, now + 40, Freeze.Kind.STAGGER);
        curse.setInvulnerable(true);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (curse == null || ctx.player() == null) return false;
        long now = ctx.level().getGameTime();
        if (phase == 0) {
            if (!ctx.pastContact()) return true;
            if (!curse.isAlive()) return false;
            phase = 1;
            int pull = ctx.i("pull_t");
            pullEnd = now + pull;
            Vec3 hand = palm(ctx.caster());
            ctx.fx(SmFx.ABSORB).at(curse.position()).target(hand).size(curse.getBbHeight()).len(curse.getBbWidth())
                    .style(curse.grade()).life(pull + 2).spawn();
            curse.setInvisible(true);
            curse.setNoGravity(true);
            ctx.sound("travel", curse.position().add(0, 1, 0), 1f, 0.8f);
            return true;
        }
        if (phase == 1) {
            if (now < pullEnd) return true;
            phase = 2;
            ServerPlayer p = ctx.player();
            TechBData b = TechB.data(p);
            b.roster.add(new TechBData.Entry(curse.curseId(), curse.grade()));
            b.selected = b.roster.size() - 1;
            Exorcism.onExorcised(curse, p.damageSources().playerAttack(p));
            Freeze.release(curse);
            curse.discard();
            ctx.fx(SmFx.ORB).follow(ctx.caster()).style(curse.grade()).life(ctx.i("swallow_t") + 6).spawn();
            ctx.sound("impact", palm(ctx.caster()), 1f, 1f);
            p.displayClientMessage(Component.translatable("jjkcraft.csm.absorbed",
                    Component.translatable("entity.jjkcraft." + curse.curseId()), b.roster.size()), true);
            TechB.sync(p, true);
            return false;
        }
        return false;
    }

    static Vec3 palm(LivingEntity c) {
        Vec3 f = Fx.flat(c.getLookAngle());
        return c.position().add(0, 1.25, 0).add(f.scale(0.55)).add(new Vec3(-f.z, 0, f.x).scale(-0.2));
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (curse != null && curse.isAlive() && phase < 2) {
            curse.setInvisible(false);
            curse.setInvulnerable(false);
            curse.setNoGravity(false);
            Freeze.release(curse);
        }
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return curse == null ? List.of() : List.of(curse);
    }
}
