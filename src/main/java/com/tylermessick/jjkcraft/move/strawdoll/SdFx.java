package com.tylermessick.jjkcraft.move.strawdoll;

/**
 * SpellFx kinds and style bits shared by the Straw Doll server code and its client renderers. Every shape is authored:
 * nails are drawn as nails, bursts are spikes laid along the nail or the swing, never a generic ring or a random cloud.
 */
public final class SdFx {
    private SdFx() {}

    /** A cursed nail. Its position is the nail tip; the shaft trails back along its aim. */
    public static final String NAIL = "sd_nail";
    /** The strike flash where the hammer meets the tossed nails (Nail Volley launch). */
    public static final String LAUNCH = "sd_launch";
    /** Hairpin: the spike burst that tears out of one embedded nail, laid along the nail. */
    public static final String HAIRPIN = "sd_hairpin";
    /** Hammer Slam: the upward impact fan at the contact point. */
    public static final String SLAM = "sd_slam";
    /** Hammer Slam: speed lines under the launched target, from the launch point up to its body. */
    public static final String TRAIL = "sd_trail";
    /** Resonance: the nail of light that bursts out of the target's chest. */
    public static final String LIGHT_NAIL = "sd_light_nail";
    /** A Remnant torn from a target, flying to the caster. */
    public static final String REMNANT = "sd_remnant";
    /** Follows the caster for the length of a cast: tells clients which props to put in the hands (style = PROP_* mask). */
    public static final String PROP = "sd_prop";

    // sd_nail style bits
    public static final int NAIL_IN_ENTITY = 1, NAIL_IN_BLOCK = 2, NAIL_PRIMED = 4;

    // sd_prop style: low byte = props shown, high bits = which move (timing on the client)
    public static final int PROP_HAMMER = 1, PROP_NAILS = 2, PROP_DOLL = 4, PROP_SNAP = 8;
    public static final int MOVE_VOLLEY = 1 << 8, MOVE_HAIRPIN = 2 << 8, MOVE_RESONANCE = 3 << 8, MOVE_SLAM = 4 << 8;

    public static int move(int style) {
        return style & 0xFF00;
    }

    /** Nail length in blocks at size 1 (the shaft from tip to head). */
    public static final float NAIL_LEN = 0.62f;
}
