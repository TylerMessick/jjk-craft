package com.tylermessick.jjkcraft.core;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * All player state (Build spec section 3), one data attachment jjkcraft:sorcerer: saved with the player,
 * copied on death, synced to the owner on change. Tick fields hold level game time (long) so they survive restarts.
 */
public final class SorcererData implements INBTSerializable<CompoundTag> {
    public Origin origin = Origin.NON_SORCERER;
    @Nullable public ResourceLocation technique;
    public int gradeIndex;
    public long xp;
    public float ce;
    public final Map<ResourceLocation, Long> cooldowns = new HashMap<>();
    public long burnoutUntil;
    public long zoneUntil;
    public int rctFatigue;
    public int throatStrain;
    public int fingers;
    public int fingerMask;
    public int takeover;
    public int domainMastery;
    public int clashWins;
    /** Domains this player expanded to ACTIVE (M3, feeds domainMastery; not in the spec's field list). */
    public int domainCasts;
    public int blackFlashCount;
    public final List<VowInstance> vows = new ArrayList<>();
    public long lastCombatTick = Long.MIN_VALUE / 2;
    public boolean infinityOn, reinforcing, simpleDomainOn, amplificationOn;
    /** RCT brain burn lock (M3): RCT is refused until this game time. */
    public long rctLockUntil;
    /** The burnoutUntil value whose burnout was already cleared by RCT (once per domain burnout). */
    public long burnoutClearedFor = Long.MIN_VALUE;
    /** M5 binding vows: a broken vow locks every technique move until this server tick. */
    public long vowLockUntil;
    /** M5: technique moves sealed until this tick (Deadly Sentencing confiscation, Inverted Spear of Heaven). */
    public long sealedUntil;

    // transient (not saved): last values sent to the owner, so sync only fires on change
    public transient float sentCe = Float.NaN;
    public transient int sentHash;
    public transient int sentTracked = Integer.MIN_VALUE;

    public boolean awakened() {
        return origin != Origin.NON_SORCERER;
    }

    public boolean inZone(long now) {
        return zoneUntil > now;
    }

    public boolean inCombat(long now) {
        return now - lastCombatTick < CeMath.COMBAT_WINDOW_T;
    }

    public boolean burnedOut(long now) {
        return burnoutUntil > now;
    }

    /** Resets to a fresh non-sorcerer (used by /jjk reset). */
    public void reset() {
        deserializeNBT(null, new CompoundTag());
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        t.putString("origin", origin.key());
        if (technique != null) t.putString("technique", technique.toString());
        t.putInt("grade", gradeIndex);
        t.putLong("xp", xp);
        t.putFloat("ce", ce);
        CompoundTag cd = new CompoundTag();
        cooldowns.forEach((k, v) -> cd.putLong(k.toString(), v));
        t.put("cooldowns", cd);
        t.putLong("burnoutUntil", burnoutUntil);
        t.putLong("zoneUntil", zoneUntil);
        t.putInt("rctFatigue", rctFatigue);
        t.putInt("throatStrain", throatStrain);
        t.putInt("fingers", fingers);
        t.putInt("fingerMask", fingerMask);
        t.putInt("takeover", takeover);
        t.putInt("domainMastery", domainMastery);
        t.putInt("clashWins", clashWins);
        t.putInt("domainCasts", domainCasts);
        t.putInt("blackFlashCount", blackFlashCount);
        ListTag vl = new ListTag();
        for (VowInstance v : vows) vl.add(v.save());
        t.put("vows", vl);
        t.putLong("lastCombatTick", lastCombatTick);
        t.putBoolean("infinityOn", infinityOn);
        t.putBoolean("reinforcing", reinforcing);
        t.putBoolean("simpleDomainOn", simpleDomainOn);
        t.putBoolean("amplificationOn", amplificationOn);
        t.putLong("rctLockUntil", rctLockUntil);
        t.putLong("burnoutClearedFor", burnoutClearedFor);
        t.putLong("vowLockUntil", vowLockUntil);
        t.putLong("sealedUntil", sealedUntil);
        return t;
    }

    @Override
    public void deserializeNBT(@Nullable HolderLookup.Provider provider, CompoundTag t) {
        origin = t.contains("origin") ? Origin.byName(t.getString("origin")) : Origin.NON_SORCERER;
        technique = t.contains("technique") ? ResourceLocation.tryParse(t.getString("technique")) : null;
        gradeIndex = Math.max(0, Math.min(5, t.getInt("grade")));
        xp = t.getLong("xp");
        ce = t.getFloat("ce");
        cooldowns.clear();
        CompoundTag cd = t.getCompound("cooldowns");
        for (String k : cd.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(k);
            if (id != null) cooldowns.put(id, cd.getLong(k));
        }
        burnoutUntil = t.getLong("burnoutUntil");
        zoneUntil = t.getLong("zoneUntil");
        rctFatigue = t.getInt("rctFatigue");
        throatStrain = t.getInt("throatStrain");
        fingers = t.getInt("fingers");
        fingerMask = t.getInt("fingerMask");
        takeover = t.getInt("takeover");
        domainMastery = t.getInt("domainMastery");
        clashWins = t.getInt("clashWins");
        domainCasts = t.getInt("domainCasts");
        blackFlashCount = t.getInt("blackFlashCount");
        vows.clear();
        for (Tag v : t.getList("vows", Tag.TAG_COMPOUND)) vows.add(VowInstance.load((CompoundTag) v));
        lastCombatTick = t.contains("lastCombatTick") ? t.getLong("lastCombatTick") : Long.MIN_VALUE / 2;
        infinityOn = t.getBoolean("infinityOn");
        reinforcing = t.getBoolean("reinforcing");
        simpleDomainOn = t.getBoolean("simpleDomainOn");
        amplificationOn = t.getBoolean("amplificationOn");
        rctLockUntil = t.getLong("rctLockUntil");
        burnoutClearedFor = t.contains("burnoutClearedFor") ? t.getLong("burnoutClearedFor") : Long.MIN_VALUE;
        vowLockUntil = t.getLong("vowLockUntil");
        sealedUntil = t.getLong("sealedUntil");
    }

    /** Hash of everything the HUD shows except CE, so the server resyncs when any of it changes. */
    public int visibleHash(long now) {
        int h = origin.ordinal();
        h = h * 31 + (technique == null ? 0 : technique.hashCode());
        h = h * 31 + gradeIndex;
        h = h * 31 + (inCombat(now) ? 1 : 0);
        h = h * 31 + (inZone(now) ? 1 : 0);
        h = h * 31 + (burnedOut(now) ? 1 : 0);
        h = h * 31 + fingers;
        h = h * 31 + (infinityOn ? 1 : 0) + (reinforcing ? 2 : 0) + (simpleDomainOn ? 4 : 0) + (amplificationOn ? 8 : 0);
        h = h * 31 + rctFatigue + (rctLockUntil > now ? 100 : 0);
        h = h * 31 + vows.hashCode() + (vowLockUntil > now ? 1 : 0) + (sealedUntil > now ? 2 : 0);
        return h;
    }
}
