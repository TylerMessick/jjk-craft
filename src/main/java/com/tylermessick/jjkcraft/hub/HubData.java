package com.tylermessick.jjkcraft.hub;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.jetbrains.annotations.UnknownNullability;

import java.util.ArrayList;
import java.util.List;

/**
 * A player's Jujutsu High record (attachment jjkcraft:hub, copied on death): the missions offered today, the one taken
 * and its progress, yen, the exam running, and which Cursed Fingers a Vessel has eaten (fingerBits; the count lives in
 * SorcererData.fingers).
 */
public final class HubData implements INBTSerializable<CompoundTag> {
    /** In-game day the offers were rolled for (-1 = never). */
    public long offerDay = -1;
    public final List<Mission> offers = new ArrayList<>();
    /** Index into offers of the taken mission, -1 when none. */
    public int active = -1;
    public int progress;
    /** Offers already turned in today (by index bit). */
    public int doneMask;
    public long yen;
    public int missionsDone;
    /** Exam running ("" = none), when it times out, and where the examinee goes when it ends. */
    public String exam = "";
    public long examUntil;
    public BlockPos examReturn = BlockPos.ZERO;
    public int fingerBits;

    public Mission activeMission() {
        return active >= 0 && active < offers.size() ? offers.get(active) : null;
    }

    public boolean activeComplete() {
        Mission m = activeMission();
        return m != null && progress >= m.count();
    }

    @Override
    public @UnknownNullability CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        t.putLong("offer_day", offerDay);
        ListTag l = new ListTag();
        for (Mission m : offers) l.add(m.save());
        t.put("offers", l);
        t.putInt("active", active);
        t.putInt("progress", progress);
        t.putInt("done_mask", doneMask);
        t.putLong("yen", yen);
        t.putInt("missions_done", missionsDone);
        t.putString("exam", exam);
        t.putLong("exam_until", examUntil);
        t.putLong("exam_return", examReturn.asLong());
        t.putInt("finger_bits", fingerBits);
        return t;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag t) {
        offerDay = t.contains("offer_day") ? t.getLong("offer_day") : -1;
        offers.clear();
        for (Tag e : t.getList("offers", Tag.TAG_COMPOUND)) offers.add(Mission.load((CompoundTag) e));
        active = t.contains("active") ? t.getInt("active") : -1;
        progress = t.getInt("progress");
        doneMask = t.getInt("done_mask");
        yen = t.getLong("yen");
        missionsDone = t.getInt("missions_done");
        exam = t.getString("exam");
        examUntil = t.getLong("exam_until");
        examReturn = BlockPos.of(t.getLong("exam_return"));
        fingerBits = t.getInt("finger_bits");
    }
}
