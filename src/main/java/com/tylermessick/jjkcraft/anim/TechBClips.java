package com.tylermessick.jjkcraft.anim;

import java.util.List;

/** M5-b cast clips (tools/anim/clips_m5b.py): lengths, contact ticks and movement locks, registered by JjkAnimations. */
final class TechBClips {
    private TechBClips() {}

    static final List<JjkAnimations.Clip> CLIPS = List.of(
            // Cursed Speech
            new JjkAnimations.Clip("cs_command", JjkAnimations.Kind.UPPER, 10, 4, 0.05F, 0),
            new JjkAnimations.Clip("cs_explode", JjkAnimations.Kind.FULL, 18, 9, 0.06F, 12),
            // Ratio
            new JjkAnimations.Clip("ra_mark", JjkAnimations.Kind.UPPER, 9, 4, 0.05F, 0),
            new JjkAnimations.Clip("ra_overtime", JjkAnimations.Kind.UPPER, 14, 7, 0.06F, 0),
            new JjkAnimations.Clip("ra_collapse", JjkAnimations.Kind.FULL, 16, 8, 0.05F, 10),
            new JjkAnimations.Clip("ra_cleaver_rush", JjkAnimations.Kind.FULL, 30, 26, 0.05F, 27),
            // Boogie Woogie
            new JjkAnimations.Clip("bw_clap", JjkAnimations.Kind.UPPER, 7, 3, 0.04F, 0),
            new JjkAnimations.Clip("bw_brother_rush", JjkAnimations.Kind.FULL, 30, 25, 0.04F, 26),
            // Cursed Spirit Manipulation
            new JjkAnimations.Clip("sm_absorb", JjkAnimations.Kind.UPPER, 14, 6, 0.06F, 0),
            new JjkAnimations.Clip("sm_release", JjkAnimations.Kind.UPPER, 10, 4, 0.05F, 0),
            new JjkAnimations.Clip("sm_cycle", JjkAnimations.Kind.UPPER, 8, 3, 0.05F, 0),
            new JjkAnimations.Clip("sm_mount", JjkAnimations.Kind.FULL, 12, 6, 0.05F, 8),
            new JjkAnimations.Clip("sm_uzumaki", JjkAnimations.Kind.FULL, 44, 32, 0.08F, 34));
}
