package com.tylermessick.jjkcraft.client.smoke;

import net.minecraft.client.Minecraft;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/** Straw Doll section of the CI smoke scene. Uses SmokeDriver's step helpers (add, cmd, shot, cast, rejected, log). */
final class SmokeStrawDoll {
    private SmokeStrawDoll() {}

    static void scene(Minecraft mc) {
        add(10, () -> {
            cmd("jjk technique jjkcraft:straw_doll");
            cmd("jjk debug ce 100");
            cmd("tp @s 20 -60 0 -55 22"); // 35 degrees off the +X axis, looking down onto the slope
        });
        add(10, () -> shot("60_techbar_straw_doll"));
        cast(mc, "61_nail_volley_angled", "z", 2, "nail_volley", FP, 14);
        cast(mc, "62_hairpin_angled", "x", 2, "hairpin", BACK, 14);
        cast(mc, "63_resonance", "c", 2, "resonance", FRONT, 14);
        cast(mc, "64_hammer_slam_angled", "v", 2, "hammer_slam", BACK, 14);

    }
}
