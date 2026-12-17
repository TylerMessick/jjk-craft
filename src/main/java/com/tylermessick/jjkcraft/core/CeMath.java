package com.tylermessick.jjkcraft.core;

/**
 * The formulas from Build spec section 3: the only numbers allowed in Java.
 * Everything tunable (grade stats, costs, damage) comes from data files.
 */
public final class CeMath {
    private CeMath() {}

    /** inCombat = now - lastCombatTick < 100t */
    public static final int COMBAT_WINDOW_T = 100;

    /** regenPerTick = regen/20 * (inCombat && !inZone ? 0.5 : 1) * (inDomainNotOwner ? 0.25 : 1) */
    public static float regenPerTick(float regenPerSecond, boolean inCombat, boolean inZone, boolean inDomainNotOwner) {
        return regenPerSecond / 20f * (inCombat && !inZone ? 0.5f : 1f) * (inDomainNotOwner ? 0.25f : 1f);
    }

    /** moveCost = move.ce * (1 - control) * vowCostMult */
    public static float moveCost(float moveCe, float control, float vowCostMult) {
        return moveCe * (1f - control) * vowCostMult;
    }

    /** outgoingDamage = move.damage * output * vowMult * (inZone ? 1.25 : 1) * pvpMult */
    public static float outgoingDamage(float damage, float output, float vowMult, boolean inZone, float pvpMult) {
        return damage * output * vowMult * (inZone ? 1.25f : 1f) * pvpMult;
    }

    /** blackFlashWindow = 2 + round(control / 0.225) + (inZone ? 1 : 0), ticks after the contact frame */
    public static int blackFlashWindow(float control, boolean inZone) {
        return 2 + Math.round(control / 0.225f) + (inZone ? 1 : 0);
    }

    public static final float BLACK_FLASH_MULT = 2.5f;

    /** zoneDuration = min(zoneRemaining + 600t, 1800t) */
    public static int zoneDuration(int zoneRemaining) {
        return Math.min(zoneRemaining + 600, 1800);
    }

    /** domainDuration = 400t + 20t * floor(ceAfterCast / 50) */
    public static int domainDuration(float ceAfterCast) {
        return 400 + 20 * (int) Math.floor(ceAfterCast / 50f);
    }

    /** domainRadius = min(28, (gradeIndex == 5 ? 24 : 16) + 2 * floor(domainMastery / 2)) */
    public static int domainRadius(int gradeIndex, int domainMastery) {
        return Math.min(28, (gradeIndex == 5 ? 24 : 16) + 2 * (domainMastery / 2));
    }

    private static final int[] REFINEMENT_BY_GRADE = {0, 0, 1, 2, 4, 6};

    /** refinement = domain.baseRefinement + {0,0,1,2,4,6}[gradeIndex] + domainMastery */
    public static int refinement(int baseRefinement, int gradeIndex, int domainMastery) {
        return baseRefinement + REFINEMENT_BY_GRADE[clampGrade(gradeIndex)] + domainMastery;
    }

    /** burnoutTicks = gradeIndex == 5 ? 400t : 900t */
    public static int burnoutTicks(int gradeIndex) {
        return gradeIndex == 5 ? 400 : 900;
    }

    /** rctHealPerTick = (gradeIndex == 5 ? 10 : 4) / 20 HP, costs 2 CE per HP */
    public static float rctHealPerTick(int gradeIndex) {
        return (gradeIndex == 5 ? 10f : 4f) / 20f;
    }

    public static final float RCT_CE_PER_HP = 2f;

    private static final int[] XP_FOR_CURSE_KILL = {25, 80, 250, 700, 2000, 6000};

    public static int xpForCurseKill(int curseGrade) {
        return XP_FOR_CURSE_KILL[clampGrade(curseGrade)];
    }

    public static final int XP_FOR_BLACK_FLASH = 250;

    public static int clampGrade(int g) {
        return Math.max(0, Math.min(5, g));
    }
}
