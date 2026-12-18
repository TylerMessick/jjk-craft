package com.tylermessick.jjkcraft.move.limitless;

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
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * beam (Hollow Purple, B). The cast clip spreads the arms (Blue forms at the left hand, Red at the right), brings the
 * hands together (the two collide and fuse around tick 28) and flicks forward on its contact tick, when the imaginary
 * mass is launched: a sphere of {@code radius} that travels {@code length} blocks at {@code speed} blocks a tick along
 * the look, erasing every block it passes through (TerrainChange, config mode, claims respected; bedrock and
 * unbreakables stay) and dealing {@code damage} once to everything it touches. It ignores Infinity (move tag).
 *
 * <p>The cast's cinematic (hollow_purple.json) has its impact mark on the clip's contact tick, so the launch lines up
 * with the camera's white frame in FULL; the executor waits for the contact tick itself, so SHORT, OFF or a missing
 * cinematic launch on the same frame of the clip.
 */
final class PurpleBeam implements MoveExecutor {
    private SpellFx charge, sphere;
    private boolean launched;
    private Vec3 origin, dir, prev;
    private int travelled;
    private final Set<Integer> hit = new HashSet<>();
    private final Set<BlockPos> erased = new HashSet<>();
    private int debris;

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        spawnCharge(ctx);
        LivingEntity c = ctx.caster();
        Vec3 o = launchPoint(c, ctx.look());
        float length = ctx.params().f("length", 60f), radius = ctx.params().f("radius", 3f);
        return new ArrayList<>(Fx.line(ctx.level(), o, o.add(ctx.look().scale(length)), radius, c));
    }

    private void spawnCharge(Ctx ctx) {
        if (charge != null) return;
        int launch = launchTick(ctx);
        charge = ctx.fx("purple_charge").follow(ctx.caster()).dir(ctx.look()).size(launch).life(launch + 3).spawn();
    }

    private static int launchTick(Ctx ctx) {
        int c = ctx.contactTick();
        return ctx.params().i("launch_t", c > 0 ? c : 34);
    }

    static Vec3 launchPoint(LivingEntity c, Vec3 look) {
        return Lm.body(c, look, 0.05, 1.32, 0.9);
    }

    @Override
    public void start(Ctx ctx) {
        spawnCharge(ctx);
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (!launched) {
            if (ctx.castTicks() < launchTick(ctx)) return true;
            launch(ctx);
        }
        return travel(ctx);
    }

    @Override
    public void stop(Ctx ctx, StopReason reason) {
        if (charge != null) charge.discard();
    }

    private void launch(Ctx ctx) {
        launched = true;
        if (charge != null) charge.discard();
        LivingEntity c = ctx.caster();
        dir = ctx.look().normalize();
        origin = launchPoint(c, dir);
        prev = origin;
        float speed = ctx.params().f("speed", 3f), length = ctx.params().f("length", 60f), radius = ctx.params().f("radius", 3f);
        int life = (int) Math.ceil(length / speed) + 4;
        sphere = ctx.fx("purple_sphere").at(origin).dir(dir).size(radius).len(length).speed(speed).life(life).spawn();
        ctx.fx("purple_wake").at(origin).dir(dir).size(radius).len(length).style(Math.round(speed * 100)).life(life + 36).spawn();
        ctx.sound("impact", origin, 2f, 0.9f);
        ctx.sound("travel", origin, 2f, 1f);
    }

    private boolean travel(Ctx ctx) {
        ServerLevel level = ctx.level();
        LivingEntity c = ctx.caster();
        var p = ctx.params();
        float speed = p.f("speed", 3f), length = p.f("length", 60f), radius = p.f("radius", 3f), damage = p.f("damage", 40f);
        float maxHard = p.f("erase_max_hardness", 100f);
        boolean erase = p.b("erase_blocks", true);
        travelled++;
        double reach = Math.min(length, travelled * speed);
        Vec3 head = origin.add(dir.scale(reach));
        // erase the swept capsule prev..head
        if (erase) {
            TerrainChange.Mode mode = TerrainChange.Mode.config();
            Set<BlockPos> cut = new LinkedHashSet<>();
            double r2 = radius * radius;
            int rr = (int) Math.ceil(radius);
            double segLen = head.distanceTo(prev);
            for (double s = 0; s <= segLen + 1e-6; s += 1.0) {
                Vec3 q = prev.add(dir.scale(Math.min(s, segLen)));
                BlockPos cq = BlockPos.containing(q);
                for (int dx = -rr; dx <= rr; dx++) for (int dy = -rr; dy <= rr; dy++) for (int dz = -rr; dz <= rr; dz++) {
                    BlockPos b = cq.offset(dx, dy, dz);
                    if (erased.contains(b) || Vec3.atCenterOf(b).distanceToSqr(q) > r2) continue;
                    if (level.getBlockState(b).isAir()) continue;
                    cut.add(b.immutable());
                }
            }
            if (!cut.isEmpty() && mode != TerrainChange.Mode.OFF) {
                List<BlockPos> order = new ArrayList<>(cut);
                List<BlockState> states = new ArrayList<>();
                for (BlockPos b : order) states.add(level.getBlockState(b));
                TerrainChange.apply(level, order, mode, c, maxHard);
                erased.addAll(order);
                int cap = p.i("debris_max", 28);
                for (int i = 0; i < order.size() && debris < cap; i += Math.max(1, order.size() / 3)) {
                    BlockPos b = order.get(i);
                    if (!level.getBlockState(b).isAir()) continue;
                    Vec3 out = Vec3.atCenterOf(b).subtract(head);
                    Vec3 side = out.subtract(dir.scale(out.dot(dir)));
                    side = side.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : side.normalize();
                    var rnd = ctx.random();
                    Vec3 vel = side.scale(0.35 + rnd.nextFloat() * 0.35).add(dir.scale(0.3 + rnd.nextFloat() * 0.5)).add(0, 0.3 + rnd.nextFloat() * 0.25, 0);
                    Debris.spawn(level, c, b, states.get(i), Debris.FLING_PURPLE, vel, 0.3f + rnd.nextFloat() * 0.25f, 22);
                    debris++;
                }
            }
        }
        for (LivingEntity t : Fx.line(level, prev, head, radius, c)) {
            if (!hit.add(t.getId())) continue;
            ctx.hit(t, damage);
            Vec3 push = t.position().subtract(head);
            Fx.knock(t, dir.add(push.normalize().scale(0.3)), 0.8);
        }
        prev = head;
        return reach < length - 1e-6;
    }
}
