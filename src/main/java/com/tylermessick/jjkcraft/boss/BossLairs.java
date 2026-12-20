package com.tylermessick.jjkcraft.boss;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Where the disaster bosses live (Design tab, Bosses): Rootmaw in a forest grove, Tidewyrm on a tide shrine at sea,
 * Cindercrown in a badlands caldera, Patchwork in a sewer under village country (tools/structures/gen_lairs.py). The
 * first time a player walks into a lair its boss wakes at the arena's centre; each lair wakes its boss once (SavedData
 * "jjkcraft_boss_lairs" keyed by the lair's start chunk). /summon works for any of them as well.
 */
@EventBusSubscriber(modid = JjkCraft.MOD_ID)
public final class BossLairs {
    private BossLairs() {}

    /** boss id -> lair structure id and the arena floor's height above the template's minimum. */
    public record Lair(String structure, int floor) {}

    public static final Map<String, Lair> LAIRS = Map.of(
            Rootmaw.ID, new Lair("rootmaw_grove", 3),
            Tidewyrm.ID, new Lair("tidewyrm_reef", 13),
            Cindercrown.ID, new Lair("cindercrown_caldera", 12),
            Patchwork.ID, new Lair("patchwork_sewer", 2));

    public static final class Woken extends SavedData {
        final Set<String> keys = new HashSet<>();

        static Woken get(ServerLevel l) {
            return l.getServer().overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(Woken::new, Woken::load), "jjkcraft_boss_lairs");
        }

        static Woken load(CompoundTag t, HolderLookup.Provider p) {
            Woken w = new Woken();
            for (Tag x : t.getList("woken", Tag.TAG_STRING)) w.keys.add(x.getAsString());
            return w;
        }

        @Override
        public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
            ListTag l = new ListTag();
            for (String s : keys) l.add(StringTag.valueOf(s));
            t.put("woken", l);
            return t;
        }
    }

    static String key(String boss, StructureStart s) {
        return boss + "@" + s.getChunkPos().x + "," + s.getChunkPos().z;
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post e) {
        if (!(e.getLevel() instanceof ServerLevel sl) || sl.dimension() != Level.OVERWORLD || sl.getGameTime() % 40 != 7) return;
        var reg = sl.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator()) continue;
            for (var en : LAIRS.entrySet()) {
                Structure st = reg.get(JjkCraft.id(en.getValue().structure()));
                if (st == null) continue;
                StructureStart s = sl.structureManager().getStructureWithPieceAt(p.blockPosition(), st);
                if (s == null || !s.isValid()) continue;
                Woken w = Woken.get(sl);
                if (!w.keys.add(key(en.getKey(), s))) continue;
                w.setDirty();
                wake(sl, en.getKey(), s.getBoundingBox(), en.getValue().floor());
            }
        }
    }

    /** Spawns boss {@code id} at the centre of a lair box, on its arena floor. */
    public static CurseEntity wake(ServerLevel sl, String id, BoundingBox box, int floor) {
        BlockPos c = box.getCenter();
        CurseEntity b = CurseEntities.type(id).create(sl);
        if (b == null) return null;
        b.moveTo(c.getX() + 0.5, box.minY() + floor, c.getZ() + 0.5, sl.random.nextFloat() * 360, 0);
        b.getPersistentData().putString("jjkcraft_lair", id);
        sl.addFreshEntity(b);
        JjkCraft.LOG.info("{} woke in its lair at {}", id, b.blockPosition());
        return b;
    }

    /** A boss died: logged (the lair stays woken, so it does not come back). */
    static void bossDied(ServerLevel sl, DisasterBoss b) {
        JjkCraft.LOG.info("{} exorcised at {}", b.bossId(), b.blockPosition());
    }
}
