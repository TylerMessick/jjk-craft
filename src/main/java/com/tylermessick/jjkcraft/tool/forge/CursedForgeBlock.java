package com.tylermessick.jjkcraft.tool.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The forge block: a squat soot-black hearth with an anvil top, violet cursed fire in its mouth. Use opens the forge. */
public class CursedForgeBlock extends HorizontalDirectionalBlock {
    public static final com.mojang.serialization.MapCodec<CursedForgeBlock> CODEC = simpleCodec(CursedForgeBlock::new);
    static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 11, 16), Block.box(2, 11, 3, 14, 15, 13));

    public CursedForgeBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected com.mojang.serialization.MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player p, BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        p.openMenu(new SimpleMenuProvider((id, inv, pl) -> new ForgeMenu(id, inv, ContainerLevelAccess.create(level, pos)),
                Component.translatable("block.jjkcraft.cursed_forge")));
        return InteractionResult.CONSUME;
    }

    @Override
    public void animateTick(BlockState s, Level level, BlockPos pos, RandomSource r) {
        Direction f = s.getValue(FACING);
        double x = pos.getX() + 0.5 + f.getStepX() * 0.52, z = pos.getZ() + 0.5 + f.getStepZ() * 0.52;
        for (int i = 0; i < 2; i++) {
            double side = (r.nextDouble() - 0.5) * 0.5;
            level.addParticle(ParticleTypes.SOUL_FIRE_FLAME, x + f.getStepZ() * side, pos.getY() + 0.25 + r.nextDouble() * 0.2,
                    z + f.getStepX() * side, 0, 0.012, 0);
        }
        if (r.nextInt(4) == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 0, 0.03, 0);
    }
}
