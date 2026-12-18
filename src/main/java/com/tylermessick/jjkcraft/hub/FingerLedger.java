package com.tylermessick.jjkcraft.hub;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Which of the 20 Cursed Fingers have entered this world (Design tab: each finger exists once; the Finger Ledger shows the
 * source of each missing finger, not its location). Kept on the overworld's data storage.
 */
public final class FingerLedger extends SavedData {
    private int released;

    private static final Factory<FingerLedger> FACTORY = new Factory<>(FingerLedger::new, FingerLedger::load, null);

    public static FingerLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "jjkcraft_finger_ledger");
    }

    private static FingerLedger load(CompoundTag t, HolderLookup.Provider p) {
        FingerLedger l = new FingerLedger();
        l.released = t.getInt("released");
        return l;
    }

    @Override
    public CompoundTag save(CompoundTag t, HolderLookup.Provider p) {
        t.putInt("released", released);
        return t;
    }

    public boolean isReleased(int index) {
        return (released & (1 << index)) != 0;
    }

    public int releasedMask() {
        return released;
    }

    /**
     * Releases the next finger the ledger gives {@code source} and returns its item, or EMPTY when every finger of that
     * source is already out in the world.
     */
    public ItemStack claim(String source) {
        for (int i : HubTables.fingersOf(source)) {
            if (!isReleased(i)) {
                released |= 1 << i;
                setDirty();
                return new ItemStack(HubReg.FINGERS.get(i).get());
            }
        }
        return ItemStack.EMPTY;
    }

    /** Debug/test: forget every release. */
    public void reset() {
        released = 0;
        setDirty();
    }
}
