package com.tylermessick.jjkcraft.domain;

import com.tylermessick.jjkcraft.net.C2SToggleState;
import net.minecraft.server.level.ServerPlayer;

/**
 * C2S_ToggleState SIMPLE_DOMAIN, AMPLIFICATION, RCT, RCT_CLEANSE, BURNOUT_CLEAR. Owned by the counters agent
 * (Simple Domain, Domain Amplification, Reverse Cursed Technique). N and Alt+N are presses that flip their toggle;
 * RCT carries the H key's held state; RCT_CLEANSE (tap H) and BURNOUT_CLEAR (Alt+H) are one-off presses.
 */
public final class CounterInput {
    private CounterInput() {}

    public static void onToggle(ServerPlayer p, int state, boolean on) {
        switch (state) {
            case C2SToggleState.SIMPLE_DOMAIN -> { if (on) CounterSystem.toggleSimpleDomain(p); }
            case C2SToggleState.AMPLIFICATION -> { if (on) CounterSystem.toggleAmplification(p); }
            case C2SToggleState.RCT -> Rct.hold(p, on);
            case C2SToggleState.RCT_CLEANSE -> { if (on) Rct.cleanse(p); }
            case C2SToggleState.BURNOUT_CLEAR -> { if (on) Rct.clearBurnout(p); }
            default -> {}
        }
    }
}
