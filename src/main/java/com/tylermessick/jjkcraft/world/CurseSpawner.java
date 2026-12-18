package com.tylermessick.jjkcraft.world;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Curse spawning from the Negative Energy map (Design tab). Once a second per player, in the overworld at night and in
 * dark places anywhere: pick a spot 22-46 blocks away (never within 18 of a player), read its chunk's value, take
 * the band's tier (0-30 Grade 4, 31-55 Grade 3, 56-75 Grade 2, 76-90 Grade 1, 91+ a Special-grade wanderer at most
 * once per world day, otherwise Grade 1), and pick a curse of that tier by its data's spawn block: ne_min..ne_max
 * (preferred), light_max (block + darkened sky light at the spot), biomes, weight; then spawn its group.
 * Caps: at most 8 curses within 64 blocks of a player (12 with curses_replace_hostiles). Peaceful, doMobSpawning
 * false and domain dimensions spawn nothing. With curses_replace_hostiles, natural hostile mob spawns in day-cycle
 * dimensions are cancelled and curses come twice as often.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class CurseSpawner {
    private CurseSpawner() {}

    public static final int CAP = 8, CAP_REPLACING = 12, CAP_RANGE = 64;
    public static final int MIN_DIST = 22, MAX_DIST = 46, PLAYER_CLEARANCE = 18;
    /** Chance per player per second of a spawn attempt (doubled when curses replace hostiles). */
    public static final float CHANCE = 0.2f, CHANCE_REPLACING = 0.4f;
    /** Chance per qualifying attempt in a 91+ chunk that the day's Special wanderer comes. */
    public static final float SPECIAL_CHANCE = 0.25f;

    public static boolean replacesHostiles() {
        return JjkConfig.SERVER_SPEC.isLoaded() && JjkConfig.CURSES_REPLACE_HOSTILES.get();
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel l) || l.getGameTime() % 20 != 7) return;
        if (!naturalSpawningOn(l)) return;
        for (ServerPlayer p : l.players()) {
            try {
                tryNear(l, p, false);
            } catch (RuntimeException ex) {
                JjkCraft.LOG.warn("curse spawn attempt failed near {}", p.getGameProfile().getName(), ex);
            }
        }
    }

    public static boolean naturalSpawningOn(ServerLevel l) {
        return l.getDifficulty() != Difficulty.PEACEFUL && l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
                && !l.dimension().location().getNamespace().equals(JjkCraft.MOD_ID);
    }

    /** Natural hostile spawns give way to curses when the config says so (day-cycle dimensions only). */
    @SubscribeEvent
    static void onFinalizeSpawn(FinalizeSpawnEvent e) {
        if (e.getSpawnType() != MobSpawnType.NATURAL || !(e.getEntity() instanceof Enemy) || e.getEntity() instanceof CurseEntity) return;
        if (!replacesHostiles()) return;
        var dt = e.getLevel().dimensionType();
        if (dt.hasSkyLight() && !dt.hasFixedTime()) e.setSpawnCancelled(true);
    }

    public static List<CurseDef> defs(ServerLevel l) {
        return l.registryAccess().registry(JjkRegistries.CURSE)
                .map(r -> r.stream().sorted(Comparator.comparing(CurseDef::id)).toList()).orElse(List.of());
    }

    /**
     * One spawn attempt near a player. {@code forced} (debug, /jjk ne spawn) skips the chance, the cap and the
     * clearance and picks a spot 8-12 blocks in front of the player; it reads the player's own chunk value; light, data
     * and biome rules still apply.
     */
    public static List<CurseEntity> tryNear(ServerLevel l, ServerPlayer p, boolean forced) {
        if (p.isSpectator() || !p.isAlive()) return List.of();
        boolean replacing = replacesHostiles();
        if (!forced) {
            if (l.random.nextFloat() >= (replacing ? CHANCE_REPLACING : CHANCE)) return List.of();
            int near = l.getEntitiesOfClass(CurseEntity.class, p.getBoundingBox().inflate(CAP_RANGE), CurseEntity::isAlive).size();
            if (near >= (replacing ? CAP_REPLACING : CAP)) return List.of();
        }
        List<CurseDef> defs = defs(l);
        if (defs.isEmpty()) return List.of();
        for (int attempt = 0; attempt < (forced ? 24 : 4); attempt++) {
            BlockPos at = forced ? spotAhead(l, p) : spotAround(l, p);
            if (at == null) continue;
            int light = l.getMaxLocalRawBrightness(at);
            // a forced spawn reads the value where the player stands (the chunk /jjk ne set pinned), not the spot ahead
            int ne = NegativeEnergy.value(l, forced ? p.blockPosition() : at);
            boolean special = ne > CurseGrades.BAND_MAX[CurseGrades.BAND_MAX.length - 1] && specialAvailable(l)
                    && (forced || l.random.nextFloat() < SPECIAL_CHANCE);
            Holder<Biome> biome = l.getBiome(at);
            Optional<CurseDef> pick = choose(defs, ne, light, spec -> biomeMatches(l, biome, spec), l.random, special);
            if (pick.isEmpty()) continue;
            List<CurseEntity> out = spawnGroup(l, pick.get(), at);
            if (!out.isEmpty() && CurseGrades.tier(pick.get().grade()) == CurseGrades.TIER_SPECIAL) {
                WorldCurseData w = WorldCurseData.get(l);
                w.lastSpecialDay = l.getDayTime() / 24000L;
                w.setDirty();
                JjkCraft.LOG.info("Special-grade curse {} wandered in at {} (Negative Energy {})", pick.get().id(), at, ne);
            }
            if (!out.isEmpty()) return out;
        }
        return List.of();
    }

    public static boolean specialAvailable(ServerLevel l) {
        return WorldCurseData.get(l).lastSpecialDay != l.getDayTime() / 24000L;
    }

    /**
     * Picks the curse to spawn: the tier is the value's band (the Special band falls back to Grade 1 unless
     * {@code specialAllowed}); candidates are that tier's curses with weight > 0 whose light_max allows {@code light}
     * and whose biomes match, preferring those whose ne_min..ne_max holds the value; weighted by "weight".
     */
    public static Optional<CurseDef> choose(List<CurseDef> defs, int ne, int light, Predicate<String> biomeOk, RandomSource r,
                                            boolean specialAllowed) {
        int tier = CurseGrades.band(Mth.clamp(ne, 0, NegativeEnergy.MAX));
        if (tier == CurseGrades.TIER_SPECIAL && !specialAllowed) tier = CurseGrades.TIER_G1;
        List<CurseDef> pool = new ArrayList<>(), inRange = new ArrayList<>();
        for (CurseDef d : defs) {
            CurseDef.Spawn s = d.spawn();
            if (CurseGrades.tier(d.grade()) != tier || s.weight() <= 0 || light > s.lightMax() || !biomeOk.test(s.biomes())) continue;
            pool.add(d);
            if (ne >= s.neMin() && ne <= s.neMax()) inRange.add(d);
        }
        List<CurseDef> from = inRange.isEmpty() ? pool : inRange;
        if (from.isEmpty()) return Optional.empty();
        int total = 0;
        for (CurseDef d : from) total += d.spawn().weight();
        int k = r.nextInt(total);
        for (CurseDef d : from) {
            k -= d.spawn().weight();
            if (k < 0) return Optional.of(d);
        }
        return Optional.of(from.get(from.size() - 1));
    }

    /** "biomes": "#namespace:tag", "namespace:biome", a comma list of those, or "*". */
    public static boolean biomeMatches(ServerLevel l, Holder<Biome> biome, String spec) {
        if (spec == null || spec.isBlank() || spec.equals("*") || spec.equals("any")) return true;
        for (String part : spec.split(",")) {
            String s = part.trim();
            if (s.isEmpty()) continue;
            if (s.startsWith("#")) {
                ResourceLocation id = ResourceLocation.tryParse(s.substring(1));
                if (id != null && biome.is(TagKey.create(Registries.BIOME, id))) return true;
            } else {
                ResourceLocation id = ResourceLocation.tryParse(s);
                if (id != null && biome.is(id)) return true;
            }
        }
        return false;
    }

    /** Spawns the curse's group (group [min, max]; Special grades come alone) around {@code at}. */
    public static List<CurseEntity> spawnGroup(ServerLevel l, CurseDef d, BlockPos at) {
        var holder = CurseEntities.TYPES.get(d.id());
        if (holder == null) return List.of();
        EntityType<CurseEntity> type = holder.get();
        int min = d.group().isEmpty() ? 1 : Math.max(1, d.group().get(0));
        int max = d.group().size() > 1 ? Math.max(min, d.group().get(1)) : min;
        if (CurseGrades.tier(d.grade()) == CurseGrades.TIER_SPECIAL) min = max = 1;
        int n = min + l.random.nextInt(max - min + 1);
        List<CurseEntity> out = new ArrayList<>();
        for (int i = 0; i < n * 3 && out.size() < n; i++) {
            BlockPos p = i == 0 ? at : standableNear(l, at.offset(l.random.nextInt(5) - 2, 0, l.random.nextInt(5) - 2), 3);
            if (p == null) continue;
            CurseEntity c = type.create(l);
            if (c == null) break;
            c.moveTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, l.random.nextFloat() * 360f, 0);
            if (!l.noCollision(c) || l.containsAnyLiquid(c.getBoundingBox())) {
                c.discard();
                continue;
            }
            c.finalizeSpawn(l, l.getCurrentDifficultyAt(p), MobSpawnType.NATURAL, null);
            if (l.addFreshEntity(c)) {
                out.add(c);
                seep(l, c);
            }
        }
        return out;
    }

    /** Spawn mark: a ring of black residue on the ground under the curse that pulls in and rises (it seeps up). */
    public static void seep(ServerLevel l, CurseEntity c) {
        double r = Math.max(0.6, c.getBbWidth() * 0.9);
        int n = Math.max(10, (int) (r * 12));
        for (int i = 0; i < n; i++) {
            double a = i * Math.PI * 2 / n;
            double dx = Math.sin(a) * r, dz = Math.cos(a) * r;
            l.sendParticles(ParticleTypes.SQUID_INK, c.getX() + dx, c.getY() + 0.05, c.getZ() + dz, 0, -dx * 0.5, 0.35, -dz * 0.5, 0.12);
        }
        l.sendParticles(ParticleTypes.LARGE_SMOKE, c.getX(), c.getY() + 0.1, c.getZ(), 0, 0, 1, 0, 0.04);
        l.playSound(null, c.getX(), c.getY(), c.getZ(), SoundEvents.SCULK_CATALYST_BLOOM, SoundSource.HOSTILE, 0.8f, 0.55f);
    }

    // ---------------------------------------------------------------- spots

    private static BlockPos spotAround(ServerLevel l, ServerPlayer p) {
        double a = l.random.nextDouble() * Math.PI * 2;
        double dist = MIN_DIST + l.random.nextDouble() * (MAX_DIST - MIN_DIST);
        int x = Mth.floor(p.getX() + Math.sin(a) * dist), z = Mth.floor(p.getZ() + Math.cos(a) * dist);
        BlockPos at = floorNear(l, x, p.getBlockY() + l.random.nextInt(17) - 8, z);
        if (at == null || !l.hasChunkAt(at)) return null;
        if (l.getNearestPlayer(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, PLAYER_CLEARANCE, false) != null) return null;
        return at;
    }

    private static BlockPos spotAhead(ServerLevel l, ServerPlayer p) {
        double yaw = Math.toRadians(p.getYRot() + (l.random.nextFloat() - 0.5f) * 50f);
        double dist = 8 + l.random.nextDouble() * 4;
        int x = Mth.floor(p.getX() - Math.sin(yaw) * dist), z = Mth.floor(p.getZ() + Math.cos(yaw) * dist);
        return floorNear(l, x, p.getBlockY() + 2, z);
    }

    /** First standable spot scanning down 16 from y, else the surface if it is within 24 blocks of y. */
    private static BlockPos floorNear(ServerLevel l, int x, int y, int z) {
        if (!l.hasChunkAt(new BlockPos(x, y, z))) return null;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos(x, Mth.clamp(y, l.getMinBuildHeight() + 1, l.getMaxBuildHeight() - 2), z);
        for (int i = 0; i < 16 && m.getY() > l.getMinBuildHeight(); i++, m.move(Direction.DOWN)) {
            if (standable(l, m)) return m.immutable();
        }
        int top = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        BlockPos s = new BlockPos(x, top, z);
        return Math.abs(top - y) <= 24 && standable(l, s) ? s : null;
    }

    private static BlockPos standableNear(ServerLevel l, BlockPos p, int dy) {
        for (int k = 0; k <= dy * 2; k++) {
            BlockPos q = p.above(k % 2 == 0 ? k / 2 : -(k + 1) / 2);
            if (standable(l, q)) return q;
        }
        return null;
    }

    private static boolean standable(ServerLevel l, BlockPos feet) {
        BlockPos below = feet.below();
        return l.getBlockState(below).isFaceSturdy(l, below, Direction.UP)
                && l.getBlockState(feet).getCollisionShape(l, feet).isEmpty() && l.getFluidState(feet).isEmpty()
                && l.getBlockState(feet.above()).getCollisionShape(l, feet.above()).isEmpty();
    }

    /** Curses alive near a position (for caps and readouts). */
    public static int curseCount(ServerLevel l, AABB box) {
        return l.getEntitiesOfClass(CurseEntity.class, box, CurseEntity::isAlive).size();
    }
}
