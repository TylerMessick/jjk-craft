package com.tylermessick.jjkcraft.domain;

import net.minecraft.server.level.ServerPlayer;

/**
 * C2S_ToggleState DOMAIN: the Domain Expansion key (G) went down or up. Down starts CASTING (validated); the key must
 * stay down through the 12-tick cast or the cast is called off. During a clash the client sends C2S_ClashPress
 * instead; a plain key-down that still arrives counts as a press at its arrival tick.
 */
public final class DomainInput {
    private DomainInput() {}

    public static void onToggle(ServerPlayer p, boolean down) {
        if (down) {
            for (Clash c : Clash.ALL) {
                if (!c.done && (c.a.ownerId.equals(p.getUUID()) || c.b.ownerId.equals(p.getUUID()))) {
                    Clash.onPress(p, p.level().getGameTime());
                    return;
                }
            }
            DomainManager.tryCast(p);
        } else {
            DomainManager.release(p);
        }
    }
}
