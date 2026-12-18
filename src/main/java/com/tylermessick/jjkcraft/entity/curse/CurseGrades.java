package com.tylermessick.jjkcraft.entity.curse;

/**
 * Curse grades. Data "grade" is the grade index 0..5 (Grade 4, 3, 2, Semi-1, 1, Special); curses come in five tiers
 * (Grade 4, 3, 2, 1, Special), so Semi-1 and Grade 1 share tier 3. Negative Energy bands map to tiers
 * (Design tab, Negative Energy map): 0-30 Grade 4, 31-55 Grade 3, 56-75 Grade 2, 76-90 Grade 1, 91+ Special.
 */
public final class CurseGrades {
    private CurseGrades() {}

    public static final int TIER_G4 = 0, TIER_G3 = 1, TIER_G2 = 2, TIER_G1 = 3, TIER_SPECIAL = 4;
    private static final int[] TIER_OF_GRADE = {0, 1, 2, 3, 3, 4};
    /** Upper Negative Energy bound of each band (inclusive); 91+ is the Special band. */
    public static final int[] BAND_MAX = {30, 55, 75, 90};
    private static final String[] CORE = {"cursed_core_g4", "cursed_core_g3", "cursed_core_g2", "cursed_core_g1", "cursed_core_special"};

    public static int tier(int gradeIndex) {
        return TIER_OF_GRADE[Math.max(0, Math.min(5, gradeIndex))];
    }

    /** The tier a Negative Energy value spawns: 0..4. */
    public static int band(int ne) {
        for (int i = 0; i < BAND_MAX.length; i++) if (ne <= BAND_MAX[i]) return i;
        return TIER_SPECIAL;
    }

    /** Item id path of the Cursed Core a curse of this grade index drops (core grade = curse grade). */
    public static String coreItem(int gradeIndex) {
        return CORE[tier(gradeIndex)];
    }

    /** Lang key of a tier's name ("Grade 4" .. "Special Grade"). */
    public static String tierKey(int tier) {
        return "jjkcraft.curse_tier." + Math.max(0, Math.min(4, tier));
    }
}
