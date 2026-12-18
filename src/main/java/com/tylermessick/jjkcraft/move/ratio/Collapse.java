package com.tylermessick.jjkcraft.move.ratio;

import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Fx;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.Params;
import com.tylermessick.jjkcraft.move.TerrainChange;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Collapse (executor "wall_collapse"): strike a wall at its 7:3 point and a {@code section} x {@code section} piece of
 * it ({@code depth} deep) shatters into falling shrapnel; everyone in front of that face takes {@code damage}.
 * The struck point is where the look meets a block within {@code range}; the section lies in the plane of the struck
 * face, centred on the 7:3 point of the section (the grid is laid so the strike sits on its seventh division). Blocks go
 * through TerrainChange (claims, config mode); the shrapnel is drawn as real block models thrown out of the wall.
 * Cutscene: the grid and the line appear when the cast starts (before the cinematic's impact), the wall breaks at it.
 */
final class Collapse implements MoveExecutor {
    private BlockHitResult hit;
    private boolean struck;

    @Nullable
    static BlockHitResult aim(LivingEntity c, Vec3 look, float range) {
        Vec3 from = c.getEyePosition();
        BlockHitResult r = c.level().clip(new ClipContext(from, from.add(look.normalize().scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c));
        return r.getType() == HitResult.Type.BLOCK ? r : null;
    }

    @Override
    public CastPipeline.Reject precheck(ServerPlayer caster, MoveDef move) {
        Params p = new Params(move);
        hit = aim(caster, caster.getLookAngle(), p.f("range", 6f));
        if (hit == null) {
            caster.displayClientMessage(Component.translatable("jjkcraft.ratio.no_wall"), true);
            return CastPipeline.Reject.NEEDS;
        }
        // the 7:3 grid goes up on the wall now, ahead of the cinematic's impact
        ServerLevel l = (ServerLevel) caster.level();
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        SpellFx fx = SpellFx.create(l, RaFx.WALL, "ratio", hit.getLocation().add(n.scale(0.02)));
        fx.setOwner(caster);
        fx.setDir(n);
        fx.setSize(p.f("section", 7f));
        fx.setLife(70);
        l.addFreshEntity(fx);
        Owned.add(caster.getUUID(), fx);
        return CastPipeline.Reject.NONE;
    }

    @Override
    public void start(Ctx ctx) {
        if (hit == null) hit = aim(ctx.caster(), ctx.look(), ctx.f("range"));
    }

    @Override
    public boolean tick(Ctx ctx) {
        if (struck || hit == null) return false;
        if (!ctx.inCinematic() && !ctx.pastContact()) return true;
        struck = true;
        strike(ctx);
        return false;
    }

    /** Two unit axes spanning the face plane: u horizontal along the wall (or x for floors), v up the wall (or z). */
    static Direction[] axes(Direction n) {
        return switch (n.getAxis()) {
            case X -> new Direction[]{Direction.SOUTH, Direction.UP};
            case Z -> new Direction[]{Direction.EAST, Direction.UP};
            case Y -> new Direction[]{Direction.EAST, Direction.SOUTH};
        };
    }

    /** The section's blocks: the struck block sits at the 7:3 point (seventh division up / across) of the section. */
    static List<BlockPos> section(BlockHitResult hit, int size, int depth) {
        Direction n = hit.getDirection();
        Direction[] ax = axes(n);
        int lo = -(int) Math.round(size * 0.7 - 0.5), hi = lo + size - 1; // -4..2 for 7: the strike 70% of the way up
        int ulo = -(size / 2), uhi = ulo + size - 1;
        List<BlockPos> out = new ArrayList<>();
        BlockPos c = hit.getBlockPos();
        for (int d = 0; d < depth; d++)
            for (int i = ulo; i <= uhi; i++)
                for (int j = lo; j <= hi; j++)
                    out.add(c.relative(ax[0], i).relative(ax[1], j).relative(n.getOpposite(), d));
        return out;
    }

    private void strike(Ctx ctx) {
        ServerLevel l = ctx.level();
        LivingEntity c = ctx.caster();
        int size = ctx.i("section"), depth = ctx.i("depth");
        float maxHard = ctx.f("max_hardness");
        Vec3 n = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
        Vec3 at = hit.getLocation();
        List<BlockPos> blocks = section(hit, size, depth);
        List<BlockPos> breakable = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();
        for (BlockPos b : blocks) {
            BlockState s = l.getBlockState(b);
            if (s.isAir() || !TerrainChange.changeable(l, b, s, c, maxHard)) continue;
            breakable.add(b);
            states.add(s);
        }
        TerrainChange.Mode mode = TerrainChange.Mode.config();
        int changed = TerrainChange.apply(l, breakable, mode, c, maxHard);
        // shrapnel: the nearest blocks to the strike first, real block models flung out of the face and falling
        RandomSource r = ctx.random();
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < breakable.size(); i++) order.add(i);
        order.sort(Comparator.comparingDouble(i -> Vec3.atCenterOf(breakable.get(i)).distanceToSqr(at)));
        int max = changed > 0 ? Math.min(ctx.i("shrapnel_max"), order.size()) : Math.min(10, order.size());
        for (int k = 0; k < max; k++) {
            BlockPos b = breakable.get(order.get(k));
            Vec3 from = Vec3.atCenterOf(b);
            Vec3 away = from.subtract(at);
            Vec3 lateral = away.subtract(n.scale(away.dot(n)));
            Vec3 v = n.scale(0.18 + r.nextDouble() * 0.22).add(lateral.scale(0.05 + r.nextDouble() * 0.04))
                    .add((r.nextDouble() - 0.5) * 0.08, 0.12 + r.nextDouble() * 0.2, (r.nextDouble() - 0.5) * 0.08);
            SpellFx fx = ctx.fx(RaFx.SHRAPNEL).at(from).style(Block.getId(states.get(order.get(k))))
                    .target(v).size(changed > 0 ? 0.55f + r.nextFloat() * 0.35f : 0.35f).life(34 + r.nextInt(14)).spawn();
            fx.setDeltaMovement(Vec3.ZERO);
        }
        // everyone in front of the face
        Direction[] ax = axes(hit.getDirection());
        Vec3 u = Vec3.atLowerCornerOf(ax[0].getNormal()), v = Vec3.atLowerCornerOf(ax[1].getNormal());
        double half = size / 2.0 + 0.5, out = ctx.f("reach_out");
        AABB box = new AABB(at, at).inflate(Math.abs(u.x) * half + Math.abs(v.x) * half + Math.abs(n.x) * 0.5,
                Math.abs(u.y) * half + Math.abs(v.y) * half + Math.abs(n.y) * 0.5,
                Math.abs(u.z) * half + Math.abs(v.z) * half + Math.abs(n.z) * 0.5).expandTowards(n.scale(out));
        for (LivingEntity t : l.getEntitiesOfClass(LivingEntity.class, box, e -> e != c && e.isAlive() && !e.isSpectator())) {
            ctx.hit(t, ctx.f("damage"));
            Fx.knock(t, n.add(0, 0.3, 0), 0.6);
        }
        ctx.sound("impact", at, 1.6f, 0.85f);
        ctx.sound("travel", at, 1.0f, 0.9f);
    }

    @Override
    public List<Entity> previewTargets(Ctx ctx) {
        if (hit == null) return List.of();
        Vec3 at = hit.getLocation();
        List<Entity> out = new ArrayList<>();
        for (LivingEntity t : ctx.around(at, ctx.f("reach_out") + 2)) out.add(t);
        return out;
    }
}
