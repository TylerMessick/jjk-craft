package com.tylermessick.jjkcraft.move.boogie;

/** SpellFx kinds shared by the Boogie Woogie server code and its client renderers. */
public final class BwFx {
    private BwFx() {}

    /** The clap: palms meeting in front of the chest (follows the caster). Clients also start the clap hand sign on it. */
    public static final String CLAP = "bw_clap";
    /** One end of a swap: the body's after-image pulled out of where it stood (size = height, len = width, target = other end). */
    public static final String SWAP = "bw_swap";
    /** A tagged body (follows it; style = 0 older, 1 newest). */
    public static final String TAG = "bw_tag";
    /** Brother Rush: the pebble tossed ahead (target = where it lands). */
    public static final String PEBBLE = "bw_pebble";
    /** Brother Rush: a reinforced punch landing (dir = punch). */
    public static final String PUNCH = "bw_punch";
}
