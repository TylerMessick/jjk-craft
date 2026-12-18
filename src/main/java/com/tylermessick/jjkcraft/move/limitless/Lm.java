package com.tylermessick.jjkcraft.move.limitless;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Small shared helpers for the Limitless executors: the caster's body frame (where the hands are in the cast clips,
 * from tools/anim/clips.py), loose-block tests and a safe landing search.
 */
final class Lm {
    private Lm() {}

    /** Flat forward of a look direction (unit, y = 0). */
    static Vec3 fwd(Vec3 look) {
        Vec3 f = new Vec3(look.x, 0, look.z);
        return f.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : f.normalize();
    }

    /** The character's right for a flat forward (facing +Z, the right hand is toward -X). */
    static Vec3 right(Vec3 fwd) {
        return new Vec3(-fwd.z, 0, fwd.x);
    }

    /** A point in the caster's body frame: {@code r} blocks to its right, {@code up} above its feet, {@code f} forward. */
    static Vec3 body(Entity e, Vec3 look, double r, double up, double f) {
        Vec3 fw = fwd(look), rt = right(fw);
        return e.position().add(rt.scale(r)).add(0, up * scale(e), 0).add(fw.scale(f));
    }

    static float scale(Entity e) {
        return e instanceof LivingEntity le ? le.getScale() : 1f;
    }

    /**
     * "Loose" terrain Blue may lift: soil, sand, gravel, snow, leaves, plants (anything shovel-mineable or
     * replaceable), up to {@code maxHardness}.
     */
    static boolean loose(ServerLevel level, BlockPos pos, BlockState s, float maxHardness) {
        if (s.isAir() || !s.getFluidState().isEmpty()) return false;
        float h = s.getDestroySpeed(level, pos);
        if (h < 0 || h > maxHardness) return false;
        return s.is(BlockTags.MINEABLE_WITH_SHOVEL) || s.is(BlockTags.LEAVES) || s.canBeReplaced()
                || s.is(BlockTags.FLOWERS) || s.is(BlockTags.SAPLINGS) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND);
    }

    /**
     * Where an entity can stand near {@code wanted} (feet position): free of blocks, with ground no more than
     * {@code maxDrop} below. Tries the spot, a little up and down, then walks back toward {@code from}. Null if none.
     */
    static Vec3 safeSpot(ServerLevel level, Entity e, Vec3 from, Vec3 wanted, double maxDrop) {
        Vec3 back = from.subtract(wanted);
        double len = back.length();
        Vec3 step = len < 1e-4 ? Vec3.ZERO : back.scale(1 / len);
        for (double d = 0; d <= len; d += 0.5) {
            Vec3 c = wanted.add(step.scale(d));
            for (double dy : new double[]{0, 0.5, 1, 1.5, -0.5, -1, 2, -1.5}) {
                Vec3 p = new Vec3(c.x, Math.floor(c.y + dy) + 0.0, c.z);
                Vec3 landed = land(level, e, p, maxDrop);
                if (landed != null) return landed;
            }
        }
        return null;
    }

    /** Drops {@code p} onto the ground below if the box fits all the way; null if it does not fit or no ground. */
    private static Vec3 land(ServerLevel level, Entity e, Vec3 p, double maxDrop) {
        AABB box = e.getDimensions(e.getPose()).makeBoundingBox(p);
        if (!level.noCollision(e, box)) return null;
        for (double dy = 0; dy <= maxDrop; dy += 0.25) {
            AABB down = box.move(0, -dy - 0.05, 0);
            if (!level.noCollision(e, down)) {
                // settle exactly on the block below
                double y = p.y - dy;
                BlockPos below = BlockPos.containing(p.x, y - 0.05, p.z);
                var shape = level.getBlockState(below).getCollisionShape(level, below);
                if (!shape.isEmpty()) y = below.getY() + shape.max(net.minecraft.core.Direction.Axis.Y);
                Vec3 out = new Vec3(p.x, y, p.z);
                return level.noCollision(e, e.getDimensions(e.getPose()).makeBoundingBox(out)) ? out : new Vec3(p.x, p.y - dy, p.z);
            }
        }
        return null;
    }
}
