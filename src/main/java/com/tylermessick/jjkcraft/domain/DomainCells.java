package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * Instance cells in jjkcraft:domain: cell i is centred on x = 10,000 * (i + 1), z = 0, at the cast site's own height,
 * so a copied sphere keeps its world y. A cell is taken at CASTING (the terrain copy runs across the 12-tick cast),
 * released at COLLAPSE and wiped clean over the next ticks before it can be reused. Dirty cells are remembered in
 * the overworld's saved data, so cells left by a crash are wiped on the next start.
 * <p>
 * Without the dimension (the GameTest server builds its world from the flat preset alone) cells go into the cast
 * level itself at y 200, far out on x; that keeps tests and the copy/return logic on the same code path.
 */
public final class DomainCells {
    private DomainCells() {}

    public static final ResourceKey<Level> DOMAIN_LEVEL = ResourceKey.create(Registries.DIMENSION, JjkCraft.id("domain"));
    public static final int SPACING = 10_000;
    /** Margin around the sphere that the wipe also clears (blocks placed against the inner shell). */
    static final int MARGIN = 3;
    private static final int FALLBACK_Y = 200;
    /** Copy and wipe budget per tick, in blocks looked at. */
    private static final int COPY_BUDGET = 40_000, WIPE_SECTIONS = 24;

    public static final class Cell {
        public final int index;
        public final ServerLevel level;
        public final BlockPos origin;
        final int radius;
        boolean busy, wiping, entitiesCleared;
        final List<Long> forced = new ArrayList<>();
        // wipe progress: the section positions left to clear
        List<SectionPos> toWipe;

        Cell(int index, ServerLevel level, BlockPos origin, int radius) {
            this.index = index; this.level = level; this.origin = origin; this.radius = radius;
        }

        public AABB box() {
            int r = radius + MARGIN;
            return new AABB(origin.getX() - r, origin.getY() - r, origin.getZ() - r, origin.getX() + r + 1, origin.getY() + r + 1, origin.getZ() + r + 1);
        }

        public boolean wiping() {
            return wiping;
        }
    }

    private static final Map<Integer, Cell> CELLS = new HashMap<>();
    private static boolean warnedFallback;

    /** The level cells live in: jjkcraft:domain, or {@code castLevel} when the dimension is missing. */
    public static ServerLevel levelFor(ServerLevel castLevel) {
        ServerLevel d = castLevel.getServer().getLevel(DOMAIN_LEVEL);
        if (d != null) return d;
        if (!warnedFallback) {
            warnedFallback = true;
            JjkCraft.LOG.warn("dimension jjkcraft:domain is not loaded; domain cells go into {} at y {}", castLevel.dimension().location(), FALLBACK_Y);
        }
        return castLevel;
    }

    public static boolean isDomainLevel(Level l) {
        return l.dimension() == DOMAIN_LEVEL;
    }

    /** Takes the lowest free cell (not busy, not being wiped) for a sphere of {@code radius} cast at {@code center}. */
    public static Cell allocate(ServerLevel castLevel, BlockPos center, int radius) {
        ServerLevel level = levelFor(castLevel);
        boolean fallback = level == castLevel;
        int y = fallback ? FALLBACK_Y : Math.max(level.getMinBuildHeight() + radius + MARGIN + 1,
                Math.min(level.getMaxBuildHeight() - radius - MARGIN - 2, center.getY()));
        for (int i = 0; ; i++) {
            Cell c = CELLS.get(i);
            if (c != null && c.level == level && (c.busy || c.wiping)) continue;
            Cell n = new Cell(i, level, new BlockPos(SPACING * (i + 1), y, 0), radius);
            n.busy = true;
            CELLS.put(i, n);
            forceChunks(n, true);
            if (!fallback) Dirty.get(level.getServer()).mark(i, n.radius);
            return n;
        }
    }

