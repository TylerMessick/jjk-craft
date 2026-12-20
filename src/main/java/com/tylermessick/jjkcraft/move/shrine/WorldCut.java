package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * World-Cutting Slash (executor "world_cut"): a cut of space itself. A hand sign and the chant (the cinematic), then on
 * {@code impact_t} one plane along the look, {@code half_width} blocks to either side of a diagonal cut line, out to
 * {@code range}: everything it crosses takes {@code damage} (ignores Infinity, armor and barriers), and every block it
 * passes through up to {@code cut_hardness} is severed, leaving a clean one-block slice through the world. Against a
 * player hit by a player it cannot take them below 1 HP from above {@code pvp_floor_share} of their max HP in one hit
 * (section 9), on top of the Shrine PvP multiplier.
 */
public final class WorldCut implements MoveExecutor {
    private Sr.Cut cut;
    private SpellFx draw;
    private boolean done;

    private Sr.Cut cut(Ctx ctx) {
        if (cut == null) {
            LivingEntity c = ctx.caster();
            cut = Sr.Cut.of(c.getEyePosition().add(0, -0.2, 0), ctx.look(), ctx.params().f("roll", -24f),
                    ctx.params().f("half_width", 14f), 0.8, ctx.f("range"));
        }
        return cut;
    }

    private void spawnDraw(Ctx ctx) {
        if (draw != null) return;
        int impact = ctx.params().i("impact_t", 40);
        draw = ctx.fx(Sr.WORLD_DRAW).follow(ctx.caster()).dir(ctx.look()).size(impact).style(Sr.style(ctx.params().f("roll", -24f), 0))
                .life(impact + 2).spawn();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        spawnDraw(ctx);
        return new ArrayList<>(Cuts.meets(ctx.level(), cut(ctx), ctx.params().f("thickness", 0.6f), ctx.caster()));
    }

    @Override
    public void start(Ctx ctx) {
        spawnDraw(ctx);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (done) return false;
        if (!ctx.inCinematic() && ctx.castTicks() < ctx.params().i("impact_t", 40)) return true;
        done = true;
        slice(ctx);
        return false;
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (draw != null) draw.discard();
    }

    private void slice(Ctx ctx) {
        ServerLevel level = ctx.level();
        Sr.Cut c = cut(ctx);
        float roll = ctx.params().f("roll", -24f);
        ctx.fx(Sr.WORLD_CUT).at(c.o()).dir(c.f()).size((float) c.halfW()).len((float) c.t1()).style(Sr.style(roll, Sr.F_WORLD))
                .target(new Vec3(c.t0(), 0, 0)).life(90).spawn();
        ctx.sound("impact", c.at(0, Math.min(10, c.t1() * 0.4)), 4f, 0.85f);
        float dmg = ctx.f("damage"), floor = ctx.params().f("pvp_floor_share", 0.5f);
        for (LivingEntity e : Cuts.meets(level, c, ctx.params().f("thickness", 0.6f), ctx.caster())) {
            strike(ctx, e, dmg, floor);
            Cuts.bodyCut(ctx, e, c.f(), roll, Sr.F_WORLD | Sr.F_DEEP, 80);
        }
        // the slice: every block the plane passes through, nearest first
        float hard = ctx.params().f("cut_hardness", 50f);
        int cap = ctx.params().i("cut_max", 520);
        List<BlockPos> go = new ArrayList<>();
        for (BlockPos p : c.blocks(cap * 3)) {
            if (go.size() >= cap) break;
            if (!level.getBlockState(p).isAir()) go.add(p);
        }
        Cuts.sever(level, go, ctx.caster(), hard);
    }

    /** The hit, with the section 9 floor: one player cannot take another below 1 HP from above half health in one cut. */
    static float strike(Ctx ctx, LivingEntity e, float dmg, float floorShare) {
        if (ctx.caster() instanceof Player && e instanceof Player && e.getHealth() > e.getMaxHealth() * floorShare) {
            float scaled = Hit.scaled(ctx.caster(), ctx.move(), e, dmg);
            float allowed = e.getHealth() + e.getAbsorptionAmount() - 1f;
            if (scaled > allowed) return ctx.hit(e, Math.max(0f, allowed), Hit.RAW, Hit.IGNORES_INFINITY);
        }
        return ctx.hit(e, dmg, Hit.IGNORES_INFINITY);
    }
}
