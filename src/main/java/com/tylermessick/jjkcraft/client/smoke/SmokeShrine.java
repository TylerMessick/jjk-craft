package com.tylermessick.jjkcraft.client.smoke;

import net.minecraft.client.Minecraft;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/** M5 smoke section: Shrine and fingers (owner m5-shrine). Shots sr_NN_* (moves, Malevolent Shrine) and fg_NN_* (fingers, Takeover, King's Vessel). */
final class SmokeShrine {
    private SmokeShrine() {}

    static void scene(Minecraft mc) {
        add(1, () -> log("SMOKE section SmokeShrine"));
    }
}
