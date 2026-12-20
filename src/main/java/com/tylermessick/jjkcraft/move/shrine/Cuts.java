package com.tylermessick.jjkcraft.move.shrine;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.TerrainChange;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Server helpers every Shrine cut shares: who a cut meets, which blocks it severs, and the fx it leaves. */
public final class Cuts {
    private Cuts() {}

    /** Living entities a cut meets (not the caster), nearest first along the cut. */
    public static List<LivingEntity> meets(ServerLevel level, Sr.Cut c, double thick, Entity exclude) {
        Vec3 a = c.at(-c.halfW(), c.t0()), b = c.at(c.halfW(), c.t0()), d = c.at(-c.halfW(), c.t1()), e = c.at(c.halfW(), c.t1());
        AABB box = new AABB(a, b).minmax(new AABB(d, e)).inflate(thick + 1);
        List<LivingEntity> out = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, box,
                x -> x != exclude && x.isAlive() && !x.isSpectator() && c.hits(x, thick)));
        out.sort((x, y) -> Double.compare(x.position().subtract(c.o()).dot(c.f()), y.position().subtract(c.o()).dot(c.f())));
        return out;
    }

    /**
     * Soft blocks a cut severs outright: plants, leaves, glass, wool, snow, carpets and anything without a full
     * collision box up to {@code maxHard}. Ground blocks are not taken; the cut is carved into them as a groove.
     */
    public static boolean soft(ServerLevel level, BlockPos p, BlockState s, float maxHard) {
        if (s.isAir()) return false;
        float h = s.getDestroySpeed(level, p);
        if (h < 0 || h > maxHard) return false;
        if (s.is(BlockTags.LEAVES) || s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS) || s.is(BlockTags.FLOWERS)
                || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.CROPS) || s.getSoundType() == SoundType.GLASS) return true;
        return !s.isCollisionShapeFullBlock(level, p);
    }

    /** Severs the soft blocks of a cut (temporary per the server's terrain mode). Returns how many went. */
    public static int severSoft(Ctx ctx, Sr.Cut c, float maxHard, int cap) {
        ServerLevel level = ctx.level();
        List<BlockPos> go = new ArrayList<>();
        for (BlockPos p : c.blocks(cap * 4)) {
            if (go.size() >= cap) break;
            if (soft(level, p, level.getBlockState(p), maxHard)) go.add(p);
        }
        return go.isEmpty() ? 0 : TerrainChange.apply(level, go, TerrainChange.Mode.config(), ctx.caster(), maxHard);
    }

    public static int sever(ServerLevel level, Collection<BlockPos> blocks, Entity cause, float maxHard) {
        return blocks.isEmpty() ? 0 : TerrainChange.apply(level, blocks, TerrainChange.Mode.config(), cause, maxHard);
    }

    /** The cut's fx: its 1-frame line and the grooves it carves where it meets the terrain. */
    public static SpellFx cutFx(Ctx ctx, Sr.Cut c, float roll, int flags, int life) {
        return ctx.fx(Sr.CUT).at(c.o()).dir(c.f()).size((float) c.halfW()).len((float) c.t1()).style(Sr.style(roll, flags))
                .target(new Vec3(c.t0(), 0, 0)).life(life).spawn();
    }

    /** The wound across a body the cut went through. */
    public static SpellFx bodyCut(Ctx ctx, LivingEntity e, Vec3 dir, float roll, int flags, int life) {
        return ctx.fx(Sr.BODY_CUT).follow(e).dir(dir).size(Math.max(0.6f, e.getBbWidth())).len(e.getBbHeight())
                .style(Sr.style(roll, flags)).life(life).spawn();
    }
}
