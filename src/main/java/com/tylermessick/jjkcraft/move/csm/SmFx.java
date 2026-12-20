package com.tylermessick.jjkcraft.move.csm;

/** SpellFx kinds shared by the Cursed Spirit Manipulation server code and its client renderers. */
public final class SmFx {
    private SmFx() {}

    /** Absorb: the weakened curse wrung down into a ball and drawn to the caster's palm (at the curse; size = height, len = width). */
    public static final String ABSORB = "sm_absorb";
    /** The curse ball in the caster's hand, raised and swallowed (follows the caster; style = grade index). */
    public static final String ORB = "sm_orb";
    /** Release: the rift a stored curse climbs out of (size = the curse's height, len = width). */
    public static final String RELEASE = "sm_release";
    /** A released curse's bond to its master (follows it). */
    public static final String BOUND = "sm_bound";
    /** A released curse going home: it unravels back into a stream (size = height). */
    public static final String RECALL = "sm_recall";
    /** Roster cycle: the selected curse's ball turning over in the palm (follows the caster; style = grade index). */
    public static final String CYCLE = "sm_cycle";
    /** Prism Serpent ram: the bow shock ahead of the serpent and its wake (follows it; dir = flight). */
    public static final String RAM = "sm_ram";
    /** Uzumaki gather: every stored curse pouring out of the raised palm into one vortex (follows the caster; len = count, style = packed grades). */
    public static final String GATHER = "sm_gather";
    /** Uzumaki blast: the spiral driven straight out (dir = aim, len = reach, size = radius). */
    public static final String BLAST = "sm_blast";
}
