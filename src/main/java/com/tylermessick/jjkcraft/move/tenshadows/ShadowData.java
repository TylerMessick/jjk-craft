package com.tylermessick.jjkcraft.move.tenshadows;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Ten Shadows state kept with the player (its own attachment, jjkcraft:ten_shadows): which shikigami are destroyed and
 * until when, whether the Divine Dogs have merged into Totality, and the 9-slot shadow inventory. Copied on death.
 */
public final class ShadowData implements INBTSerializable<CompoundTag> {
    /** A destroyed shikigami that never comes back (config canon_permadeath). */
    public static final long FOREVER = Long.MAX_VALUE;

    /** shikigami id ("divine_dog_white", "nue", ...) -> level game time when it may be summoned again. */
    public final Map<String, Long> destroyedUntil = new HashMap<>();
    /** The Divine Dogs merged: Z summons Divine Dog: Totality. */
    public boolean totality;
    public NonNullList<ItemStack> inventory = NonNullList.withSize(9, ItemStack.EMPTY);

    public boolean destroyed(String id, long now) {
        Long u = destroyedUntil.get(id);
        if (u == null) return false;
        if (u <= now) {
            destroyedUntil.remove(id);
            return false;
        }
        return true;
    }

    public long until(String id) {
        return destroyedUntil.getOrDefault(id, 0L);
    }

    public void ensureSize(int n) {
        if (inventory.size() == n) return;
        NonNullList<ItemStack> l = NonNullList.withSize(n, ItemStack.EMPTY);
        for (int i = 0; i < Math.min(n, inventory.size()); i++) l.set(i, inventory.get(i));
        inventory = l;
    }

    @Override
    public CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag t = new CompoundTag();
        CompoundTag d = new CompoundTag();
        destroyedUntil.forEach(d::putLong);
        t.put("destroyed", d);
        t.putBoolean("totality", totality);
        t.putInt("slots", inventory.size());
        if (provider != null) t.put("inv", ContainerHelper.saveAllItems(new CompoundTag(), inventory, true, provider));
        return t;
    }

    @Override
    public void deserializeNBT(@Nullable HolderLookup.Provider provider, CompoundTag t) {
        destroyedUntil.clear();
        CompoundTag d = t.getCompound("destroyed");
        for (String k : d.getAllKeys()) destroyedUntil.put(k, d.getLong(k));
        totality = t.getBoolean("totality");
        inventory = NonNullList.withSize(Math.max(1, t.contains("slots") ? t.getInt("slots") : 9), ItemStack.EMPTY);
        if (provider != null && t.contains("inv")) ContainerHelper.loadAllItems(t.getCompound("inv"), inventory, provider);
    }
}
