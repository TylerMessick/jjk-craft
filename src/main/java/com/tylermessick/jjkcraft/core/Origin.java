package com.tylermessick.jjkcraft.core;

/** A player's origin, rolled at Awakening. NON_SORCERER until then. */
public enum Origin {
    NON_SORCERER, SORCERER, HEAVENLY_RESTRICTION, VESSEL;

    /** Origins that hold a cursed energy pool. Heavenly Restriction has none. */
    public boolean hasCe() {
        return this == SORCERER || this == VESSEL;
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    public static Origin byName(String s) {
        try {
            return valueOf(s.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return NON_SORCERER;
        }
    }
}
