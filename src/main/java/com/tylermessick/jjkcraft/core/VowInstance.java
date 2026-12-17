package com.tylermessick.jjkcraft.core;

import net.minecraft.nbt.CompoundTag;

/** An active binding vow: which vow, its chosen parameter (e.g. the restricted move id) and when it was taken. */
public record VowInstance(String id, String param, long since) {
    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("id", id);
        t.putString("param", param);
        t.putLong("since", since);
        return t;
    }

    public static VowInstance load(CompoundTag t) {
        return new VowInstance(t.getString("id"), t.getString("param"), t.getLong("since"));
    }
}
