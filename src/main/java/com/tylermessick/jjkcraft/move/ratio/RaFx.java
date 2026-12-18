package com.tylermessick.jjkcraft.move.ratio;

/** SpellFx kinds shared by the Ratio server code and its client renderers. */
public final class RaFx {
    private RaFx() {}

    /** 7:3 Mark: the measuring ruler down the body and the line at seven tenths (follows the target; len = line height fraction x 1000 in style). */
    public static final String MARK = "ra_mark";
    /** A hit on the line: a forced critical, the line flaring and cut (at the hit point; dir = the attacker's swing). */
    public static final String CRIT = "ra_crit";
    /** Overtime switched on: the tie comes off (follows the caster). */
    public static final String OVERTIME_ON = "ra_overtime_on";
    /** Overtime held: the heat of after-hours work coming off the shoulders and fists (follows the caster). */
    public static final String OVERTIME = "ra_overtime";
    /** Collapse: the 7:3 grid on the struck wall, then the cracks (dir = face normal out of the wall, size = section). */
    public static final String WALL = "ra_wall";
    /** Collapse shrapnel: a real block thrown out of the wall (style = block state id, target = launch velocity). */
    public static final String SHRAPNEL = "ra_shrapnel";
    /** Cleaver Rush: one cleaver stroke (dir = swing, style = stroke index 0..3). */
    public static final String CLEAVE = "ra_cleave";
}
