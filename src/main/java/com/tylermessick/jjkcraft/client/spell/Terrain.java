package com.tylermessick.jjkcraft.client.spell;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client ground sampling for terrain-hugging shapes (Build spec section 8): the top of the first block with a
 * collision shape at or below a point, cached per shape and column so a trail samples each column once.
 */
public final class Terrain {
    private Terrain() {}

    private static final int MAX = 8192;
    private static final Map<Long, Float> CACHE = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Float> e) {
            return size() > MAX;
        }
    };

    /** Ground height under (x, z), searching down from {@code nearY + 1.5} (up to 16 blocks); nearY if none. */
    public static float groundY(int shapeId, double x, double z, double nearY) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        long key = ((long) shapeId << 40) ^ ((long) (bx & 0xFFFFF) << 20) ^ (bz & 0xFFFFF);
        Float c = CACHE.get(key);
        if (c != null) return c;
        float y = sample(Minecraft.getInstance().level, bx, bz, nearY);
        CACHE.put(key, y);
        return y;
    }

    /** Height above the ground at (x, z): what a ground shape adds to its local y to hug the surface. */
    public static float dy(int shapeId, double x, double z, double nearY) {
        return groundY(shapeId, x, z, nearY) - (float) nearY;
    }

    static float sample(Level level, int x, int z, double nearY) {
        if (level == null) return (float) nearY;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, (int) Math.floor(nearY + 1.5), z);
        for (int i = 0; i < 18; i++) {
            BlockPos below = m.below();
            var shape = level.getBlockState(below).getCollisionShape(level, below);
            if (!shape.isEmpty()) return (float) (below.getY() + shape.max(Direction.Axis.Y));
            m.move(0, -1, 0);
        }
        return (float) nearY;
    }

    public static void clear() {
        CACHE.clear();
    }
}
