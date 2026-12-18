package com.tylermessick.jjkcraft.move.ratio;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Params;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Cleaver Rush (executor "dash_combo"): four reinforced cleaver strokes, each a short dash in (up to {@code dash} b/t
 * for two ticks) and a melee hit of {@code damage} on its contact tick ({@code hit_ticks}, the ra_cleaver_rush clip's
 * contact frames). Strokes are melee hits, so a reinforced caster can chain Black Flash windows off them. The last
 * stroke always lands on the 7:3 line (a forced critical, tag {@link RatioMarks#LINE}) and freezes both for a beat.
 */
final class CleaverRush implements MoveExecutor {
    private int[] ticks = {6, 12, 18, 26};
    private int next;
    private LivingEntity target;

    @Nullable
    private static LivingEntity pick(Ctx ctx, Vec3 look) {
        LivingEntity c = ctx.caster();
        float reach = ctx.f("reach") + 2.5f;
        LivingEntity t = Fx.lookTarget(c, look, reach);
        if (t != null) return t;
        List<LivingEntity> cone = Fx.cone(ctx.level(), c.getEyePosition(), look, ctx.params().f("cone_deg", 40f), reach, c);
        return cone.isEmpty() ? null : cone.get(0);
    }

    @Override
    public void start(Ctx ctx) {
        JsonElement raw = ctx.params().raw("hit_ticks");
        if (raw instanceof JsonArray a && a.size() > 0) {
            ticks = new int[a.size()];
            for (int i = 0; i < a.size(); i++) ticks[i] = a.get(i).getAsInt();
        }
        target = pick(ctx, ctx.look());
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (next >= ticks.length) return false;
        LivingEntity c = ctx.caster();
        int t = ctx.castTicks();
        if (target == null || !target.isAlive()) target = pick(ctx, c.getLookAngle());
        // dash in over the two ticks before each stroke
        if (target != null && t >= ticks[next] - 2 && t < ticks[next]) {
            Vec3 to = target.position().subtract(c.position());
            Vec3 flat = Fx.flat(to);
            double gap = Math.sqrt(to.x * to.x + to.z * to.z) - (target.getBbWidth() / 2 + 1.1);
            if (gap > 0.05) {
                double v = Math.min(ctx.f("dash"), gap / 2);
                c.setDeltaMovement(flat.x * v, Math.min(c.getDeltaMovement().y, 0.05), flat.z * v);
                c.hurtMarked = true;
            }
        }
        if (t < ticks[next]) return true;
        stroke(ctx, next);
        next++;
        return next < ticks.length;
    }

    private void stroke(Ctx ctx, int i) {
        LivingEntity c = ctx.caster();
        boolean last = i == ticks.length - 1;
        Vec3 look = c.getLookAngle();
        Vec3 flat = Fx.flat(look);
        LivingEntity t = target != null && target.isAlive() && target.distanceTo(c) <= ctx.f("reach") + 1.5f ? target : pick(ctx, look);
        Vec3 swingAt = t != null ? t.position().add(0, t.getBbHeight() * (last ? 0.7 : 0.55), 0) : c.getEyePosition().add(flat.scale(1.8));
        // stroke directions: down-right, up-left, flat sweep, then the line
        Vec3 right = new Vec3(-flat.z, 0, flat.x);
        Vec3 dir = switch (i % 4) {
            case 0 -> right.scale(-1).add(0, -0.8, 0);
            case 1 -> right.add(0, 0.7, 0);
            case 2 -> right.scale(-1);
            default -> right;
        };
        ctx.fx(RaFx.CLEAVE).at(swingAt.subtract(flat.scale(t != null ? t.getBbWidth() * 0.5 : 0))).dir(dir.normalize())
                .size(t != null ? Math.max(1f, t.getBbHeight() * 0.7f) : 1.2f).style(last ? 3 : i % 3).life(last ? 12 : 9).spawn();
        if (t == null) {
            ctx.sound("travel", swingAt, 0.7f, 1.2f + i * 0.05f);
            return;
        }
        float dealt = last ? ctx.hit(t, ctx.f("damage"), Hit.MELEE, RatioMarks.LINE) : ctx.hit(t, ctx.f("damage"), Hit.MELEE);
        ctx.sound(last ? "impact" : "travel", swingAt, last ? 1.2f : 0.9f, last ? 0.9f : 1.1f + i * 0.06f);
        if (dealt > 0) {
            Fx.knock(t, flat.add(0, 0.1, 0), last ? 0.7 : 0.15);
            if (last) {
                long now = ctx.level().getGameTime();
                Freeze.hold(t, now + 4, Freeze.Kind.HITSTOP);
                Freeze.hold(c, now + 4, Freeze.Kind.HITSTOP);
            }
        }
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        LivingEntity t = pick(ctx, ctx.look());
        return t == null ? List.of() : List.of(t);
    }
}
