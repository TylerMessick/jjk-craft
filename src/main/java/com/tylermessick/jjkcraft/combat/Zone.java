package com.tylermessick.jjkcraft.combat;

import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.SorcererData;

/** The Zone: starts or extends on every Black Flash, capped at 1800t (Build spec section 3). */
public final class Zone {
    private Zone() {}

    public static void extend(SorcererData d, long now) {
        int remaining = (int) Math.max(0, d.zoneUntil - now);
        d.zoneUntil = now + CeMath.zoneDuration(remaining);
    }
}
