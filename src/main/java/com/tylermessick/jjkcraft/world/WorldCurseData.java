package com.tylermessick.jjkcraft.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;

/**
 * Per-dimension curse state (saved as data/jjkcraft_curses.dat): cursed structure sources of Negative Energy and the
 * world day a Special-grade wanderer last spawned.
 */
public final class WorldCurseData extends SavedData {
    /** A cursed structure (or any other) Negative Energy source: full {@code amount} within {@code radius} blocks. */
    public record Source(BlockPos pos, int radius, int amount) {}

    public final List<Source> sources = new ArrayList<>();
    public long lastSpecialDay = -1;

    private static final Factory<WorldCurseData> FACTORY = new Factory<>(WorldCurseData::new, WorldCurseData::load, null);

    public static WorldCurseData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "jjkcraft_curses");
    }

    private static WorldCurseData load(CompoundTag t, HolderLookup.Provider p) {
        WorldCurseData d = new WorldCurseData();
        for (Tag x : t.getList("sources", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) x;
            d.sources.add(new Source(BlockPos.of(s.getLong("pos")), s.getInt("radius"), s.getInt("amount")));
        }
        d.lastSpecialDay = t.contains("lastSpecialDay") ? t.getLong("lastSpecialDay") : -1;
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
        ListTag l = new ListTag();
        for (Source s : sources) {
            CompoundTag c = new CompoundTag();
            c.putLong("pos", s.pos().asLong());
            c.putInt("radius", s.radius());
            c.putInt("amount", s.amount());
            l.add(c);
        }
        t.put("sources", l);
        t.putLong("lastSpecialDay", lastSpecialDay);
        return t;
    }
}
