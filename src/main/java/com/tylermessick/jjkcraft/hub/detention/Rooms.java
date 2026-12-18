package com.tylermessick.jjkcraft.hub.detention;

import com.tylermessick.jjkcraft.hub.HubReg;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChainBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The Detention Center interior's rooms, built from blocks in code so they can be rebuilt when the pocket shifts. A room
 * is the 19x19 floor inside its grid walls, {@link Detention#HEIGHT} high; the shell (floor, ceiling, walls, doorways)
 * is built once.
 */
public final class Rooms {
    private Rooms() {}

    public static final int HALL = 0, CELLS = 1, MESS = 2, SHOWERS = 3, GYM = 4, INFIRMARY = 5, VAULT = 6, VAULT_OPEN = 7,
            LAIR = 8, WARD = 9;
    static final int[] FILLERS = {CELLS, MESS, SHOWERS, GYM, INFIRMARY, WARD};
    public static final String[] NAMES = {"hall", "cells", "mess", "showers", "gym", "infirmary", "vault", "vault_open", "lair", "ward"};

    static final int P = Detention.PITCH, H = Detention.HEIGHT;
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    // ---------------------------------------------------------------- layout rolls

    static void rollInitial(Detention.Instance i, Random r) {
        List<Integer> slots = new ArrayList<>(List.of(0, 1, 2, 3, 5, 6, 7, 8));
        java.util.Collections.shuffle(slots, r);
        i.types[4] = HALL;
        // the lair is never right next to the hall at first: a diagonal corner
        int lair = new int[]{0, 2, 6, 8}[r.nextInt(4)];
        slots.remove(Integer.valueOf(lair));
        i.types[lair] = LAIR;
        for (int k = 0; k < 3; k++) i.types[slots.remove(0)] = VAULT;   // three finger vaults
        List<Integer> fill = new ArrayList<>();
        for (int f : FILLERS) fill.add(f);
        java.util.Collections.shuffle(fill, r);
        for (int k = 0; k < slots.size(); k++) i.types[slots.get(k)] = fill.get(k % fill.size());
    }

    static List<Integer> reroll(Detention.Instance i, boolean[] held, Random r) {
        List<Integer> free = new ArrayList<>();
        int vaults = 0;
        boolean lairHeld = false;
        for (int s = 0; s < 9; s++) {
            if (held[s]) {
                if (i.types[s] == VAULT) vaults++;
                if (i.types[s] == LAIR) lairHeld = true;
            } else free.add(s);
        }
        if (free.isEmpty()) return free;
        java.util.Collections.shuffle(free, r);
        int[] old = i.types.clone();
        List<Integer> todo = new ArrayList<>(free);
        if (i.bearer != 2 && !lairHeld) {
            // the lair moves: never back into the slot it just left if another is free
            int s = todo.size() > 1 && old[todo.get(0)] == LAIR ? todo.remove(1) : todo.remove(0);
            i.types[s] = LAIR;
        }
        // the vaults still sealed move round the pocket too
        for (int want = 3 - i.vaultsOpened - vaults; want > 0 && !todo.isEmpty(); want--) {
            int s = todo.size() > 1 && old[todo.get(0)] == VAULT ? todo.remove(1) : todo.remove(0);
            i.types[s] = VAULT;
        }
        for (int s : todo) {
            int t;
            int guard = 0;
            do t = FILLERS[r.nextInt(FILLERS.length)]; while ((t == old[s] || used(i, t, s)) && ++guard < 20);
            i.types[s] = t;
        }
        List<Integer> changed = new ArrayList<>();
        for (int s : free) if (i.types[s] != old[s] || old[s] == VAULT || old[s] == VAULT_OPEN) changed.add(s);
        return changed;
    }

    private static boolean used(Detention.Instance i, int t, int except) {
        for (int s = 0; s < 9; s++) if (s != except && i.types[s] == t) return true;
        return false;
    }

    // ---------------------------------------------------------------- building

    /** A block writer at a room's (or the whole cell's) minimum corner, floor level y = 0. */
    static final class W {
        final ServerLevel l;
        final BlockPos o;
        final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

        W(ServerLevel l, BlockPos o) {
            this.l = l;
            this.o = o;
        }

        void set(int x, int y, int z, BlockState s) {
            m.set(o.getX() + x, o.getY() + y, o.getZ() + z);
            l.setBlock(m, s, FLAGS);
        }

        BlockState get(int x, int y, int z) {
            return l.getBlockState(m.set(o.getX() + x, o.getY() + y, o.getZ() + z));
        }

        void fill(int x0, int y0, int z0, int x1, int y1, int z1, BlockState s) {
            for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
                for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                    for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) set(x, y, z, s);
        }
    }

    static int hash(int x, int y, int z, int seed) {
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791 ^ seed * 0x5bd1e995;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return (h ^ (h >>> 15)) & 0x7fffffff;
    }

    public static void buildAll(ServerLevel level, Detention.Instance i) {
        BlockPos o = i.origin();
        for (int cx = (o.getX() - 16) >> 4; cx <= (o.getX() + 3 * P + 16) >> 4; cx++)
            for (int cz = (o.getZ() - 16) >> 4; cz <= (o.getZ() + 3 * P + 16) >> 4; cz++) level.getChunk(cx, cz);
        W w = new W(level, o);
        int n = 3 * P;
        BlockState floorBase = Blocks.POLISHED_DEEPSLATE.defaultBlockState(), ceil = Blocks.DEEPSLATE_TILES.defaultBlockState();
        w.fill(-1, -2, -1, n + 1, -2, n + 1, Blocks.DEEPSLATE.defaultBlockState());
        w.fill(-1, -1, -1, n + 1, -1, n + 1, floorBase);
        w.fill(-1, H, -1, n + 1, H, n + 1, ceil);
        w.fill(-1, H + 1, -1, n + 1, H + 1, n + 1, Blocks.DEEPSLATE.defaultBlockState());
        for (int a = 0; a <= n; a++) {
            for (int y = 0; y < H; y++) {
                for (int k = 0; k <= 3; k++) {
                    w.set(k * P, y, a, wall(k * P, y, a));
                    w.set(a, y, k * P, wall(a, y, k * P));
                }
            }
        }
        // doorways between neighbouring rooms: 3 wide, 4 high, framed in blackstone
        for (int gx = 0; gx < 3; gx++) {
            for (int gz = 0; gz < 3; gz++) {
                if (gx < 2) doorway(w, (gx + 1) * P, gz * P + P / 2, true);
                if (gz < 2) doorway(w, gx * P + P / 2, (gz + 1) * P, false);
            }
        }
        for (int s = 0; s < 9; s++) buildRoom(level, i, s);
    }

    static BlockState wall(int x, int y, int z) {
        int h = hash(x, y, z, 7) % 100;
        if (y == 0) return Blocks.GRAY_CONCRETE.defaultBlockState();
        if (y == 1) return h < 18 ? Blocks.CRACKED_DEEPSLATE_TILES.defaultBlockState() : Blocks.CYAN_TERRACOTTA.defaultBlockState();
        if (y == 4) return Blocks.POLISHED_ANDESITE.defaultBlockState();
        if (y == H - 1) return Blocks.SMOOTH_STONE.defaultBlockState();
        if (h < 10) return Blocks.TUFF.defaultBlockState();
        if (h < 16) return Blocks.LIGHT_GRAY_TERRACOTTA.defaultBlockState();
        return y < 4 ? Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState() : Blocks.WHITE_TERRACOTTA.defaultBlockState();
    }

    /** A doorway through the wall at (x, z); alongX = the wall runs along z (a wall at fixed x). */
    static void doorway(W w, int x, int z, boolean wallAtX) {
        BlockState frame = Blocks.POLISHED_BLACKSTONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        for (int k = -2; k <= 2; k++) {
            for (int y = 0; y <= 4; y++) {
                int bx = wallAtX ? x : x + k, bz = wallAtX ? z + k : z;
                boolean edge = Math.abs(k) == 2 || y == 4;
                w.set(bx, y, bz, edge ? frame : air);
            }
        }
    }

    public static void buildRoom(ServerLevel level, Detention.Instance i, int slot) {
        W w = new W(level, i.roomMin(slot));
        BlockState air = Blocks.AIR.defaultBlockState();
        w.fill(1, 0, 1, P - 1, H - 1, P - 1, air);
        Random r = new Random(i.index * 1000L + slot * 37L + i.shifts * 101L);
        switch (i.types[slot]) {
            case HALL -> hall(w, r);
            case CELLS -> cells(w, r);
            case MESS -> mess(w, r);
            case SHOWERS -> showers(w, r);
            case GYM -> gym(w, r);
            case INFIRMARY -> infirmary(w, r);
            case VAULT -> vault(w, r, false, i, slot);
            case VAULT_OPEN -> vault(w, r, true, i, slot);
            case LAIR -> lair(w, r);
            default -> ward(w, r);
        }
    }

    // ---------------------------------------------------------------- helpers

    static BlockState st(Block b) {
        return b.defaultBlockState();
    }

    static void floor(W w, Random r, BlockState a, BlockState b, int pct) {
        for (int x = 1; x < P; x++)
            for (int z = 1; z < P; z++) w.set(x, -1, z, r.nextInt(100) < pct ? b : a);
    }

    static void hangingLamp(W w, int x, int z, boolean soul) {
        w.set(x, H - 1, z, st(Blocks.CHAIN).setValue(ChainBlock.AXIS, Direction.Axis.Y));
        w.set(x, H - 2, z, st(soul ? Blocks.SOUL_LANTERN : Blocks.LANTERN).setValue(LanternBlock.HANGING, true));
    }

    static void bed(W w, int x, int z, Direction head, Block bed) {
        BlockState foot = st(bed).setValue(BedBlock.FACING, head).setValue(BedBlock.PART, BedPart.FOOT);
        w.set(x, 0, z, foot);
        w.set(x + head.getStepX(), 0, z + head.getStepZ(), foot.setValue(BedBlock.PART, BedPart.HEAD));
    }

    static void grime(W w, Random r, int n) {
        BlockState[] g = {st(Blocks.COBWEB), st(Blocks.BROWN_CARPET), st(Blocks.GRAY_CARPET)};
        for (int k = 0; k < n; k++) {
            int x = 1 + r.nextInt(P - 1), z = 1 + r.nextInt(P - 1);
            if (!w.get(x, 0, z).isAir()) continue;
            int t = r.nextInt(3);
            if (t == 0) {
                int y = H - 1;
                if (w.get(x, y, z).isAir()) w.set(x, y, z, g[0]);
            } else w.set(x, 0, z, g[t]);
        }
    }

    // ---------------------------------------------------------------- rooms

    /** Entry hall: tiled floor, four pillars, soul lamps and the veil back out (a free-standing frame south of centre). */
    static void hall(W w, Random r) {
        floor(w, r, st(Blocks.POLISHED_ANDESITE), st(Blocks.CRACKED_STONE_BRICKS), 22);
        for (int x = 2; x < P - 1; x += 2) for (int z = 2; z < P - 1; z += 2) if (r.nextInt(3) == 0) w.set(x, -1, z, st(Blocks.ANDESITE));
        for (int[] c : new int[][]{{4, 4}, {16, 4}, {4, 16}, {16, 16}}) {
            w.fill(c[0], 0, c[1], c[0], H - 1, c[1], st(Blocks.DEEPSLATE_BRICKS));
            w.set(c[0], 0, c[1], st(Blocks.CHISELED_DEEPSLATE));
            w.set(c[0], H - 1, c[1], st(Blocks.CHISELED_DEEPSLATE));
        }
        hangingLamp(w, 7, 7, true);
        hangingLamp(w, 13, 7, true);
        hangingLamp(w, 10, 12, false);
        // the way out: a blackstone frame holding the veil, 3 wide x 4 high, across the room south of centre
        int z = P / 2 + 7;
        w.fill(8, 0, z, 12, 4, z, st(Blocks.POLISHED_BLACKSTONE_BRICKS));
        w.fill(9, 0, z, 11, 3, z, st(HubReg.DETENTION_GATE.get()));
        w.fill(8, 5, z, 12, 5, z, st(Blocks.POLISHED_BLACKSTONE_BRICK_SLAB));
        w.set(10, 5, z, st(Blocks.CHISELED_POLISHED_BLACKSTONE));
        grime(w, r, 10);
    }

    /** Cell block: barred cells down both sides, a cot in each, a central walkway. */
    static void cells(W w, Random r) {
        floor(w, r, st(Blocks.GRAY_CONCRETE), st(Blocks.CRACKED_DEEPSLATE_TILES), 15);
        BlockState bars = st(Blocks.IRON_BARS), wall = st(Blocks.LIGHT_GRAY_CONCRETE);
        for (int side = 0; side < 2; side++) {
            int zIn = side == 0 ? 5 : P - 5; // the barred front
            int zBack = side == 0 ? 1 : P - 1;
            for (int x = 1; x < P; x++) for (int y = 0; y < 4; y++) w.set(x, y, zIn, bars);
            for (int x = 1; x < P; x += 4) for (int y = 0; y < 4; y++) for (int z = Math.min(zIn, zBack); z <= Math.max(zIn, zBack); z++) w.set(x, y, z, wall);
            w.fill(1, 4, Math.min(zIn, zBack), P - 1, 4, Math.max(zIn, zBack), st(Blocks.SMOOTH_STONE_SLAB));
            for (int x = 3; x < P - 1; x += 4) {
                Direction head = side == 0 ? Direction.NORTH : Direction.SOUTH;
                if (r.nextInt(4) != 0) bed(w, x, side == 0 ? 3 : P - 3, head, r.nextInt(3) == 0 ? Blocks.RED_BED : Blocks.GRAY_BED);
                if (r.nextInt(3) == 0) w.set(x + 1, 0, side == 0 ? 2 : P - 2, st(Blocks.CAULDRON));
                // a door left open, or bent bars
                if (r.nextInt(3) == 0) { w.set(x, 0, zIn, st(Blocks.AIR)); w.set(x, 1, zIn, st(Blocks.AIR)); }
            }
        }
        for (int x = 4; x < P; x += 6) hangingLamp(w, x, P / 2, x == 10);
        grime(w, r, 14);
    }

    /** Mess hall: three long tables with bench seats, some overturned, trays left out. */
    static void mess(W w, Random r) {
        floor(w, r, st(Blocks.SMOOTH_STONE), st(Blocks.STONE), 20);
        for (int row = 0; row < 3; row++) {
            int z = 5 + row * 5;
            for (int x = 3; x <= P - 3; x++) {
                if (x == P / 2 && row == 1) continue;
                w.set(x, 0, z, st(Blocks.SPRUCE_FENCE));
                w.set(x, 1, z, st(Blocks.SPRUCE_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                if (r.nextInt(5) == 0) w.set(x, 2, z, st(Blocks.HEAVY_WEIGHTED_PRESSURE_PLATE));
                for (int s = -1; s <= 1; s += 2) {
                    if (r.nextInt(6) == 0) continue;
                    Direction face = s < 0 ? Direction.SOUTH : Direction.NORTH;
                    BlockState seat = st(Blocks.SPRUCE_STAIRS).setValue(StairBlock.FACING, face);
                    if (r.nextInt(7) == 0) seat = seat.setValue(StairBlock.HALF, net.minecraft.world.level.block.state.properties.Half.TOP);
                    w.set(x, 0, z + s, seat);
                }
            }
        }
        // serving counter along the west wall
        w.fill(1, 0, 3, 2, 0, P - 3, st(Blocks.POLISHED_DIORITE));
        w.fill(1, 1, 3, 2, 1, P - 3, st(Blocks.SMOOTH_STONE_SLAB));
        for (int z = 4; z < P - 3; z += 3) w.set(2, 2, z, st(Blocks.CAULDRON));
        for (int x = 5; x < P; x += 5) hangingLamp(w, x, 10, false);
        grime(w, r, 10);
    }

    /** Showers: white tile, stall partitions with drains, a leaking cauldron, damp moss in the corners. */
    static void showers(W w, Random r) {
        floor(w, r, st(Blocks.WHITE_CONCRETE), st(Blocks.CALCITE), 25);
        BlockState part = st(Blocks.SMOOTH_QUARTZ), drain = st(Blocks.IRON_TRAPDOOR);
        for (int x = 2; x < P - 1; x += 3) {
            for (int z : new int[]{1, P - 1}) {
                int dz = z == 1 ? 1 : -1;
                for (int k = 0; k < 4; k++) for (int y = 0; y < 3; y++) w.set(x, y, z + dz * k, part);
                w.set(x + 1, -1, z + dz * 2, drain);
                w.set(x + 1, 3, z, st(Blocks.LIGHTNING_ROD).setValue(net.minecraft.world.level.block.LightningRodBlock.FACING, z == 1 ? Direction.SOUTH : Direction.NORTH));
            }
        }
        for (int k = 0; k < 8; k++) w.set(1 + r.nextInt(P - 1), -1, 6 + r.nextInt(8), st(Blocks.MOSS_BLOCK));
        w.set(P / 2, 0, P / 2, st(Blocks.WATER_CAULDRON));
        for (int x = 5; x < P; x += 5) hangingLamp(w, x, P / 2, true);
        grime(w, r, 6);
    }

    /** Gym: dark plank floor with court lines, mats, heavy bags on chains, a fallen rack. */
    static void gym(W w, Random r) {
        floor(w, r, st(Blocks.DARK_OAK_PLANKS), st(Blocks.SPRUCE_PLANKS), 12);
        for (int x = 1; x < P; x++) { w.set(x, -1, 3, st(Blocks.WHITE_CONCRETE)); w.set(x, -1, P - 3, st(Blocks.WHITE_CONCRETE)); }
        for (int z = 3; z <= P - 3; z++) w.set(P / 2, -1, z, st(Blocks.WHITE_CONCRETE));
        for (int k = 0; k < 4; k++) {
            int x = 3 + k * 4, z = 5;
            w.fill(x, 0, z, x + 1, 0, z + 2, st(Blocks.BLUE_CARPET));
        }
        for (int x = 4; x < P - 2; x += 5) {
            int z = P - 6;
            w.fill(x, 3, z, x, H - 1, z, st(Blocks.CHAIN));
            w.fill(x, 1, z, x, 2, z, st(Blocks.HAY_BLOCK));
        }
        w.fill(P - 3, 0, 8, P - 2, 1, 12, st(Blocks.IRON_BLOCK));
        w.set(P - 3, 2, 10, st(Blocks.ANVIL));
        for (int x = 5; x < P; x += 10) hangingLamp(w, x, 10, false);
        grime(w, r, 8);
    }

    /** Infirmary: rows of white cots behind pale curtains, a medicine counter, broken glass. */
    static void infirmary(W w, Random r) {
        floor(w, r, st(Blocks.LIGHT_GRAY_CONCRETE), st(Blocks.WHITE_CONCRETE), 30);
        for (int x = 3; x < P - 1; x += 4) {
            for (int z : new int[]{3, P - 4}) {
                bed(w, x, z, z == 3 ? Direction.NORTH : Direction.SOUTH, Blocks.WHITE_BED);
                for (int y = 0; y < 3; y++) {
                    w.set(x - 1, y, z, st(Blocks.WHITE_STAINED_GLASS_PANE));
                    w.set(x - 1, y, z + (z == 3 ? -1 : 1), st(Blocks.WHITE_STAINED_GLASS_PANE));
                }
            }
        }
        w.fill(P - 2, 0, 7, P - 2, 0, 13, st(Blocks.QUARTZ_BLOCK));
        w.set(P - 2, 1, 8, st(Blocks.BREWING_STAND));
        w.set(P - 2, 1, 12, st(Blocks.FLOWER_POT));
        for (int k = 0; k < 6; k++) w.set(4 + r.nextInt(12), 0, 8 + r.nextInt(5), st(Blocks.GLASS_PANE));
        for (int x = 5; x < P; x += 5) hangingLamp(w, x, P / 2, false);
        grime(w, r, 8);
    }

    /** Solitary ward: a tight maze of concrete partitions and narrow cells with slots in their doors. */
    static void ward(W w, Random r) {
        floor(w, r, st(Blocks.GRAY_CONCRETE), st(Blocks.BLACK_CONCRETE), 8);
        BlockState c = st(Blocks.LIGHT_GRAY_CONCRETE);
        for (int x = 4; x < P - 1; x += 5) {
            for (int z = 2; z < P - 1; z++) {
                if ((z + x) % 7 == 0 || z == P / 2 || z == P / 2 + 1) continue; // gaps
                for (int y = 0; y < 5; y++) w.set(x, y, z, c);
            }
            w.set(x, 1, 5, st(Blocks.IRON_BARS));
            w.set(x, 1, 14, st(Blocks.IRON_BARS));
        }
        for (int x = 2; x < P - 1; x += 5) hangingLamp(w, x, P / 2, x % 2 == 0);
        grime(w, r, 18);
    }

    /** A finger vault: a bone plinth ringed with candles and blood-red carpet; the reliquary faces the hall's side. */
    static void vault(W w, Random r, boolean open, Detention.Instance i, int slot) {
        floor(w, r, st(Blocks.BLACKSTONE), st(Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS), 25);
        int c = P / 2;
        for (int x = c - 4; x <= c + 4; x++)
            for (int z = c - 4; z <= c + 4; z++) {
                int d = Math.max(Math.abs(x - c), Math.abs(z - c));
                if (d == 4 || d == 3) w.set(x, -1, z, st(Blocks.RED_CONCRETE));
            }
        w.fill(c - 1, 0, c - 1, c + 1, 0, c + 1, st(Blocks.BONE_BLOCK));
        w.set(c, 1, c, st(Blocks.POLISHED_BLACKSTONE_BRICKS));
        Direction face = toHall(slot);
        w.set(c, 2, c, st(HubReg.FINGER_VAULT.get()).setValue(FingerVaultBlock.FACING, face).setValue(FingerVaultBlock.OPEN, open));
        for (int[] p : new int[][]{{-3, -3}, {3, -3}, {-3, 3}, {3, 3}, {0, -4}, {0, 4}, {-4, 0}, {4, 0}}) {
            w.set(c + p[0], 0, c + p[1], st(Blocks.RED_CANDLE).setValue(CandleBlock.CANDLES, 1 + r.nextInt(4)).setValue(CandleBlock.LIT, true));
        }
        for (int[] p : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) {
            w.fill(c + p[0], 0, c + p[1], c + p[0], 3, c + p[1], st(Blocks.POLISHED_BLACKSTONE_WALL));
            w.set(c + p[0], 4, c + p[1], st(Blocks.SOUL_LANTERN));
        }
        for (int[] p : new int[][]{{-2, 0}, {2, 0}, {0, -2}, {0, 2}}) w.fill(c + p[0], 3, c + p[1], c + p[0], H - 1, c + p[1], st(Blocks.CHAIN));
        grime(w, r, 8);
    }

    static Direction toHall(int slot) {
        int gx = slot % 3, gz = slot / 3;
        if (Math.abs(gx - 1) >= Math.abs(gz - 1)) return gx < 1 ? Direction.EAST : Direction.WEST;
        return gz < 1 ? Direction.SOUTH : Direction.NORTH;
    }

    /** The lair: the floor gone to flesh and bone, columns of sinew to the ceiling, hanging vines, embers of light. */
    static void lair(W w, Random r) {
        BlockState[] fl = {st(Blocks.NETHER_WART_BLOCK), st(Blocks.CRIMSON_NYLIUM), st(Blocks.BONE_BLOCK), st(Blocks.CRIMSON_HYPHAE), st(Blocks.POLISHED_DEEPSLATE)};
        for (int x = 1; x < P; x++)
            for (int z = 1; z < P; z++) {
                double n = Math.sin(x * 0.7 + r.nextGaussian() * 0.2) + Math.cos(z * 0.6) + r.nextGaussian() * 0.5;
                int k = n > 1.2 ? 0 : n > 0.3 ? 1 : n > -0.4 ? 4 : n > -1.1 ? 3 : 2;
                w.set(x, -1, z, fl[k]);
                if (k == 1 && r.nextInt(5) == 0) w.set(x, 0, z, st(Blocks.CRIMSON_ROOTS));
                if (r.nextInt(40) == 0) w.set(x, -1, z, st(Blocks.SHROOMLIGHT));
            }
        // sinew columns hug the walls (cover, and something to climb past)
        for (int[] c : new int[][]{{2, 6}, {P - 2, 13}, {7, P - 2}, {13, 2}}) {
            for (int y = 0; y < H; y++) {
                w.set(c[0], y, c[1], y % 3 == 1 ? st(Blocks.CRIMSON_HYPHAE) : st(Blocks.NETHER_WART_BLOCK));
                if (y > 1 && y < H - 1 && r.nextBoolean()) w.set(c[0] + (c[0] < P / 2 ? 1 : -1), y, c[1], st(Blocks.NETHER_WART_BLOCK));
            }
        }
        // bone piles
        for (int k = 0; k < 5; k++) {
            int x = 3 + r.nextInt(P - 5), z = 3 + r.nextInt(P - 5);
            if (Math.abs(x - P / 2) < 4 && Math.abs(z - P / 2) < 4) continue;
            w.set(x, 0, z, st(Blocks.BONE_BLOCK));
            if (r.nextBoolean()) w.set(x + 1, 0, z, st(Blocks.BONE_BLOCK).setValue(net.minecraft.world.level.block.RotatedPillarBlock.AXIS, Direction.Axis.X));
        }
        // weeping vines from the ceiling
        for (int k = 0; k < 30; k++) {
            int x = 1 + r.nextInt(P - 1), z = 1 + r.nextInt(P - 1);
            int len = 1 + r.nextInt(4);
            for (int y = H - 1; y > H - 1 - len; y--) w.set(x, y, z, st(y == H - len ? Blocks.WEEPING_VINES : Blocks.WEEPING_VINES_PLANT));
        }
        for (int[] c : new int[][]{{5, 5}, {P - 5, 5}, {5, P - 5}, {P - 5, P - 5}}) w.set(c[0], H - 1, c[1], st(Blocks.SHROOMLIGHT));
    }
}
