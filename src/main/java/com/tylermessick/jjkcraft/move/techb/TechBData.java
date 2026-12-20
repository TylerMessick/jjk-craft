package com.tylermessick.jjkcraft.move.techb;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * State of the M5-b techniques kept with the player (its own attachment, jjkcraft:techb, copied on death), so
 * SorcererData is untouched apart from its own throatStrain field:
 * <ul>
 *   <li>Cursed Speech: when the voice comes back after a strain overflow, and when the last command was spoken
 *       (strain only drains after a pause).</li>
 *   <li>Cursed Spirit Manipulation: the Curse Roster (8 slots, bosses take 2) and the selected slot. A released curse
 *       stays in its slot marked "out" until it returns; killed while out, it is gone.</li>
 * </ul>
 */
public final class TechBData implements INBTSerializable<CompoundTag> {
    public static final int ROSTER_SLOTS = 8;

    public long silenceUntil;
    public long lastCommand = Long.MIN_VALUE / 2;

    public final List<Entry> roster = new ArrayList<>();
    public int selected;

    /** One stored curse: its id and grade index; {@code out} is the released entity while it fights. */
    public static final class Entry {
        public final String curse;
        public final int grade;
        @Nullable public UUID out;

        public Entry(String curse, int grade) {
            this.curse = curse;
            this.grade = grade;
        }

        /** Roster slots it takes: Special-grade curses (bosses) take two. */
        public int slots() {
            return grade >= 5 ? 2 : 1;
        }
    }

    public boolean silenced(long now) {
        return silenceUntil > now;
    }

    public int usedSlots() {
        int n = 0;
        for (Entry e : roster) n += e.slots();
        return n;
    }

    @Nullable
    public Entry selectedEntry() {
        if (roster.isEmpty()) return null;
        selected = Math.floorMod(selected, roster.size());
        return roster.get(selected);
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        t.putLong("silence", silenceUntil);
        t.putLong("lastCommand", lastCommand);
        ListTag l = new ListTag();
        for (Entry e : roster) {
            CompoundTag c = new CompoundTag();
            c.putString("curse", e.curse);
            c.putInt("grade", e.grade);
            l.add(c); // a curse that was out when the player saved comes back home: released allies are not saved
        }
        t.put("roster", l);
        t.putInt("selected", selected);
        return t;
    }

    @Override
    public void deserializeNBT(@Nullable HolderLookup.Provider provider, CompoundTag t) {
        silenceUntil = t.getLong("silence");
        lastCommand = t.contains("lastCommand") ? t.getLong("lastCommand") : Long.MIN_VALUE / 2;
        roster.clear();
        for (Tag x : t.getList("roster", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            roster.add(new Entry(c.getString("curse"), c.getInt("grade")));
        }
        selected = t.getInt("selected");
    }
}
