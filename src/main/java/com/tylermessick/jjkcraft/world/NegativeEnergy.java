package com.tylermessick.jjkcraft.world;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

/**
 * The Negative Energy map (Design tab, Curses, bosses and world gen): every chunk holds a value 0..100, worked out
 * from its saved inputs ({@link ChunkNegativeEnergy}) whenever it is read:
 * <pre>
 *   value = villagers x1 + deaths (+10 each, fading over 3 days) + night (+15) + cursed structures (+40 near them)
 *           - exorcisms (relief by curse grade, fading over 3 days), clamped to 0..100
 * </pre>
 * Spawn grade follows the value ({@link com.tylermessick.jjkcraft.entity.curse.CurseGrades#band}). Structures are
 * registered by whoever places them with {@link #addSource}; deaths come from {@link WorldEvents}; exorcisms from
 * {@link Exorcism}. /jjk ne reads, pins and clears it; the F3 screen shows the value under the player.
 */
public final class NegativeEnergy {
    private NegativeEnergy() {}

    public static final int MAX = 100, PER_VILLAGER = 1, PER_DEATH = 10, NIGHT = 15, STRUCTURE = 40;
    /** Deaths and exorcisms fade to nothing over 3 days. */
    public static final long DECAY_T = 3 * 24000L;
    /** Villagers are recounted at most this often per chunk when the value is read. */
    public static final long RECOUNT_T = 200;
    /** Relief from exorcising a curse, by its grade index (Grade 4 .. Special). */
    private static final float[] RELIEF = {4, 6, 10, 12, 16, 30};
    /** Relief never takes more than this off a chunk. */
    public static final float MAX_RELIEF = 80;
    /** Structure sources fall off linearly over this many blocks past their radius. */
    public static final int SOURCE_FALLOFF = 16;

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, JjkCraft.MOD_ID);
    public static final Supplier<AttachmentType<ChunkNegativeEnergy>> CHUNK = ATTACHMENTS.register("negative_energy",
            () -> AttachmentType.serializable(() -> new ChunkNegativeEnergy()).build());

    /** The value and its parts (each part already rounded). */
    public record Breakdown(int value, int villagers, int deaths, int night, int structures, int relief, boolean pinned) {}

    public static float reliefFor(int gradeIndex) {
        return RELIEF[Mth.clamp(gradeIndex, 0, 5)];
    }

    public static int value(ServerLevel level, BlockPos pos) {
        return breakdown(level, pos).value();
    }

    public static Breakdown breakdown(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return new Breakdown(night(level), 0, 0, night(level), 0, 0, false);
        LevelChunk chunk = level.getChunkAt(pos);
        ChunkNegativeEnergy d = chunk.getData(CHUNK);
        long now = level.getGameTime();
        if (d.pinned >= 0) {
            int v = Math.round(Mth.clamp(d.pinned, 0, MAX));
            return new Breakdown(v, 0, 0, 0, 0, 0, true);
        }
        if (now - d.villagersAt >= RECOUNT_T || d.villagersAt > now) count(level, chunk, d);
        int vil = d.villagers * PER_VILLAGER;
        int dead = Math.round(ChunkNegativeEnergy.fading(d.deaths, now));
        int nt = night(level);
        int st = structures(level, chunk.getPos());
        int rel = Math.round(Math.min(MAX_RELIEF, ChunkNegativeEnergy.fading(d.relief, now)));
        // exorcisms take off what villagers, deaths and night add, but never wear a cursed structure's (or an open
        // mission's) source away: its area keeps spawning its grade until the source itself goes
        int v = Mth.clamp(Math.max(st, vil + dead + nt + st - rel), 0, MAX);
        return new Breakdown(v, vil, dead, nt, st, rel, false);
    }

    /** +15 at night in a dimension with a day cycle (the overworld). */
    public static int night(ServerLevel level) {
        return isNight(level) ? NIGHT : 0;
    }

    public static boolean isNight(ServerLevel level) {
        return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime() && level.isNight();
    }

    /** Counts the villagers in this chunk now (also done lazily every 10 s when the value is read). */
    public static int recount(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        ChunkNegativeEnergy d = chunk.getData(CHUNK);
        count(level, chunk, d);
        return d.villagers;
    }

    private static void count(ServerLevel level, LevelChunk chunk, ChunkNegativeEnergy d) {
        ChunkPos cp = chunk.getPos();
        AABB box = new AABB(cp.getMinBlockX(), level.getMinBuildHeight(), cp.getMinBlockZ(),
                cp.getMaxBlockX() + 1, level.getMaxBuildHeight(), cp.getMaxBlockZ() + 1);
        int n = Math.min(MAX, level.getEntitiesOfClass(Villager.class, box, v -> v.isAlive()).size());
        d.villagersAt = level.getGameTime();
        if (n != d.villagers) {
            d.villagers = n;
            chunk.setUnsaved(true);
        }
    }

    /** A player or villager died here: +10, fading over 3 days. */
    public static void addDeath(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        ChunkNegativeEnergy d = chunk.getData(CHUNK);
        if (d.pinned >= 0) d.pinned = Math.min(MAX, d.pinned + PER_DEATH);
        else d.add(d.deaths, level.getGameTime(), PER_DEATH);
        chunk.setUnsaved(true);
    }

    /** A curse of this grade index was exorcised here: the chunk's value drops (relief fades back over 3 days). */
    public static void exorcise(ServerLevel level, BlockPos pos, int gradeIndex) {
        if (!level.hasChunkAt(pos)) return;
        LevelChunk chunk = level.getChunkAt(pos);
        ChunkNegativeEnergy d = chunk.getData(CHUNK);
        float r = reliefFor(gradeIndex);
        if (d.pinned >= 0) d.pinned = Math.max(0, d.pinned - r);
        else d.add(d.relief, level.getGameTime(), r);
        chunk.setUnsaved(true);
    }

    /** Pins the chunk's value (debug, smoke, tests). */
    public static void pin(ServerLevel level, BlockPos pos, int value) {
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(CHUNK).pinned = Mth.clamp(value, 0, MAX);
        chunk.setUnsaved(true);
    }

    /** Unpins and forgets the chunk's deaths and exorcisms. */
    public static void clear(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        ChunkNegativeEnergy d = chunk.getData(CHUNK);
        d.pinned = -1;
        d.deaths.clear();
        d.relief.clear();
        d.villagersAt = Long.MIN_VALUE;
        chunk.setUnsaved(true);
    }

    // ---------------------------------------------------------------- cursed structures

    /**
     * Registers a Negative Energy source, e.g. a cursed structure: chunks whose centre is within {@code radius}
     * blocks get +{@code amount} (use {@link #STRUCTURE}, 40), fading to 0 over 16 more blocks. Sources do not stack:
     * a chunk takes its strongest. Replaces an earlier source at the same position. Saved with the dimension.
     */
    public static void addSource(ServerLevel level, BlockPos pos, int radius, int amount) {
        WorldCurseData w = WorldCurseData.get(level);
        w.sources.removeIf(s -> s.pos().equals(pos));
        w.sources.add(new WorldCurseData.Source(pos.immutable(), Math.max(0, radius), Mth.clamp(amount, 0, MAX)));
        w.setDirty();
    }

    public static boolean removeSource(ServerLevel level, BlockPos pos) {
        WorldCurseData w = WorldCurseData.get(level);
        boolean r = w.sources.removeIf(s -> s.pos().equals(pos));
        if (r) w.setDirty();
        return r;
    }

    public static int structures(ServerLevel level, ChunkPos cp) {
        WorldCurseData w = WorldCurseData.get(level);
        if (w.sources.isEmpty()) return 0;
        double cx = cp.getMiddleBlockX() + 0.5, cz = cp.getMiddleBlockZ() + 0.5;
        float best = 0;
        for (WorldCurseData.Source s : w.sources) {
            double dx = s.pos().getX() + 0.5 - cx, dz = s.pos().getZ() + 0.5 - cz;
            double d = Math.sqrt(dx * dx + dz * dz);
            float f = d <= s.radius() ? 1f : (float) Math.max(0, 1 - (d - s.radius()) / SOURCE_FALLOFF);
            best = Math.max(best, s.amount() * f);
        }
        return Math.round(best);
    }
}
