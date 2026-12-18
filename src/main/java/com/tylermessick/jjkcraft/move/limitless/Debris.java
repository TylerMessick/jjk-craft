package com.tylermessick.jjkcraft.move.limitless;

import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.Owned;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Block debris as a SpellFx ("lm_debris"): the client draws the real block model, scaled, moving on a path it
 * computes from the shape's data, so the server sends one spawn and nothing per tick. style = block state id,
 * len = path mode, size = block scale, target = orbit centre (ORBIT, COLUMN) or launch velocity (FLING, SKID).
 */
final class Debris {
    private Debris() {}

    /** Spirals in and orbits a point in tilted planes (Blue). */
    static final int ORBIT = 0;
    /** Churns round a vertical axis, rising into a band below the centre (Maximum Blue). */
    static final int COLUMN = 1;
    /** Thrown: ballistic arc, tumbling, dissolving in red sparks (Red). */
    static final int FLING = 2;
    /** Thrown like FLING, dissolving in violet noise (Hollow Purple). */
    static final int FLING_PURPLE = 3;
    /** Kicked up off the ground: a low hop, then skidding out along the terrain under drag (Red's impact). */
    static final int SKID = 4;

    static SpellFx spawn(ServerLevel level, LivingEntity owner, BlockPos from, BlockState state, int mode, Vec3 target,
                         float scale, int life) {
        SpellFx fx = SpellFx.create(level, "lm_debris", "limitless", Vec3.atCenterOf(from));
        fx.setOwner(owner);
        fx.setStyle(Block.getId(state));
        fx.setLen(mode);
        fx.setSize(scale);
        fx.setLife(life);
        fx.setTarget(target);
        level.addFreshEntity(fx);
        return Owned.add(owner.getUUID(), fx);
    }
}
