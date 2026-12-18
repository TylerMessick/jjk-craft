package com.tylermessick.jjkcraft.item;

import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Places a training dummy on the clicked face, facing the player. */
public class TrainingDummyItem extends Item {
    public TrainingDummyItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
        TrainingDummy d = ModRegistries.TRAINING_DUMMY.get().create(level);
        if (d == null) return InteractionResult.FAIL;
        float yaw = ctx.getPlayer() == null ? 0 : ctx.getPlayer().getYRot() + 180f;
        d.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0);
        d.setYHeadRot(yaw);
        d.setYBodyRot(yaw);
        d.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.SPAWN_EGG, null);
        level.addFreshEntity(d);
        if (ctx.getPlayer() == null || !ctx.getPlayer().getAbilities().instabuild) ctx.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
