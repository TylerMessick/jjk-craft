package com.tylermessick.jjkcraft.move.flames;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Ember Insects (executor "homing_swarm"). The hand opens upward and {@code count} fire insects crawl off the fingers,
 * fan out over the shoulder and dart for the target: the body under the crosshair at the cast, else the nearest one in
 * a 30 degree cone, else the look point. Each insect flies {@code speed} blocks a tick, turns {@code turn} of the way to
 * its quarry each tick with an insect's weave, and explodes on the first body or block it touches: {@code damage} to
 * everything within {@code burst_r} and {@code burn_t} ticks alight. Insects that find nothing burn out after life_t.
 */
final class EmberInsects implements MoveExecutor {
    static final class Bug {
        SpellFx fx;
        Vec3 pos, vel;
        int age, delay;
        boolean alive = true;
    }

    private final List<Bug> bugs = new ArrayList<>();
    @Nullable private LivingEntity quarry;
    private Vec3 point;
    private boolean launched;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (!launched) {
            if (!ctx.pastContact()) return true;
            launched = true;
            launch(ctx);
        }
        boolean any = false;
        for (Bug b : bugs) {
            if (!b.alive) continue;
            step(ctx, b);
            any |= b.alive;
        }
        return any;
    }

    private void launch(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = SpellKit.look(ctx).normalize();
        float range = ctx.f("range");
        quarry = Fx.lookTarget(c, look, range);
        if (quarry == null) {
            List<LivingEntity> cone = Fx.cone(ctx.level(), c.getEyePosition(), look, 30, range, c);
            quarry = cone.isEmpty() ? null : cone.get(0);
        }
        point = Fx.lookPoint(c, look, range);
        int n = ctx.i("count");
        Vec3 hand = SpellKit.hand(c, 1, 0.45f, 1.55f);
        Vec3 right = SpellKit.bodyRight(c);
        for (int i = 0; i < n; i++) {
            Bug b = new Bug();
            float k = n == 1 ? 0 : i / (float) (n - 1) * 2 - 1;
            b.pos = hand.add(right.scale(k * 0.25)).add(0, 0.1 * Math.abs(k), 0);
            // they lift off in a fan, up and out, before turning on the quarry
            b.vel = look.scale(0.25).add(right.scale(k * 0.32)).add(0, 0.28 + 0.06 * (1 - Math.abs(k)), 0);
            b.delay = i;
            b.fx = ctx.fx(DfFx.INSECT).at(b.pos).dir(b.vel).size(0.32f).style(i).life(0).spawn();
            bugs.add(b);
        }
        ctx.sound("travel", hand, 0.9f, 1f);
    }

    private void step(Ctx ctx, Bug b) {
        LivingEntity c = ctx.caster();
        b.age++;
        if (!b.fx.isRemoved()) b.pos = b.fx.position();
        if (b.age > ctx.i("life_t")) {
            explode(ctx, b, b.pos);
            return;
        }
        Vec3 goal = quarry != null && quarry.isAlive() ? quarry.position().add(0, quarry.getBbHeight() * 0.6, 0) : point;
        if (b.age > 4 + b.delay) {
            double sp = ctx.f("speed") * Math.min(1, 0.55 + b.age * 0.05);
            Vec3 want = goal.subtract(b.pos);
            // the weave: a sideways wobble around the heading, out of phase per insect, fading as it closes in
            Vec3 side = want.cross(new Vec3(0, 1, 0));
            if (side.lengthSqr() > 1e-6) {
                double w = Math.sin(b.age * 0.9 + b.delay * 1.3) * 0.5 * Math.min(1, want.length() / 6);
                want = want.normalize().add(side.normalize().scale(w)).add(0, Math.cos(b.age * 0.7 + b.delay) * 0.18, 0);
            }
            b.vel = SpellKit.steer(b.vel, want, ctx.f("turn") + b.age * 0.004, sp);
        } else {
            b.vel = b.vel.scale(0.92);
        }
        Vec3 next = b.pos.add(b.vel);
        List<LivingEntity> touch = SpellKit.swept(ctx.level(), b.pos, next, 0.45, c);
        if (!touch.isEmpty()) {
            explode(ctx, b, touch.get(0).position().add(0, touch.get(0).getBbHeight() * 0.55, 0));
            return;
        }
        BlockHitResult wall = SpellKit.clip(ctx.level(), b.pos, next, c);
        if (wall != null) {
            explode(ctx, b, wall.getLocation());
            return;
        }
        if (quarry == null && goal.distanceToSqr(next) < 0.36) {
            explode(ctx, b, next);
            return;
        }
        b.fx.setDir(b.vel);
        b.fx.setDeltaMovement(b.vel);
    }

    private void explode(Ctx ctx, Bug b, Vec3 at) {
        b.alive = false;
        b.fx.discard();
        float r = ctx.f("burst_r");
        for (LivingEntity t : ctx.around(at, r)) {
            ctx.hit(t, ctx.f("damage"));
            t.igniteForTicks(ctx.i("burn_t"));
        }
        ctx.fx(DfFx.BURST).at(at).size(r * 0.8f).life(14).style(bugs.indexOf(b)).spawn();
        ctx.sound("impact", at, 0.8f, 0.9f + 0.05f * bugs.indexOf(b));
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        for (Bug b : bugs) if (b.fx != null) b.fx.discard();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
