package com.tylermessick.jjkcraft.hub.detention;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Vector3f;

/**
 * The Detention Center's veil: the dark membrane filling its doorway (and the hall's way out inside). Walking into it
 * crosses into the pocket interior, or back out.
 */
public class DetentionGateBlock extends Block {
    public static final MapCodec<DetentionGateBlock> CODEC = simpleCodec(DetentionGateBlock::new);

    public DetentionGateBlock(Properties p) {
        super(p);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return Block.box(0, 0, 6, 16, 16, 10);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return Shapes.empty();
    }

    @Override
    protected void entityInside(BlockState s, Level level, BlockPos pos, Entity e) {
        if (level.isClientSide || !(e instanceof ServerPlayer p) || p.isOnPortalCooldown() || p.isPassenger()) return;
        Detention.cross(p, pos);
    }

    @Override
    public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource r) {
        if (r.nextInt(3) != 0) return;
        level.addParticle(new DustParticleOptions(new Vector3f(0.45f, 0.04f, 0.08f), 1.2f),
                pos.getX() + r.nextDouble(), pos.getY() + r.nextDouble(), pos.getZ() + 0.5 + (r.nextDouble() - 0.5) * 0.3, 0, 0.01, 0);
    }
}
