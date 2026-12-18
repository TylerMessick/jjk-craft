package com.tylermessick.jjkcraft.client.domain;

import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Which domain interior the local player stands in, from ClientDomainState: the domain's interior id while it is
 * BUILDING, ACTIVE or COLLAPSE and the player is within its radius of the centre. Also the interior's fade (0..1): in
 * over 12 ticks from the first frame inside, out over the 10 ticks of COLLAPSE.
 */
public final class Interiors {
    private Interiors() {}

    public static final String VOID = "jjkcraft:void_starfield";
    public static final String INK = "jjkcraft:shadow_ink";

    private static String shown = "";
    private static long since;

    /** Called once per client tick. */
    static void tick() {
        String now = compute();
        Minecraft mc = Minecraft.getInstance();
        long t = mc.level == null ? 0 : mc.level.getGameTime();
        if (!now.equals(shown)) {
            shown = now;
            since = t;
        }
    }

    private static String compute() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return "";
        int ph = ClientDomainState.phase;
        if (ph != S2CDomainState.BUILDING && ph != S2CDomainState.ACTIVE && ph != S2CDomainState.COLLAPSE) return "";
        Vec3 c = ClientDomainState.center;
        double r = ClientDomainState.radius + 1.5;
        if (mc.player.position().distanceToSqr(c) > r * r) return "";
        // the domain's own expansion cinematic still before its impact mark (the black frames): the place is still the world
        var d = com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.data();
        if (d != null && d.id().equals("domain_" + path(ClientDomainState.domainId))
                && com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.time(0) < d.impact()) return "";
        return ClientDomainState.interior;
    }

    static String path(String id) {
        return id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
    }

    public static boolean in(String interior) {
        return !shown.isEmpty() && shown.equals(interior);
    }

    /** 0..1: how far the interior has faded in (or out, during COLLAPSE). */
    public static float fade(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || shown.isEmpty()) return 0;
        float in = Math.min(1f, (mc.level.getGameTime() - since + partial) / 12f);
        if (ClientDomainState.phase == S2CDomainState.COLLAPSE) {
            float out = 1f - Math.min(1f, (mc.level.getGameTime() - ClientDomainState.phaseSince + partial) / 10f);
            in = Math.min(in, out);
        }
        return Math.max(0f, in);
    }

    /** Ticks since the current interior was first shown. */
    public static float age(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0 : mc.level.getGameTime() - since + partial;
    }

    /** Seconds of client time, for shader animation (wraps every hour, well inside float precision). */
    public static float seconds(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 0;
        return ((mc.level.getGameTime() % 72000L) + partial) / 20f;
    }
}
