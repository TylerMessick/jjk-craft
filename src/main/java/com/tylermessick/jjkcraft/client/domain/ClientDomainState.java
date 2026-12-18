package com.tylermessick.jjkcraft.client.domain;

import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.world.phys.Vec3;

/**
 * The domain this client is part of, filled from S2C_DomainState. Interiors, the barrier look, HUD and cinematics read
 * it. phase == S2CDomainState.NONE means no domain.
 */
public final class ClientDomainState {
    private ClientDomainState() {}

    public static int phase = S2CDomainState.NONE;
    public static String domainId = "";
    public static String interior = "";
    public static int ownerEntityId = -1;
    public static Vec3 center = Vec3.ZERO;
    public static float radius;
    public static long startTick, endTick;
    /** Client game time when the latest phase arrived. */
    public static long phaseSince;

    public static boolean active() {
        return phase != S2CDomainState.NONE;
    }

    public static void apply(S2CDomainState p) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (p.phase() != phase) phaseSince = mc.level == null ? 0 : mc.level.getGameTime();
        phase = p.phase();
        domainId = p.domainId();
        interior = p.interior();
        ownerEntityId = p.ownerEntityId();
        center = new Vec3(p.cx(), p.cy(), p.cz());
        radius = p.radius();
        startTick = p.startTick();
        endTick = p.endTick();
    }

    public static void clear() {
        apply(S2CDomainState.none());
    }
}