    private static void forceChunks(Cell c, boolean on) {
        int r = c.radius + MARGIN;
        int x0 = (c.origin.getX() - r) >> 4, x1 = (c.origin.getX() + r) >> 4, z0 = (c.origin.getZ() - r) >> 4, z1 = (c.origin.getZ() + r) >> 4;
        if (on) {
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    c.level.setChunkForced(x, z, true);
                    c.forced.add(((long) x << 32) | (z & 0xffffffffL));
                }
        } else {
            for (long k : c.forced) c.level.setChunkForced((int) (k >> 32), (int) k, false);
            c.forced.clear();
        }
    }

    // ---------------------------------------------------------------- terrain copy

    /** Copies the blocks of a sphere from the world into a cell, a few y-slices per tick. */
    public static final class Copy {
        final ServerLevel from;
        final BlockPos src;
        final Cell cell;
        final int r;
        int dy;
        public int copied;

        Copy(ServerLevel from, BlockPos src, Cell cell, int r) {
            this.from = from; this.src = src; this.cell = cell; this.r = r; this.dy = -r;
        }

        public boolean done() {
            return dy > r;
        }

        /** Copies about {@code budget} positions; returns true when the sphere is done. */
        public boolean step(int budget) {
            HolderLookup.Provider reg = from.registryAccess();
            BlockPos.MutableBlockPos s = new BlockPos.MutableBlockPos(), d = new BlockPos.MutableBlockPos();
            int r2 = r * r;
            while (dy <= r && budget > 0) {
                int ry = r2 - dy * dy;
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (dx * dx + dz * dz > ry) continue;
                        s.set(src.getX() + dx, src.getY() + dy, src.getZ() + dz);
                        if (from.isOutsideBuildHeight(s)) continue;
                        BlockState st = from.getBlockState(s);
                        if (st.isAir()) continue;
                        d.set(cell.origin.getX() + dx, cell.origin.getY() + dy, cell.origin.getZ() + dz);
                        if (cell.level.isOutsideBuildHeight(d)) continue;
                        cell.level.setBlock(d, st, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                        copied++;
                        if (st.hasBlockEntity()) {
                            BlockEntity be = from.getBlockEntity(s);
                            // looks (signs, banners, skulls) come along; container contents never do, so nothing dupes
                            if (be != null && !(be instanceof Container)) {
                                BlockEntity nb = cell.level.getBlockEntity(d);
                                if (nb != null) {
                                    try {
                                        nb.loadWithComponents(be.saveWithoutMetadata(reg), reg);
                                        nb.setChanged();
                                    } catch (Throwable ignored) {
                                    }
                                }
                            }
                        }
                    }
                }
                budget -= (2 * r + 1) * (2 * r + 1);
                dy++;
            }
            return done();
        }
    }

    public static Copy copy(ServerLevel from, BlockPos center, Cell cell, int radius) {
        return new Copy(from, center, cell, radius);
    }

    public static int copyBudget() {
        return COPY_BUDGET;
    }

    // ---------------------------------------------------------------- release and wipe

    /** Gives a cell back; its contents are wiped over the next ticks before it can be taken again. */
    public static void release(Cell c) {
        if (!c.busy) return;
        c.busy = false;
        c.wiping = true;
        c.toWipe = sections(c);
        c.entitiesCleared = false;
    }

    private static List<SectionPos> sections(Cell c) {
        AABB b = c.box();
        List<SectionPos> out = new ArrayList<>();
        int sx0 = SectionPos.blockToSectionCoord(b.minX), sx1 = SectionPos.blockToSectionCoord(b.maxX - 1);
        int sy0 = SectionPos.blockToSectionCoord(b.minY), sy1 = SectionPos.blockToSectionCoord(b.maxY - 1);
        int sz0 = SectionPos.blockToSectionCoord(b.minZ), sz1 = SectionPos.blockToSectionCoord(b.maxZ - 1);
        for (int x = sx0; x <= sx1; x++)
            for (int y = sy0; y <= sy1; y++)
                for (int z = sz0; z <= sz1; z++) out.add(SectionPos.of(x, y, z));
        return out;
    }

    /** Wipes up to {@code sections} chunk sections of the cell box; returns true when the cell is clean and free. */
    static boolean wipeStep(Cell c, int sections) {
        if (!c.wiping) return true;
        AABB box = c.box();
        if (!c.entitiesCleared) {
            c.entitiesCleared = true;
            clearEntities(c, box);
        }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState air = Blocks.AIR.defaultBlockState();
        int done = 0;
        while (!c.toWipe.isEmpty() && done < sections) {
            SectionPos sp = c.toWipe.remove(c.toWipe.size() - 1);
            done++;
            int sy = sp.y();
            int idx = c.level.getSectionIndexFromSectionY(sy);
            if (idx < 0 || idx >= c.level.getSectionsCount()) continue;
            LevelChunk ch = c.level.getChunk(sp.x(), sp.z());
            LevelChunkSection sec = ch.getSection(idx);
            if (sec.hasOnlyAir()) continue;
            for (int x = 0; x < 16; x++)
                for (int y = 0; y < 16; y++)
                    for (int z = 0; z < 16; z++) {
                        int wx = sp.minBlockX() + x, wy = sp.minBlockY() + y, wz = sp.minBlockZ() + z;
                        if (wx < box.minX || wx >= box.maxX || wy < box.minY || wy >= box.maxY || wz < box.minZ || wz >= box.maxZ) continue;
                        if (sec.getBlockState(x, y, z).isAir()) continue;
                        p.set(wx, wy, wz);
                        c.level.removeBlockEntity(p);
                        c.level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                    }
        }
        if (!c.toWipe.isEmpty()) return false;
        clearEntities(c, box);
        c.wiping = false;
        forceChunks(c, false);
        if (c.level != null && isDomainLevel(c.level)) Dirty.get(c.level.getServer()).clear(c.index);
        return true;
    }

    /** Anything not living that is still in the cell (drops, arrows, xp) goes; nothing is ever left behind. */
    private static void clearEntities(Cell c, AABB box) {
        for (Entity e : c.level.getEntities((Entity) null, box, e -> !(e instanceof Player))) e.discard();
    }

    /** Called every server tick: advances the wipes. */
    static void tick() {
        for (Cell c : CELLS.values()) if (c.wiping) wipeStep(c, WIPE_SECTIONS);
    }

    /** Server stop: finishes every wipe now. */
    static void wipeAllNow() {
        for (Cell c : CELLS.values()) {
            if (c.busy) release(c);
            while (c.wiping) wipeStep(c, Integer.MAX_VALUE);
        }
        CELLS.clear();
    }

    /** Server start: wipes cells a crash left dirty. */
    static void wipeLeftovers(MinecraftServer server) {
        ServerLevel d = server.getLevel(DOMAIN_LEVEL);
        if (d == null) return;
        Dirty dirty = Dirty.get(server);
        for (Map.Entry<Integer, Integer> en : new HashMap<>(dirty.cells).entrySet()) {
            Cell c = new Cell(en.getKey(), d, new BlockPos(SPACING * (en.getKey() + 1), 0, 0), en.getValue());
            // the cell's y follows the cast site: wipe the whole column of sections it could use
            int r = en.getValue() + MARGIN;
            c.busy = true;
            forceChunks(c, true);
            c.busy = false;
            c.wiping = true;
            List<SectionPos> all = new ArrayList<>();
            for (int sx = (c.origin.getX() - r) >> 4; sx <= (c.origin.getX() + r) >> 4; sx++)
                for (int sz = (-r) >> 4; sz <= r >> 4; sz++)
                    for (int sy = d.getMinSection(); sy < d.getMaxSection(); sy++) all.add(SectionPos.of(sx, sy, sz));
            c.toWipe = all;
            AABB box = new AABB(c.origin.getX() - r, d.getMinBuildHeight(), -r, c.origin.getX() + r + 1, d.getMaxBuildHeight(), r + 1);
            for (Entity e : d.getEntities((Entity) null, box, e -> !(e instanceof Player))) e.discard();
            while (!c.toWipe.isEmpty()) {
                SectionPos sp = c.toWipe.remove(c.toWipe.size() - 1);
                LevelChunk ch = d.getChunk(sp.x(), sp.z());
                LevelChunkSection sec = ch.getSection(d.getSectionIndexFromSectionY(sp.y()));
                if (sec.hasOnlyAir()) continue;
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (int x = 0; x < 16; x++)
                    for (int y = 0; y < 16; y++)
                        for (int z = 0; z < 16; z++) {
                            if (sec.getBlockState(x, y, z).isAir()) continue;
                            p.set(sp.minBlockX() + x, sp.minBlockY() + y, sp.minBlockZ() + z);
                            d.removeBlockEntity(p);
                            d.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
                        }
            }
            c.wiping = false;
            forceChunks(c, false);
            dirty.clear(c.index);
            JjkCraft.LOG.info("wiped domain cell {} left over from the last run", c.index);
        }
    }

    @Nullable
    public static Cell cellAt(Level level, double x, double y, double z) {
        for (Cell c : CELLS.values()) if (c.level == level && (c.busy || c.wiping) && c.box().contains(x, y, z)) return c;
        return null;
    }

    public static int inUse() {
        int n = 0;
        for (Cell c : CELLS.values()) if (c.busy || c.wiping) n++;
        return n;
    }

    /** Cells in use or still being wiped, for /jjk domain info. */
    public static String describe() {
        StringBuilder sb = new StringBuilder();
        for (Cell c : new TreeSet<>(CELLS.keySet()).stream().map(CELLS::get).toList())
            sb.append(c.index).append(c.busy ? ":busy " : c.wiping ? ":wiping " : ":free ");
        return sb.toString().trim();
    }

    /** Dirty cells (index -> radius) in the overworld's saved data, for crash recovery. */
    static final class Dirty extends SavedData {
        final Map<Integer, Integer> cells = new HashMap<>();

        static Dirty get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(
                    new SavedData.Factory<>(Dirty::new, Dirty::load, null), "jjkcraft_domain_cells");
        }

        static Dirty load(CompoundTag t, HolderLookup.Provider p) {
            Dirty d = new Dirty();
            int[] a = t.getIntArray("cells");
            for (int i = 0; i + 1 < a.length; i += 2) d.cells.put(a[i], a[i + 1]);
            return d;
        }

        void mark(int i, int r) {
            cells.put(i, r);
            setDirty();
        }

        void clear(int i) {
            if (cells.remove(i) != null) setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
            int[] a = new int[cells.size() * 2];
            int k = 0;
            for (Map.Entry<Integer, Integer> e : cells.entrySet()) {
                a[k++] = e.getKey();
                a[k++] = e.getValue();
            }
            t.put("cells", new IntArrayTag(a));
            return t;
        }
    }
}
