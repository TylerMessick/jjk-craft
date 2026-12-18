package com.tylermessick.jjkcraft.hub;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.tylermessick.jjkcraft.JjkCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

/**
 * Tokyo Jujutsu High (Design tab, Structures: "Hub. Spawns once near world spawn"). Placed by code once per world from
 * per-piece templates (data/jjkcraft/structure/hub/*.nbt, written by tools/structures/gen_structures.py), laid out by
 * data/jjkcraft/jjkcraft/hub_site.json, on a levelled site chosen on a ring round world spawn. Remembers where it went
 * and where the board, arena and examiner are.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class HubSite extends SavedData {
    /** Ring round world spawn searched for the flattest dry site. */
    public static final int RING_MIN = 200, RING_MAX = 320;

    private boolean placed;
    private BlockPos origin = BlockPos.ZERO;
    private final Map<String, BlockPos> markers = new HashMap<>();

    private static final Factory<HubSite> FACTORY = new Factory<>(HubSite::new, HubSite::load, null);

    public static HubSite get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "jjkcraft_hub_site");
    }

    private static HubSite load(CompoundTag t, HolderLookup.Provider p) {
        HubSite s = new HubSite();
        s.placed = t.getBoolean("placed");
        s.origin = BlockPos.of(t.getLong("origin"));
        CompoundTag m = t.getCompound("markers");
        for (String k : m.getAllKeys()) s.markers.put(k, BlockPos.of(m.getLong(k)));
        return s;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
        t.putBoolean("placed", placed);
        t.putLong("origin", origin.asLong());
        CompoundTag m = new CompoundTag();
        markers.forEach((k, v) -> m.putLong(k, v.asLong()));
        t.put("markers", m);
        return t;
    }

    public boolean placed() {
        return placed;
    }

    public BlockPos origin() {
        return origin;
    }

    public BlockPos marker(String name) {
        return markers.getOrDefault(name, origin);
    }

    public BlockPos arenaCenter() { return marker("arena_center"); }
    public BlockPos arenaStart() { return marker("arena_start"); }
    public BlockPos arenaExit() { return marker("arena_exit"); }
    public BlockPos board() { return marker("board"); }

    // ---------------------------------------------------------------- placement

    @SubscribeEvent
    static void onStarted(ServerStartedEvent e) {
        MinecraftServer server = e.getServer();
        if (server instanceof net.minecraft.gametest.framework.GameTestServer) return;
        if (Boolean.getBoolean("jjkcraft.nohub")) return;
        HubSite s = get(server);
        if (!s.placed) {
            try {
                s.place(server.overworld(), null);
            } catch (Exception ex) {
                JjkCraft.LOG.error("Tokyo Jujutsu High placement failed", ex);
            }
        }
    }

    static JsonObject layout(MinecraftServer server) {
        var res = server.getResourceManager().getResource(JjkCraft.id("jjkcraft/hub_site.json"));
        if (res.isEmpty()) throw new IllegalStateException("missing data/jjkcraft/jjkcraft/hub_site.json");
        try (Reader r = res.get().openAsReader()) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /**
     * Levels the site and places every piece. {@code at} forces the ground-level origin (north-west corner); null picks
     * the flattest dry spot on the ring round world spawn.
     */
    public void place(ServerLevel level, BlockPos at) {
        JsonObject lay = layout(level.getServer());
        int sx = lay.get("size_x").getAsInt(), sz = lay.get("size_z").getAsInt(), depth = lay.get("foundation").getAsInt();
        BlockPos o = at != null ? at : pickSite(level, sx, sz);
        long t0 = System.currentTimeMillis();
        prepare(level, o, sx, sz, depth);
        StructurePlaceSettings set = new StructurePlaceSettings().setIgnoreEntities(false);
        RandomSource rnd = RandomSource.create(o.asLong());
        for (JsonElement el : lay.getAsJsonArray("pieces")) {
            JsonObject pc = el.getAsJsonObject();
            JsonArray off = pc.getAsJsonArray("offset");
            BlockPos p = o.offset(off.get(0).getAsInt(), off.get(1).getAsInt() - depth, off.get(2).getAsInt());
            StructureTemplate tpl = level.getStructureManager().getOrCreate(JjkCraft.id("hub/" + pc.get("template").getAsString()));
            tpl.placeInWorld(level, p, p, set, rnd, 2 | 16);
        }
        markers.clear();
        JsonObject mk = lay.getAsJsonObject("markers");
        for (String k : mk.keySet()) {
            JsonArray a = mk.getAsJsonArray(k);
            markers.put(k, o.offset(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()));
        }
        origin = o;
        placed = true;
        setDirty();
        spawnExaminer(level);
        JjkCraft.LOG.info("Tokyo Jujutsu High placed at {} in {} ms", o, System.currentTimeMillis() - t0);
    }

    /**
     * Puts back any training dummy missing from the training ground (dummies can be /killed), and the examiner if it is
     * gone. Runs every minute while the ground is loaded, and from /jjk hub restock.
     */
    public int restock(ServerLevel level) {
        if (!placed) return 0;
        JsonObject lay = layout(level.getServer());
        int n = 0;
        if (lay.has("dummies")) {
            for (JsonElement el : lay.getAsJsonArray("dummies")) {
                JsonArray a = el.getAsJsonArray();
                BlockPos p = origin.offset(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
                if (!level.isLoaded(p)) continue;
                var box = new net.minecraft.world.phys.AABB(p).inflate(0.8, 1, 0.8);
                if (!level.getEntitiesOfClass(com.tylermessick.jjkcraft.entity.TrainingDummy.class, box).isEmpty()) continue;
                var d = com.tylermessick.jjkcraft.registry.ModRegistries.TRAINING_DUMMY.get().create(level);
                if (d == null) continue;
                float yaw = a.get(3).getAsFloat();
                d.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, yaw, 0);
                d.setYHeadRot(yaw);
                d.setYBodyRot(yaw);
                d.setPersistenceRequired();
                level.addFreshEntity(d);
                n++;
            }
        }
        BlockPos home = marker("examiner");
        if (level.isLoaded(home) && level.getEntitiesOfClass(ExaminerEntity.class, new net.minecraft.world.phys.AABB(home).inflate(48)).isEmpty()) {
            spawnExaminer(level);
            n++;
        }
        return n;
    }

    @SubscribeEvent
    static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        if (server.getTickCount() % 1200 != 600 || server instanceof net.minecraft.gametest.framework.GameTestServer) return;
        HubSite s = get(server);
        if (s.placed) s.restock(server.overworld());
    }

    void spawnExaminer(ServerLevel level) {
        BlockPos home = marker("examiner");
        for (ExaminerEntity e : level.getEntitiesOfClass(ExaminerEntity.class, new net.minecraft.world.phys.AABB(home).inflate(40))) e.discard();
        ExaminerEntity ex = HubReg.EXAMINER.get().create(level);
        if (ex == null) return;
        float yaw = 0f; // faces +z, toward the arena's entrance
        ex.moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, yaw, 0);
        ex.setYHeadRot(yaw);
        ex.setYBodyRot(yaw);
        ex.setHome(home, yaw);
        level.addFreshEntity(ex);
    }

    private static BlockPos pickSite(ServerLevel level, int sx, int sz) {
        BlockPos spawn = level.getSharedSpawnPos();
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int ring = RING_MIN; ring <= RING_MAX && (best == null || bestScore > 6); ring += 60) {
            for (int k = 0; k < 12; k++) {
                double a = Math.PI * 2 * k / 12 + Math.PI / 2; // start north
                int cx = spawn.getX() + (int) Math.round(Math.cos(a) * ring), cz = spawn.getZ() - (int) Math.round(Math.sin(a) * ring);
                double score = siteScore(level, cx - sx / 2, cz - sz / 2, sx, sz);
                if (score < bestScore) {
                    bestScore = score;
                    best = new BlockPos(cx - sx / 2, 0, cz - sz / 2);
                }
            }
        }
        if (best == null) best = spawn.offset(-sx / 2, 0, -RING_MIN - sz / 2);
        int y = medianHeight(level, best.getX(), best.getZ(), sx, sz);
        return new BlockPos(best.getX(), y, best.getZ());
    }

    /** Height spread over a coarse grid, plus a heavy cost for water and ocean biomes. */
    private static double siteScore(ServerLevel level, int x0, int z0, int sx, int sz) {
        double sum = 0, sum2 = 0;
        int n = 0, wet = 0;
        for (int i = 0; i <= 4; i++) {
            for (int j = 0; j <= 4; j++) {
                int x = x0 + sx * i / 4, z = z0 + sz * j / 4;
                int h = level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
                int hw = level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
                if (hw > h + 1) wet++;
                if (level.getBiome(new BlockPos(x, h, z)).is(BiomeTags.IS_OCEAN) || level.getBiome(new BlockPos(x, h, z)).is(BiomeTags.IS_RIVER)) wet++;
                sum += h;
                sum2 += (double) h * h;
                n++;
            }
        }
        double mean = sum / n;
        return Math.sqrt(Math.max(0, sum2 / n - mean * mean)) + wet * 40;
    }

    private static int medianHeight(ServerLevel level, int x0, int z0, int sx, int sz) {
        int[] hs = new int[25];
        int n = 0;
        for (int i = 0; i <= 4; i++)
            for (int j = 0; j <= 4; j++)
                hs[n++] = level.getChunkSource().getGenerator().getBaseHeight(x0 + sx * i / 4, z0 + sz * j / 4,
                        Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
        java.util.Arrays.sort(hs);
        return hs[12];
    }

    /**
     * Flattens the footprint to ground level o.y (dirt under grass, air above for 48 blocks), blending a 10-block skirt
     * back to the natural ground so the campus sits on a terrace rather than a cliff.
     */
    private static void prepare(ServerLevel level, BlockPos o, int sx, int sz, int depth) {
        int skirt = 10;
        BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = -skirt; x < sx + skirt; x++) {
            for (int z = -skirt; z < sz + skirt; z++) {
                int wx = o.getX() + x, wz = o.getZ() + z;
                level.getChunk(wx >> 4, wz >> 4);
                int natural = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, wx, wz);
                int dOut = Math.max(Math.max(-x, x - (sx - 1)), Math.max(-z, z - (sz - 1)));
                int target;
                if (dOut <= 0) target = o.getY();
                else {
                    double f = Math.min(1, dOut / (double) skirt);
                    f = f * f * (3 - 2 * f);
                    target = (int) Math.round(o.getY() + (natural - 1 - o.getY()) * f) + 1;
                }
                // fill up to target - 1, clear from target up
                for (int y = Math.min(natural, target) - (dOut <= 0 ? depth : 0); y < target; y++) {
                    m.set(wx, y, wz);
                    BlockState cur = level.getBlockState(m);
                    if (cur.isAir() || cur.canBeReplaced() || cur.is(BlockTags.LEAVES) || cur.is(BlockTags.LOGS) || !cur.getFluidState().isEmpty())
                        level.setBlock(m, y == target - 1 ? grass : dirt, 2 | 16);
                    else if (y == target - 1 && cur.is(Blocks.DIRT)) level.setBlock(m, grass, 2 | 16);
                }
                int top = Math.max(natural, target) + (dOut <= 0 ? 48 : 24);
                for (int y = target; y < top; y++) {
                    m.set(wx, y, wz);
                    if (!level.getBlockState(m).isAir()) level.setBlock(m, air, 2 | 16);
                }
                if (dOut > 0) {
                    m.set(wx, target - 1, wz);
                    if (level.getBlockState(m).is(Blocks.DIRT)) level.setBlock(m, grass, 2 | 16);
                }
            }
        }
    }

    public Vec3 gateView() {
        return Vec3.atBottomCenterOf(marker("gate_view"));
    }
}
