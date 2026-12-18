package com.tylermessick.jjkcraft.world;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * One chunk's Negative Energy inputs (chunk data attachment jjkcraft:negative_energy, saved with the chunk). The value
 * itself is worked out from these on read ({@link NegativeEnergy#breakdown}): villagers last counted, recent deaths
 * (+10 each, fading to 0 over 3 days), recent exorcisms (relief that fades the same way) and an optional pinned value
 * set by /jjk ne set.
 */
public final class ChunkNegativeEnergy implements INBTSerializable<CompoundTag> {
    /** A dated contribution that fades linearly to 0 over {@link NegativeEnergy#DECAY_T}. */
    public record Mark(long time, float amount) {}

    public int villagers;
    public long villagersAt = Long.MIN_VALUE;
    public final List<Mark> deaths = new ArrayList<>();
    public final List<Mark> relief = new ArrayList<>();
    /** Pinned value (0..100) or -1. While pinned, deaths add to and exorcisms take from the pinned value. */
    public float pinned = -1;

    static final int MAX_MARKS = 24;

    public static float fading(List<Mark> marks, long now) {
        float s = 0;
        for (Mark m : marks) {
            long age = now - m.time();
            if (age < 0) age = 0;
            if (age < NegativeEnergy.DECAY_T) s += m.amount() * (1f - age / (float) NegativeEnergy.DECAY_T);
        }
        return s;
    }

    void add(List<Mark> marks, long now, float amount) {
        marks.removeIf(m -> now - m.time() >= NegativeEnergy.DECAY_T);
        marks.add(new Mark(now, amount));
        while (marks.size() > MAX_MARKS) marks.remove(0);
    }

    private static ListTag save(List<Mark> marks) {
        ListTag l = new ListTag();
        for (Mark m : marks) {
            CompoundTag t = new CompoundTag();
            t.putLong("t", m.time());
            t.putFloat("a", m.amount());
            l.add(t);
        }
        return l;
    }

    private static void load(ListTag l, List<Mark> into) {
        into.clear();
        for (Tag x : l) if (x instanceof CompoundTag t) into.add(new Mark(t.getLong("t"), t.getFloat("a")));
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        t.putInt("villagers", villagers);
        t.put("deaths", save(deaths));
        t.put("relief", save(relief));
        if (pinned >= 0) t.putFloat("pinned", pinned);
        return t;
    }

    @Override
    public void deserializeNBT(@Nullable HolderLookup.Provider provider, CompoundTag t) {
        villagers = t.getInt("villagers");
        villagersAt = Long.MIN_VALUE;
        load(t.getList("deaths", Tag.TAG_COMPOUND), deaths);
        load(t.getList("relief", Tag.TAG_COMPOUND), relief);
        pinned = t.contains("pinned") ? t.getFloat("pinned") : -1;
    }
}
