package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Dismantle Web (executor "grid_slash"): both hands sweep open and a net of cuts leaves them: a {@code grid} x {@code grid}
 * square of {@code lines} cut lines each way, turned 45 degrees (a diamond lattice), standing across the look. It flies
 * at {@code travel_speed} to the target under the crosshair (else the look point, raised so the net stands on the
 * ground), then passes {@code depth} blocks through it in {@code cuts} steps {@code cut_every_t} apart: every step hits
 * everything inside the net for {@code damage}. Soft blocks inside are severed; the lattice is carved into what it meets.
 */
public final class DismantleWeb implements MoveExecutor {
    private Vec3 center, f, start;
    private int arrive, cut;
    private final Set<Integer> wounded = new HashSet<>();

    @Override
    public void start(Ctx ctx) {}

    @Override
    public boolean tick(Ctx ctx) {
        if (center == null) {
            if (!ctx.pastContact()) return true;
            launch(ctx);
            return true;
        }
        int every = Math.max(1, ctx.params().i("cut_every_t", 2)), cuts = ctx.params().i("cuts", 5);
        int at = ctx.activeTicks() - arrive;
        if (at >= 0 && at % every == 0 && cut < cuts) {
            cutOnce(ctx, cut++, cuts);
        }
        return cut < cuts;
    }

    private void launch(Ctx ctx) {
        LivingEntity c = ctx.caster();
        Vec3 look = c.getLookAngle();
        float range = ctx.f("range");
        LivingEntity t = Fx.lookTarget(c, look, range);
        Vec3 p;
        if (t != null) {
            p = t.getBoundingBox().getCenter();
        } else {
            p = Fx.lookPoint(c, look, range).subtract(look.scale(0.4));
            Vec3 ground = Fx.surface(ctx.level(), p.add(0, 0.5, 0));
            if (p.y < ground.y + 2.2 && p.y > ground.y - 1.5) p = new Vec3(p.x, ground.y + 2.2, p.z);
        }
        f = Fx.flat(look);
        center = p;
        start = c.getEyePosition().add(0, -0.35, 0).add(f.scale(0.6));
        float speed = Math.max(0.5f, ctx.params().f("travel_speed", 3f));
        arrive = ctx.activeTicks() + (int) Math.ceil(start.distanceTo(center) / speed);
        int lines = ctx.params().i("lines", 7);
        ctx.fx(Sr.WEB).at(center).dir(f).target(start).size(ctx.params().f("grid", 6f) / 2f).len(ctx.params().f("depth", 3f))
                .style(lines | Math.round(speed * 10) << 8 | ctx.params().i("cuts", 5) << 16 | ctx.params().i("cut_every_t", 2) << 20)
                .life(arrive - ctx.activeTicks() + 70).spawn();
        ctx.sound("travel", start, 1f, 1f);
    }

    private void cutOnce(Ctx ctx, int k, int cuts) {
        ServerLevel level = ctx.level();
        float half = ctx.params().f("grid", 6f) / 2f, depth = ctx.params().f("depth", 3f);
        double d = cuts <= 1 ? 0 : depth * k / (cuts - 1.0);
        Vec3 side = new Vec3(-f.z, 0, f.x);
        Vec3 c0 = center.add(f.scale(d));
        AABB box = new AABB(c0, c0).inflate(half + 1, half + 1, half + 1);
        List<LivingEntity> in = new ArrayList<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, x -> x != ctx.caster() && x.isAlive() && !x.isSpectator())) {
            Vec3 r = e.getBoundingBox().getCenter().subtract(c0);
            double rx = Math.abs(r.dot(side)), ry = Math.abs(r.y), rz = r.dot(f);
            double w = e.getBbWidth() * 0.5, h = e.getBbHeight() * 0.5;
            if (rx <= half + w && ry <= half + h && rz >= -(depth / (cuts - 1.0)) - w && rz <= w + 0.6) in.add(e);
        }
        for (LivingEntity e : in) {
            ctx.hit(e, ctx.f("damage"));
            if (wounded.add(e.getId())) Cuts.bodyCut(ctx, e, f, 45f, Sr.F_WEB, 56);
        }
        ctx.sound("impact", c0, k == 0 ? 1.2f : 0.7f, 0.9f + 0.06f * k);
        // sever the soft blocks the net passes through at this depth
        Set<BlockPos> blocks = new LinkedHashSet<>();
        for (double a = -half; a <= half; a += 0.5) {
            for (double b = -half; b <= half; b += 0.5) blocks.add(BlockPos.containing(c0.add(side.scale(a)).add(0, b, 0)));
        }
        List<BlockPos> soft = new ArrayList<>();
        float maxHard = ctx.params().f("soft_hardness", 0.6f);
        for (BlockPos p : blocks) if (soft.size() < 40 && Cuts.soft(level, p, level.getBlockState(p), maxHard)) soft.add(p);
        Cuts.sever(level, soft, ctx.caster(), maxHard);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        return List.of();
    }
}
