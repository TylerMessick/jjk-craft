package com.tylermessick.jjkcraft.move.flames;

import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.SpellKit;
import com.tylermessick.jjkcraft.move.TerrainChange;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Maximum: Meteor (executor "meteor", cinematic). The caster raises a hand; {@code height} blocks above the look point
 * (up to {@code range}) a molten rock {@code size} blocks across gathers (df_meteor) and falls for {@code fall_t} ticks
 * while its shadow and heat spread on the ground (df_meteor_shadow). On impact: {@code damage} to every body within
 * {@code radius} (full in the inner half, 60% at the edge) and a blast outward, a crater of {@code crater_r} and fires
 * across {@code fire_r} (both through TerrainChange: technique block setting, claims, hardness under max_hardness), and a
 * fire field that keeps burning whoever stands in it for {@code fire_t} ticks. df_impact draws the flash, the dark dust
 * wall rolling out and the field.
 */
final class Meteor implements MoveExecutor {
    private Vec3 at;
    private int fallT;
    private boolean landed;

    @Override
    public void start(Ctx ctx) {
        LivingEntity c = ctx.caster();
        at = point(ctx);
        fallT = ctx.i("fall_t");
        float h = ctx.f("height");
        ctx.fx(DfFx.METEOR).at(at.add(0, h, 0)).target(at).size(ctx.f("size")).len(fallT).life(fallT + 2).spawn()
                .setDeltaMovement(0, -h / fallT, 0);
        ctx.fx(DfFx.SHADOW).at(at).size(ctx.f("radius")).len(fallT).life(fallT + 2).spawn();
        ctx.sound("travel", at.add(0, 20, 0), 4f, 0.7f);
        ctx.sound("travel", c.position(), 1.2f, 0.7f);
    }

    private Vec3 point(Ctx ctx) {
        LivingEntity c = ctx.caster();
        return SpellKit.ground(ctx.level(), Fx.lookPoint(c, SpellKit.look(ctx), ctx.f("range")));
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (landed) return false;
        if (ctx.activeTicks() < fallT) return true;
        landed = true;
        impact(ctx);
        return false;
    }

    private void impact(Ctx ctx) {
        LivingEntity c = ctx.caster();
        float r = ctx.f("radius"), dmg = ctx.f("damage");
        for (LivingEntity t : ctx.around(at, r + 1)) {
            double d = t.position().distanceTo(at);
            if (d > r + 0.5) continue;
            float k = d < r * 0.5 ? 1f : (float) (1 - 0.4 * (d - r * 0.5) / (r * 0.5));
            ctx.hit(t, dmg * k);
            t.igniteForTicks(160);
            Vec3 away = t.position().subtract(at).multiply(1, 0, 1);
            Vec3 h = away.lengthSqr() > 1e-4 ? away.normalize() : new Vec3(1, 0, 0);
            SpellKit.shove(t, h.scale(1.4 * (1 - d / (r + 1))).add(0, SpellKit.launchSpeed(3 + 3 * (1 - d / r)), 0));
        }
        crater(ctx, c);
        ctx.fx(DfFx.IMPACT).at(at).size(r).len(ctx.f("fire_r")).life(ctx.i("fire_t")).spawn();
        ctx.sound("impact", at, 6f, 0.8f);
        float fr = ctx.f("fire_r");
        Vec3 field = at;
        ctx.repeat(10, ctx.i("fire_t") / 10, i -> {
            for (LivingEntity t : Fx.around(ctx.level(), field, fr, c)) {
                if (Math.abs(t.getY() - field.y) > 3) continue;
                ctx.hit(t, 1f);
                t.igniteForTicks(60);
            }
        });
    }

    private void crater(Ctx ctx, LivingEntity c) {
        int cr = Math.round(ctx.f("crater_r"));
        float maxH = ctx.params().f("max_hardness", 5f);
        Map<BlockPos, BlockState> changes = new HashMap<>();
        BlockPos center = BlockPos.containing(at.x, at.y - 0.5, at.z);
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int dx = -cr; dx <= cr; dx++) for (int dz = -cr; dz <= cr; dz++) for (int dy = -cr; dy <= 3; dy++) {
            double depth = cr * 0.55;
            double e = (dx * dx + dz * dz) / (double) (cr * cr) + (dy < 0 ? dy * dy / (depth * depth) : 0);
            if (e > 1) continue;
            BlockPos p = center.offset(dx, dy, dz);
            if (!ctx.level().getBlockState(p).isAir()) changes.put(p.immutable(), air);
        }
        TerrainChange.set(ctx.level(), changes, TerrainChange.Mode.config(), c, maxH);
        // fires on the rim and the crater floor, on a fixed spread so every client sees the same field
        Map<BlockPos, BlockState> fires = new HashMap<>();
        BlockState fire = Blocks.FIRE.defaultBlockState();
        int fr = Math.round(ctx.f("fire_r"));
        java.util.Random rnd = new java.util.Random(ctx.seed());
        for (int dx = -fr; dx <= fr; dx++) for (int dz = -fr; dz <= fr; dz++) {
            if (dx * dx + dz * dz > fr * fr || rnd.nextFloat() > 0.3f) continue;
            for (int dy = 3; dy >= -cr - 1; dy--) {
                BlockPos p = center.offset(dx, dy, dz);
                if (ctx.level().getBlockState(p).isAir() && !changes.containsKey(p.below()) && !ctx.level().getBlockState(p.below()).isAir()) {
                    if (fire.canSurvive(ctx.level(), p)) fires.put(p.immutable(), fire);
                    break;
                }
            }
        }
        TerrainChange.set(ctx.level(), fires, TerrainChange.Mode.config(), c, 0f);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        Vec3 p = point(ctx);
        return new ArrayList<>(ctx.around(p, ctx.f("radius")));
    }
}
