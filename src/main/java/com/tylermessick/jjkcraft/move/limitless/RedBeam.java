package com.tylermessick.jjkcraft.move.limitless;

import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.TerrainChange;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * push_beam (Red, C charge). While charging, a crimson repulsion orb grows at the drawn-back fingertips ("red_charge",
 * following the caster). On the clip's contact tick the hand thrusts and Red fires from the fingertips toward the
 * crosshair: {@code damage} to everything within {@code radius} of the line, a hitstop, then a {@code knockback}-block
 * shove; blocks up to {@code break_hardness} along the line are blasted out (TerrainChange, config mode) and the beam
 * stops at the first harder block. Params: damage, length, radius, knockback, break_hardness, break_budget, hitstop_t.
 */
final class RedBeam implements MoveExecutor {
    private SpellFx charge;
    private boolean fired;

    @Override
    public void chargeTick(Ctx ctx) {
        LivingEntity c = ctx.caster();
        if (charge == null || charge.isRemoved()) {
            charge = ctx.fx("red_charge").follow(c).dir(c.getLookAngle()).size(ctx.move().chargeT()).life(0).spawn();
        } else {
            charge.setDir(c.getLookAngle());
        }
    }

    @Override
    public void start(Ctx ctx) {
        if (charge == null || charge.isRemoved()) chargeTick(ctx);
        charge.setStyle(1); // released: the orb rides the thrust
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (charge != null && !charge.isRemoved()) charge.setDir(ctx.caster().getLookAngle());
        if (!fired && ctx.pastContact()) {
            fired = true;
            fire(ctx);
        }
        return !fired;
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (charge != null) charge.discard();
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }

    /**
     * Clods torn off the ground round where Red hits, thrown out away from the caster to skid along the terrain (lm_debris
     * SKID; the ground itself is left as it is). Evenly spaced round the hit, none thrown back at the caster.
     */
    private static void kickClods(Ctx ctx, ServerLevel level, LivingEntity c, Vec3 hit, Vec3 dir) {
        BlockPos ground = null;
        BlockPos.MutableBlockPos m = BlockPos.containing(hit).mutable();
        for (int i = 0; i < 5; i++, m.move(0, -1, 0)) {
            if (!level.getBlockState(m).getCollisionShape(level, m).isEmpty()) {
                ground = m.immutable();
                break;
            }
        }
        if (ground == null) return;
        Vec3 ff = new Vec3(dir.x, 0, dir.z);
        ff = ff.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : ff.normalize();
        int n = 0;
        for (int i = 0; i < 12 && n < 8; i++) {
            double a = (i + 0.35 * ctx.random().nextFloat()) * Math.PI * 2 / 12;
            Vec3 u = new Vec3(Math.cos(a), 0, Math.sin(a));
            double fwd = u.dot(ff);
            if (fwd < -0.3) continue; // nothing thrown back at the caster
            double rr = 0.8 + 1.4 * ctx.random().nextFloat();
            BlockPos col = BlockPos.containing(hit.x + u.x * rr, ground.getY(), hit.z + u.z * rr);
            BlockPos top = null;
            for (int dy = 2; dy >= -2; dy--) {
                BlockPos q = col.above(dy);
                BlockState s = level.getBlockState(q);
                if (!s.getCollisionShape(level, q).isEmpty() && level.getBlockState(q.above()).getCollisionShape(level, q.above()).isEmpty()) {
                    top = q;
                    break;
                }
            }
            if (top == null) continue;
            BlockState st = level.getBlockState(top);
            if (st.getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL || st.getDestroySpeed(level, top) < 0) continue;
            double sp = (0.32 + 0.22 * ctx.random().nextFloat()) * (1 + 0.35 * Math.max(0, fwd));
            Vec3 vel = u.scale(sp).add(0, 0.22 + 0.18 * ctx.random().nextFloat(), 0);
            Debris.spawn(level, c, top, st, Debris.SKID, vel, 0.22f + ctx.random().nextFloat() * 0.12f, 30);
            n++;
        }
    }

