package com.tylermessick.jjkcraft.move.speech;

/** SpellFx kinds shared by the Cursed Speech server code and its client renderers. */
public final class CsFx {
    private CsFx() {}

    /** The speech mark: the seal at the caster's mouth opening as the word comes out (follows the caster). */
    public static final String SEAL = "cs_seal";
    /** The voice: wavefronts rolling out of the mouth through a cone (len = reach, size = half-angle degrees). */
    public static final String VOICE = "cs_voice";
    /** Don't Move: pressure bands clamping a body for the root (follows the target; size = width, len = height). */
    public static final String BIND = "cs_bind";
    /** Blast Away: the shove where the word strikes a body (dir = push). */
    public static final String BLAST = "cs_blast";
    /** Sleep: the drowse over a body (follows the target). */
    public static final String SLEEP = "cs_sleep";
    /** Get Crushed: the word as a falling weight over the area (size = radius). */
    public static final String CRUSH = "cs_crush";
    /** Explode: the word detonating (size = radius). */
    public static final String EXPLODE = "cs_explode";
    /** A strain overflow: the caster coughs blood (follows the caster). */
    public static final String COUGH = "cs_cough";

    /** cs_voice / cs_seal style: which command (colours and wave count on the client). */
    public static final int DONT_MOVE = 0, BLAST_AWAY = 1, GET_CRUSHED = 2, SLEEP_CMD = 3, EXPLODE_CMD = 4;

    public static int commandIndex(String command) {
        return switch (command) {
            case "blast_away" -> BLAST_AWAY;
            case "get_crushed" -> GET_CRUSHED;
            case "sleep" -> SLEEP_CMD;
            case "explode" -> EXPLODE_CMD;
            default -> DONT_MOVE;
        };
    }
}
