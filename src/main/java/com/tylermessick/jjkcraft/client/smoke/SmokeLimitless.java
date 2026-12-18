package com.tylermessick.jjkcraft.client.smoke;

import net.minecraft.client.Minecraft;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/** Limitless section of the CI smoke scene. Uses SmokeDriver's step helpers (add, cmd, shot, cast, rejected, log). */
final class SmokeLimitless {
    private SmokeLimitless() {}

    static void scene(Minecraft mc) {
        add(20, () -> shot("40_techbar_limitless_ready"));
        cast(mc, "41_infinity_on", "z", 2, "infinity", FP, 14);
        cast(mc, "42_blue_tap", "x", 2, "blue", FP, 14);
        add(4, () -> cmd("jjk debug cooldowns"));
        cast(mc, "43_blue_hold", "x", 14, "blue", BACK, 14);
        cast(mc, "44_red_charge", "c", 20, "red", BACK, 14);
        cast(mc, "45_maximum_blue", "v", 2, "maximum_blue", BACK, 14);
        cast(mc, "46_hollow_purple_sign_3p_front", "b", 2, "hollow_purple", FRONT, 12);
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("jjk debug ce 100"); });
        cast(mc, "47_hollow_purple_sign_fp", "b", 2, "hollow_purple", FP, 10);
        add(4, () -> cmd("jjk debug ce 60"));
        add(6, () -> shot("48_techbar_cooldowns"));
        rejected(mc, "49_fizzle_on_cooldown", "b", "COOLDOWN");
        cast(mc, "50_infinity_off", "z", 2, null, FP, 8);
        add(2, () -> {
            if (com.tylermessick.jjkcraft.client.cast.CastClient.toggleOn("infinity")) log("SMOKE FAIL infinity still on after toggling off");
        });

    }
}
