package com.tylermessick.jjkcraft.move.blood;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Slicing Exorcism (executor "projectile"). Both hands sweep out from the chest and fling a disk each: thick, layered
 * rings of spinning blood (bm_disc), leaving the hands a little apart and opening by {@code spread_deg} so they cross
 * the crosshair a few blocks out. Each disk flies {@code speed} blocks a tick up to {@code range}, cuts the first body it
 * meets for {@code damage} and bounces {@code bounce} times: off a wall by reflection, off a body toward the next one
 * within {@code seek_r} (else straight back out). A disk that is spent bursts into a splash.
 */
final class SlicingExorcism implements MoveExecutor {
    static final class Disc {
        SpellFx fx;
        Vec3 pos, vel;
        int bounces;
        double travelled;
        boolean alive = true;
        final Set<Integer> hit = new HashSet<>();
    }

    private final List<Disc> discs = new ArrayList<>();
    private boolean launched;
    private int age;

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (!launched) {
            if (!ctx.pastContact()) return true;
            launched = true;
            launch(ctx);
            return true;
        }
        age++;
        boolean any = false;
        for (Disc d : discs) {
            if (!d.alive) continue;
            step(ctx, d);
            any |= d.alive;
        }
        return any && age < 80;
    }

    private void launch(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = SpellKit.look(ctx).normalize();
        float speed = ctx.f("speed"), spread = ctx.params().f("spread_deg", 8f);
        int count = Math.max(1, ctx.i("count"));
        Vec3 aim = Fx.lookPoint(c, look, ctx.f("range"));
        for (int i = 0; i < count; i++) {
            float side = count == 1 ? 0 : (i == 0 ? -1 : 1);
            Disc d = new Disc();
            d.pos = SpellKit.hand(c, side, 0.55f, 1.25f);
            Vec3 dir = aim.subtract(d.pos).normalize();
            dir = rotY(dir, -side * spread * 0.5).add(0, 0.02 * i, 0).normalize();
            d.vel = dir.scale(speed);
            d.bounces = ctx.i("bounce");
            d.fx = ctx.fx(BmFx.DISC).at(d.pos).dir(dir).size(ctx.f("radius")).style(i % 2).life(0).spawn();
            discs.add(d);
        }
        ctx.sound("travel", SpellKit.hand(c, 0, 0.5f, 1.25f), 1f, 1f);
    }

    private void step(Ctx ctx, Disc d) {
        LivingEntity c = ctx.caster();
        float radius = ctx.f("radius");
        if (!d.fx.isRemoved()) d.pos = d.fx.position();
        Vec3 next = d.pos.add(d.vel);
        // bodies first: the disk cuts what it meets before the wall behind it
        for (LivingEntity t : SpellKit.swept(ctx.level(), d.pos, next, radius * 0.75, c)) {
            if (d.hit.contains(t.getId())) continue;
            d.hit.add(t.getId());
            ctx.hit(t, ctx.f("damage"), "projectile");
            SpellKit.shove(t, t.getDeltaMovement().add(d.vel.normalize().scale(0.35)).add(0, 0.1, 0));
            Vec3 at = t.position().add(0, t.getBbHeight() * 0.55, 0);
            ctx.fx(BmFx.SPLASH).at(at).dir(d.vel.normalize()).size(0.8f).life(14).style(d.hit.size()).spawn();
            ctx.sound("impact", at, 0.9f, 1.05f);
            if (d.bounces-- > 0) {
                LivingEntity next2 = seek(ctx, d, at);
                Vec3 nd = next2 != null ? next2.position().add(0, next2.getBbHeight() * 0.55, 0).subtract(at)
                        : d.vel.scale(-1).add(0, 0.15, 0);
                d.vel = nd.normalize().scale(d.vel.length());
                d.fx.setPos(at.add(d.vel.normalize().scale(t.getBbWidth() * 0.6 + 0.3)));
                d.fx.setDir(d.vel);
                d.fx.setDeltaMovement(d.vel);
                return;
            }
            burst(ctx, d, at, d.vel.normalize());
            return;
        }
        BlockHitResult wall = SpellKit.clip(ctx.level(), d.pos, next.add(d.vel.normalize().scale(radius * 0.4)), c);
        if (wall != null) {
            Vec3 n = Vec3.atLowerCornerOf(wall.getDirection().getNormal());
            Vec3 at = wall.getLocation().add(n.scale(radius * 0.45));
            if (d.bounces-- > 0) {
                d.vel = d.vel.subtract(n.scale(2 * d.vel.dot(n)));
                d.fx.setPos(at);
                d.fx.setDir(d.vel);
                d.fx.setDeltaMovement(d.vel);
                ctx.fx(BmFx.SPLASH).at(wall.getLocation().add(n.scale(0.04))).dir(n).size(0.55f).life(12).style(7).spawn();
                ctx.sound("impact", at, 0.7f, 1.3f);
                return;
            }
            burst(ctx, d, wall.getLocation().add(n.scale(0.05)), n);
            return;
        }
        d.travelled += d.vel.length();
        if (d.travelled > ctx.f("range")) {
            burst(ctx, d, next, d.vel.normalize());
            return;
        }
        d.fx.setDir(d.vel);
        d.fx.setDeltaMovement(d.vel);
    }

    private LivingEntity seek(Ctx ctx, Disc d, Vec3 from) {
        LivingEntity best = null;
        double bd = Double.MAX_VALUE, r = ctx.params().f("seek_r", 10f);
        for (LivingEntity e : ctx.around(from, r)) {
            if (d.hit.contains(e.getId())) continue;
            double dd = e.position().distanceToSqr(from);
            if (dd < bd) { bd = dd; best = e; }
        }
        return best;
    }

    private void burst(Ctx ctx, Disc d, Vec3 at, Vec3 dir) {
        d.alive = false;
        if (d.fx != null) d.fx.discard();
        ctx.fx(BmFx.SPLASH).at(at).dir(dir).size(0.7f).life(16).style(11).spawn();
    }

    static Vec3 rotY(Vec3 v, double deg) {
        double a = Math.toRadians(deg), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(v.x * c + v.z * s, v.y, -v.x * s + v.z * c);
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        for (Disc d : discs) if (d.fx != null) d.fx.discard();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
