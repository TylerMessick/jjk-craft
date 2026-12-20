package com.tylermessick.jjkcraft.move.flames;

/** Disaster Flames SpellFx kinds (palette #FF6A00 / #FFD23F / accent #FF3A00, ash #3B3B3B: smoke is always dark). */
public final class DfFx {
    private DfFx() {}

    /** A fire insect in flight (dir = heading; style = index, wing beat phase). */
    public static final String INSECT = "df_insect";
    /** A fire burst (size = radius): a ball of flame folding out, dark smoke rolling off the top. */
    public static final String BURST = "df_burst";
    /** Volcano's telegraph: the ground cracks open in glowing seams over len ticks (size = radius). */
    public static final String MARK = "df_mark";
    /** Volcano's eruption column (size = radius). */
    public static final String ERUPTION = "df_eruption";
    /** A lava pool on the ground (size = radius; hugs the terrain). */
    public static final String LAVA = "df_lava";
    /** Flame Breath's cone, from the caster's mouth along its look (follows; len = range, size = half-angle in degrees). */
    public static final String BREATH = "df_breath";
    /** Maximum: Meteor's rock (size = rock radius; target = the ground point it falls to). */
    public static final String METEOR = "df_meteor";
    /** The meteor's shadow and heat glow on the ground as it falls (size = radius, len = fall ticks). */
    public static final String SHADOW = "df_meteor_shadow";
    /** The impact: a flash, a ring of dark dust rolling out into a wall, and a fire field left behind (size = radius). */
    public static final String IMPACT = "df_impact";
    /** Fire clinging to a body (follows; Coffin of the Iron Mountain's sure-hit, burning hits). */
    public static final String SEAR = "df_sear";
}
