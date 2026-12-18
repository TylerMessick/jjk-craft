package com.tylermessick.jjkcraft.client.smoke;

import net.minecraft.client.Minecraft;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/** Ten Shadows section of the CI smoke scene. Uses SmokeDriver's step helpers (add, cmd, shot, cast, rejected, log). */
final class SmokeTenShadows {
    private SmokeTenShadows() {}

    static void scene(Minecraft mc) {
        add(10, () -> {
            cmd("jjk technique jjkcraft:ten_shadows");
            cmd("jjk debug ce 100");
            cmd("tp @s 20 -60 0 -90 0");
        });
        add(10, () -> shot("51_techbar_ten_shadows"));
        cast(mc, "52_divine_dogs_sign_fp", "z", 2, "divine_dogs", FP, 10);
        cast(mc, "53_nue_sign_3p_back", "x", 2, "nue", BACK, 10);
        cast(mc, "54_toad_sign_3p_front", "c", 2, "toad", FRONT, 10);
        cast(mc, "55_max_elephant_sign_fp", "v", 2, "max_elephant", FP, 10);
        cast(mc, "56_rabbit_escape_hold_sign_3p_front", "v", 12, "rabbit_escape", FRONT, 14);
        add(2, () -> {
            if (!com.tylermessick.jjkcraft.client.cast.CastClient.lastHold) log("SMOKE FAIL rabbit escape was not sent as a hold");
        });
        cast(mc, "57_shadow_travel_on", "b", 2, "shadow_travel", FP, 14);
        cast(mc, "58_shadow_travel_off", "b", 2, null, FP, 8);

    }
}