    private void fire(Ctx ctx) {
        if (charge != null) charge.discard();
        LivingEntity c = ctx.caster();
        ServerLevel level = ctx.level();
        var p = ctx.params();
        float length = p.f("length", 30f), radius = p.f("radius", 1.2f), damage = p.f("damage", 14f);
        float hard = p.f("break_hardness", 3f), kb = p.f("knockback", 20f);
        int budget = p.i("break_budget", 90), hitstop = p.i("hitstop_t", 5);
        Vec3 look = c.getLookAngle();
        Vec3 origin = Lm.body(c, look, 0.3, 1.38, 0.78);
        Vec3 aim = Fx.rayEnd(c, look, length + 2);
        Vec3 dir = aim.subtract(origin);
        dir = dir.lengthSqr() < 1 ? look : dir.normalize();

        // march: blast weak blocks, stop at the first hard one
        TerrainChange.Mode mode = TerrainChange.Mode.config();
        Set<BlockPos> blast = new LinkedHashSet<>();
        Vec3 end = origin.add(dir.scale(length));
        double r2 = radius * radius, firstSolid = -1;
        outer:
        for (double s = 0.5; s <= length; s += 0.5) {
            Vec3 q = origin.add(dir.scale(s));
            BlockPos core = BlockPos.containing(q);
            BlockState cs = level.getBlockState(core);
            if (!cs.getCollisionShape(level, core).isEmpty()) {
                if (firstSolid < 0) firstSolid = s;
                float h = cs.getDestroySpeed(level, core);
                if (h < 0 || h > hard || mode == TerrainChange.Mode.OFF || blast.size() >= budget
                        || !TerrainChange.changeable(level, core, cs, c, hard)) {
                    end = q;
                    break;
                }
            }
            int rr = (int) Math.ceil(radius);
            for (int dx = -rr; dx <= rr; dx++) for (int dy = -rr; dy <= rr; dy++) for (int dz = -rr; dz <= rr; dz++) {
                BlockPos b = core.offset(dx, dy, dz);
                if (Vec3.atCenterOf(b).distanceToSqr(q) > r2) continue;
                BlockState st = level.getBlockState(b);
                if (st.isAir()) continue;
                blast.add(b.immutable());
                if (blast.size() >= budget) break outer;
            }
        }
        double beamLen = Math.max(1, end.distanceTo(origin));
        List<BlockState> states = new ArrayList<>();
        List<BlockPos> order = new ArrayList<>(blast);
        for (BlockPos b : order) states.add(level.getBlockState(b));
        int broken = TerrainChange.apply(level, order, mode, c, hard);
        if (broken > 0) {
            int n = 0;
            for (int i = 0; i < order.size() && n < 14; i += Math.max(1, order.size() / 14)) {
                BlockPos b = order.get(i);
                if (!level.getBlockState(b).isAir()) continue;
                Vec3 out = Vec3.atCenterOf(b).subtract(origin);
                Vec3 side = out.subtract(dir.scale(out.dot(dir)));
                side = side.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : side.normalize();
                Vec3 vel = dir.scale(0.55 + ctx.random().nextFloat() * 0.4).add(side.scale(0.25 + ctx.random().nextFloat() * 0.3)).add(0, 0.25, 0);
                Debris.spawn(level, c, b, states.get(i), Debris.FLING, vel, 0.35f + ctx.random().nextFloat() * 0.2f, 26);
                n++;
            }
        }

        // where it first hits: the nearest body on the line or the first solid block (broken or not), so the explosion is
        // drawn where it can be seen rather than inside the hole it blasts
        List<LivingEntity> struck = Fx.line(level, origin, end, radius + 0.3, c);
        double hitAt = firstSolid < 0 ? beamLen : Math.min(beamLen, firstSolid);
        boolean bodyFirst = false;
        for (LivingEntity t : struck) {
            double along = t.getBoundingBox().getCenter().subtract(origin).dot(dir) - t.getBbWidth() * 0.5;
            if (along > 0.5 && along < hitAt) {
                hitAt = along;
                bodyFirst = true;
            }
        }
        // a block face takes the blast (style 1: it splashes back off the face); a body lets it carry on forward
        boolean wall = !bodyFirst && firstSolid >= 0;
        Vec3 hit = origin.add(dir.scale(hitAt));
        kickClods(ctx, level, c, hit, dir);

        // the shape: the blast cone, the core down the line, the explosion where it first hits
        ctx.fx("red_beam").at(origin).dir(dir).len((float) beamLen).size(radius).target(hit).style(wall ? 1 : 0).life(42).spawn();
        ctx.sound("travel", origin, 1.2f, 1f);
        ctx.sound("impact", hit, 1.5f, 0.9f);

        // hits: damage now, a hitstop, then the shove along the beam
        Vec3 d = dir;
        double speed = kb * 0.091; // horizontal blocks/tick that carries about kb blocks through the air
        for (LivingEntity t : struck) {
            float dealt = ctx.hit(t, damage);
            if (dealt <= 0 && !t.isAlive()) continue;
            Freeze.hold(t, level.getGameTime() + hitstop, Freeze.Kind.HITSTOP);
            ctx.schedule(hitstop + 1, () -> {
                if (!t.isAlive()) return;
                double res = Math.max(0, 1 - t.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE));
                Fx.knock(t, new Vec3(d.x, 0, d.z), speed);
                t.setDeltaMovement(t.getDeltaMovement().add(0, (0.35 + Math.max(0, d.y) * speed) * res, 0));
                t.hurtMarked = true;
            });
        }
        for (Entity e : level.getEntities(c, new net.minecraft.world.phys.AABB(origin, end).inflate(radius + 1),
                e -> !(e instanceof LivingEntity) && !(e instanceof SpellFx) && e.isAlive())) {
            if (!e.getBoundingBox().inflate(radius).clip(origin, end).isPresent()) continue;
            e.setDeltaMovement(e.getDeltaMovement().add(d.scale(speed * 0.6)).add(0, 0.2, 0));
            e.hurtMarked = true;
        }
    }
}
