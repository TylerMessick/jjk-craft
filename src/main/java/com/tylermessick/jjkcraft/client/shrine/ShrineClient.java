package com.tylermessick.jjkcraft.client.shrine;

/** Client side of Shrine (stub, filled below). */
public final class ShrineClient {
    private ShrineClient() {}

    public static long takeoverUntil = -1;

    public static void onTakeover(boolean on, int ticks) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        takeoverUntil = on && mc.level != null ? mc.level.getGameTime() + ticks : -1;
    }
}
