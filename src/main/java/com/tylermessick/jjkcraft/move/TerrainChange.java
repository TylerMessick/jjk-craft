package com.tylermessick.jjkcraft.move;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.config.JjkConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Every technique block change goes through here (Build spec section 7): TerrainChange.apply(level, blocks, mode) with
 * mode OFF (nothing changes), TEMPORARY (the original blocks come back after {@link #RESTORE_T}) or PERMANENT.
 * {@link Mode#config()} reads technique_block_damage. Each block is checked first: unbreakable blocks, block entities
 * (no container dupes or lost items), spawn protection / adventure rules for the cause, and land claims.
 *
 * <p>Restore only puts a block back if nothing else changed it since (a player's block placed in a tunnel stays).
 * Pending restores are applied at once when the server stops, so a temporary change is never left behind.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class TerrainChange {
    private TerrainChange() {}

    public static final int RESTORE_T = 1200;

    public enum Mode {
        OFF, TEMPORARY, PERMANENT;

        /** The server's technique_block_damage setting. */
        public static Mode config() {
            String v = JjkConfig.SERVER_SPEC.isLoaded() ? JjkConfig.TECHNIQUE_BLOCK_DAMAGE.get() : "temporary";
            return switch (v) {
                case "off" -> OFF;
                case "permanent" -> PERMANENT;
                default -> TEMPORARY;
            };
        }
    }

    private record Pending(BlockState original, BlockState placed, long restoreAt) {}

    private static final Map<GlobalPos, Pending> PENDING = new LinkedHashMap<>();

    /** Erases {@code blocks} (sets them to air) under {@code mode}. Returns how many changed. */
    public static int apply(ServerLevel level, Collection<BlockPos> blocks, Mode mode) {
        return apply(level, blocks, mode, null, Float.MAX_VALUE);
    }

    /** Erases blocks of destroy hardness up to {@code maxHardness} that {@code cause} may change. */
    public static int apply(ServerLevel level, Collection<BlockPos> blocks, Mode mode, @Nullable Entity cause, float maxHardness) {
        Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
        for (BlockPos p : blocks) changes.put(p, Blocks.AIR.defaultBlockState());
        return set(level, changes, mode, cause, maxHardness);
    }

    /** Replaces blocks with the given states (water floods, ice, craters). Returns how many changed. */
    public static int set(ServerLevel level, Map<BlockPos, BlockState> changes, Mode mode, @Nullable Entity cause, float maxHardness) {
        if (mode == Mode.OFF) return 0;
        long now = level.getGameTime();
        int n = 0;
        for (Map.Entry<BlockPos, BlockState> e : changes.entrySet()) {
            BlockPos pos = e.getKey().immutable();
            BlockState to = e.getValue();
            BlockState from = level.getBlockState(pos);
            if (from == to || !level.isLoaded(pos)) continue;
            if (!changeable(level, pos, from, cause, maxHardness)) continue;
            if (!level.setBlock(pos, to, Block.UPDATE_ALL)) continue;
            n++;
            if (mode == Mode.TEMPORARY) {
                GlobalPos g = GlobalPos.of(level.dimension(), pos);
                Pending old = PENDING.get(g);
                // keep the very first original if this block was already changed by another technique
                PENDING.put(g, new Pending(old != null ? old.original() : from, to, now + RESTORE_T));
            }
        }
        return n;
    }

    /** True if a technique may change this block. */
    public static boolean changeable(ServerLevel level, BlockPos pos, BlockState state, @Nullable Entity cause, float maxHardness) {
        float hard = state.getDestroySpeed(level, pos);
        if (hard < 0 || hard > maxHardness) return false;
        if (state.hasBlockEntity()) return false;
        if (!Claims.canModify(level, pos, cause)) return false;
        return true;
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post e) {
        if (PENDING.isEmpty()) return;
        MinecraftServer server = e.getServer();
        Iterator<Map.Entry<GlobalPos, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<GlobalPos, Pending> en = it.next();
            ServerLevel level = server.getLevel(en.getKey().dimension());
            if (level == null) {
                it.remove();
                continue;
            }
            if (level.getGameTime() < en.getValue().restoreAt()) continue;
            restore(level, en.getKey().pos(), en.getValue());
            it.remove();
        }
    }

    private static void restore(ServerLevel level, BlockPos pos, Pending p) {
        if (level.getBlockState(pos) == p.placed()) level.setBlock(pos, p.original(), Block.UPDATE_ALL);
    }

    /** Puts every pending temporary change back now. */
    public static void restoreAll(MinecraftServer server) {
        for (Map.Entry<GlobalPos, Pending> en : PENDING.entrySet()) {
            ServerLevel level = server.getLevel(en.getKey().dimension());
            if (level != null) restore(level, en.getKey().pos(), en.getValue());
        }
        PENDING.clear();
    }

    public static int pending() {
        return PENDING.size();
    }

    @SubscribeEvent
    static void onStopping(ServerStoppingEvent e) {
        restoreAll(e.getServer());
    }

    /**
     * Land-claim checks (FTB Chunks, Open Parties and Claims). Until their API hooks land (M8) this is a safe stub:
     * with no claim mod loaded every block is open; with one loaded, techniques change no blocks at all, so a claim can
     * never be griefed. Players also need build rights there (spawn protection, adventure mode).
     */
    public static final class Claims {
        private Claims() {}

        public static boolean claimModLoaded() {
            ModList ml = ModList.get();
            return ml != null && (ml.isLoaded("ftbchunks") || ml.isLoaded("openpartiesandclaims"));
        }

        public static boolean canModify(ServerLevel level, BlockPos pos, @Nullable Entity cause) {
            if (claimModLoaded()) return false;
            if (cause instanceof ServerPlayer sp) {
                if (!sp.mayBuild()) return false;
                if (!level.mayInteract(sp, pos)) return false;
            }
            return level.getWorldBorder().isWithinBounds(pos);
        }
    }
}
