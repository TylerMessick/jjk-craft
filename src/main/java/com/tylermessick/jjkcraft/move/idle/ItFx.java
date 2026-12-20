package com.tylermessick.jjkcraft.move.idle;

/** Idle Transfiguration SpellFx kinds (flesh #C98E7A, stitches #3B1F1F, soul cyan #5BE3D3: soul hits flash cyan). */
public final class ItFx {
    private ItFx() {}

    /** Soul Touch's palm: a cyan handprint pressed into the body and the soul jolted out of its back (dir = strike). */
    public static final String PALM = "it_palm";
    /** A body being reshaped (follows the victim; len = ticks): flesh twists and bulges along stitched seams. */
    public static final String TRANSFIG = "it_transfig";
    /** A pool of flesh a Transfigured Human rises from or folds into (size = radius). */
    public static final String POOL = "it_pool";
    /** Body Repel's shape on the caster (follows; style = form 1 blade arm, 2 wing glide, 3 spike shell). */
    public static final String FORM = "it_form";
    /** Instant Spirit Body on the caster (follows; len = duration). */
    public static final String SPIRIT = "it_spirit";
    /** A soul stack on a body inside Self-Embodiment of Perfection (follows; style = stacks). */
    public static final String SOUL_MARK = "it_soul_mark";
    /** A fleshy burst where an isomer lands (dir = its heading). */
    public static final String BURST = "it_burst";
}
