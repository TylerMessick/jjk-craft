package com.tylermessick.jjkcraft.domain;

import net.minecraft.server.level.ServerPlayer;

/**
 * C2S_ToggleState SIMPLE_DOMAIN, AMPLIFICATION, RCT, RCT_CLEANSE, BURNOUT_CLEAR. Owned by the counters agent
 * (Simple Domain, Domain Amplification, Reverse Cursed Technique).
 */
public final class CounterInput {
    private CounterInput() {}

    public static void onToggle(ServerPlayer p, int state, boolean on) {
    }
}
