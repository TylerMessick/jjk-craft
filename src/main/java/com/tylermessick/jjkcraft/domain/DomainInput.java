package com.tylermessick.jjkcraft.domain;

import net.minecraft.server.level.ServerPlayer;

/** C2S_ToggleState DOMAIN: the Domain Expansion key (hold G 12t) went down or up. Owned by the domain core. */
public final class DomainInput {
    private DomainInput() {}

    public static void onToggle(ServerPlayer p, boolean down) {
    }
}
