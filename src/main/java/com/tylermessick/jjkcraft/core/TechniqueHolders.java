package com.tylermessick.jjkcraft.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Who holds which technique (config unique_techniques). Saved with the overworld. */
public final class TechniqueHolders extends SavedData {
    private static final String NAME = "jjkcraft_technique_holders";
    private final Map<String, UUID> holders = new HashMap<>();

    private static final SavedData.Factory<TechniqueHolders> FACTORY =
            new SavedData.Factory<>(TechniqueHolders::new, TechniqueHolders::load, null);

    public static TechniqueHolders get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    /** Technique ids held by anyone other than {@code self}. */
    public Set<String> takenBy(UUID self) {
        Set<String> out = new java.util.HashSet<>();
        holders.forEach((k, v) -> { if (!v.equals(self)) out.add(k); });
        return out;
    }

    public void claim(String technique, UUID player) {
        release(player);
        holders.put(technique, player);
        setDirty();
    }

    public void release(UUID player) {
        if (holders.values().removeIf(player::equals)) setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        CompoundTag h = new CompoundTag();
        holders.forEach((k, v) -> h.putUUID(k, v));
        tag.put("holders", h);
        return tag;
    }

    private static TechniqueHolders load(CompoundTag tag, HolderLookup.Provider provider) {
        TechniqueHolders t = new TechniqueHolders();
        CompoundTag h = tag.getCompound("holders");
        for (String k : h.getAllKeys()) t.holders.put(k, h.getUUID(k));
        return t;
    }
}
