package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cast.CastKeys;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Limitless section of the CI smoke scene. Uses SmokeDriver's step helpers (add, cmd, shot, cast, rejected, log).
 * Geography (player base 20,-60,0): east is the shared dummy and stepped slope; Blue and Maximum Blue go west over open
 * grass; Hollow Purple goes north through a wall built here. What this section breaks near the base is put back at its
 * end (the wall up north is left for the 60 s temporary restore).
 */
final class SmokeLimitless {
    private SmokeLimitless() {}

    private static final int[] BEFORE = new int[1];

    /** Sets the player's facing exactly (head, body and the previous-frame values). */
    static void face(Minecraft mc, float yaw, float pitch) {
        var p = mc.player;
        if (p == null) return;
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.yBodyRot = yaw;
        p.yBodyRotO = yaw;
        p.yHeadRot = yaw;
        p.yHeadRotO = yaw;
        p.setXRot(pitch);
        p.xRotO = pitch;
    }

    static void place(Minecraft mc, double x, double z, float yaw, float pitch, CameraType cam) {
        cmd("tp @s " + x + " -60 " + z + " " + yaw + " " + pitch);
        mc.options.setCameraType(cam);
    }

    static void down(String slot) {
        BEFORE[0] = CastClient.startedCount;
        CastKeys.force(slot, true);
        log("SMOKE cast " + slot + " (limitless)");
    }

    static void up(String slot) {
        CastKeys.force(slot, false);
    }

    static void expect(String move) {
        checkCast(move, BEFORE[0]);
    }

    static void ready() {
        cmd("jjk debug cooldowns");
        cmd("jjk debug ce 100");
    }

    static void scene(Minecraft mc) {
        add(20, () -> shot("40_techbar_limitless_ready"));
        add(4, () -> {
            cmd("difficulty easy");
            cmd("gamerule doMobSpawning false");
            ready();
            place(mc, 20, 0, 180, 6, BACK);
        });
        add(6, () -> face(mc, 180, 6));

        // ---- Infinity: arrows fired from the east hang a block out; a husk's fists stop short on the west
        add(2, () -> down("z"));
        add(4, () -> up("z"));
        add(6, () -> {
            expect("infinity");
            cmd("summon arrow 28 -58.7 -0.3 {Motion:[-1.5d,0.06d,0.0d]}");
            cmd("summon arrow 28.5 -58.2 0.35 {Motion:[-1.5d,0.08d,0.0d]}");
            cmd("summon arrow 29 -59.2 0.1 {Motion:[-1.5d,0.10d,0.0d]}");
        });
        add(14, () -> shot("41_infinity_arrows_hang"));
        add(4, () -> cmd("summon husk 17.6 -60 0.2 {Rotation:[-90.0f,0.0f],PersistenceRequired:1b}"));
        add(26, () -> shot("41b_infinity_husk_fist_stops"));
        add(4, () -> mc.options.setCameraType(FRONT));
        add(8, () -> shot("41c_infinity_front"));
        add(2, () -> {
            if (!CastClient.toggleOn("infinity")) log("SMOKE FAIL infinity is not on");
            cmd("kill @e[type=husk]");
        });

        // ---- Blue tap at an angle: blink onto the stepped slope
        add(4, () -> { ready(); place(mc, 20, 0, -60, 8, BACK); });
        add(4, () -> face(mc, -60, 8));
        add(2, () -> down("x"));
        add(6, () -> up("x"));
        add(5, () -> shot("42_blue_tap_blink_slope"));
        add(5, () -> shot("42b_blue_tap_landed"));
        add(4, () -> {
            expect("blue");
            if (mc.player.getX() < 23) log("SMOKE FAIL blue tap did not blink (x " + mc.player.getX() + ")");
            else log("SMOKE blue blink landed at " + String.format("%.1f %.1f %.1f", mc.player.getX(), mc.player.getY(), mc.player.getZ()));
        });

        // ---- Blue hold: a singularity 12 blocks west drags mobs and loose ground in
        add(4, () -> {
            ready();
            place(mc, 20, 0, 90, 0, BACK);
            cmd("summon pig 10 -60 2.5");
            cmd("summon sheep 9 -60 -2.5");
            cmd("summon husk 12 -60 -1 {PersistenceRequired:1b}");
        });
        add(6, () -> face(mc, 90, 0));
        add(20, () -> down("x"));
        add(16, () -> shot("43_blue_hold_pull"));
        add(4, () -> shot("43b_blue_hold_debris"));
        add(23, () -> up("x"));
        add(10, () -> {
            expect("blue");
            if (!CastClient.lastHold) log("SMOKE FAIL blue was not sent as a hold");
            shot("43c_blue_hold_collapse");
        });
        add(20, () -> cmd("kill @e[type=husk]"));

        // ---- Red at the dummy and the slope behind it (charge, glint, fire, aftermath)
        add(4, () -> { ready(); place(mc, 20, 0, -90, 0, BACK); });
        add(4, () -> face(mc, -90, 0));
        add(8, () -> down("c"));
        add(6, () -> shot("44a_red_charge"));
        add(8, () -> shot("44b_red_charge_glint"));
        add(5, () -> shot("44c_red_fire"));
        add(12, () -> shot("44d_red_impact"));
        add(10, () -> { up("c"); expect("red"); shot("44e_red_aftermath"); });

        // ---- Red at an angle into the slope
        add(4, () -> { ready(); place(mc, 20, 0, -60, 0, BACK); });
        add(4, () -> face(mc, -60, 0));
        add(19, () -> down("c"));
        add(3, () -> up("c"));
        add(4, () -> shot("45_red_angled_slope"));
        add(16, () -> { expect("red"); shot("45b_red_angled_aftermath"); });

        // ---- Maximum Blue among mobs: lift, churn, crush
        add(4, () -> {
            ready();
            place(mc, 20, 0, 90, 4, BACK);
            cmd("summon pig 9 -60 1.5");
            cmd("summon sheep 7 -60 -1.5");
            cmd("summon cow 10 -60 -2");
            cmd("summon husk 6 -60 2 {PersistenceRequired:1b}");
            cmd("summon husk 8.5 -60 3.5 {PersistenceRequired:1b}");
        });
        add(6, () -> face(mc, 90, 4));
        add(2, () -> down("v"));
        add(2, () -> up("v"));
        add(16, () -> shot("46a_maximum_blue_rise"));
        add(24, () -> { expect("maximum_blue"); shot("46b_maximum_blue_column"); });
        add(2, () -> turn(mc, 35));
        add(30, () -> shot("46c_maximum_blue_column_angle"));
        add(18, () -> shot("46d_maximum_blue_crush"));
        add(18, () -> shot("46e_maximum_blue_after"));
        add(4, () -> cmd("kill @e[type=husk]"));

        // ---- Hollow Purple north through a wall (FULL cinematic for the caster)
        add(6, () -> {
            ready();
            cmd("fill 13 -60 -15 27 -53 -13 minecraft:stone");
            cmd("fill 16 -60 -23 24 -55 -21 minecraft:dirt");
            cmd("summon husk 19 -60 -9 {PersistenceRequired:1b,NoAI:1b,Rotation:[0.0f,0.0f]}");
            cmd("summon husk 21.5 -60 -10 {PersistenceRequired:1b,NoAI:1b,Rotation:[0.0f,0.0f]}");
            place(mc, 20, -2, 180, 0, BACK);
        });
        add(8, () -> face(mc, 180, 0));
        add(4, () -> shot("47_purple_target"));
        add(2, () -> down("b"));
        add(2, () -> up("b"));
        add(7, () -> {
            boolean seen = com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.active();
            log(seen ? "SMOKE hollow purple cinematic playing" : "SMOKE FAIL hollow purple cinematic did not start");
        });
        add(8, () -> shot("47a_purple_t10_blue_left"));
        add(8, () -> shot("47b_purple_t18_red_right"));
        add(6, () -> shot("47c_purple_t24_orbit_title"));
        add(5, () -> shot("47d_purple_t29_fusion"));
        add(4, () -> shot("47e_purple_t33_closeup"));
        add(4, () -> shot("47f_purple_t37_launch_wide"));
        add(8, () -> shot("47g_purple_t45_tunnel"));
        add(14, () -> { expect("hollow_purple"); shot("47h_purple_t59_wide"); });
        add(26, () -> shot("47i_purple_aftermath_back"));
        add(4, () -> mc.options.setCameraType(FRONT));
        add(6, () -> shot("47j_purple_aftermath_front"));
        add(4, () -> { mc.options.setCameraType(FP); cmd("jjk debug ce 60"); });
        add(6, () -> shot("48_techbar_cooldowns"));
        rejected(mc, "49_fizzle_on_cooldown", "b", "COOLDOWN");
        cast(mc, "50_infinity_off", "z", 2, null, FP, 8);
        add(2, () -> {
            if (CastClient.toggleOn("infinity")) log("SMOKE FAIL infinity still on after toggling off");
        });

        // ---- put the shared stage back as the next sections expect it
        add(4, () -> {
            for (String t : new String[]{"husk", "pig", "sheep", "cow", "arrow", "item"}) cmd("kill @e[type=" + t + "]");
            // the purple trench by the base, Blue's and Maximum Blue's lifted ground, Red's holes in the slope
            cmd("fill 14 -62 -64 26 -62 -3 minecraft:dirt");
            cmd("fill 14 -61 -64 26 -61 -3 minecraft:grass_block");
            cmd("fill 14 -60 -12 26 -55 -3 minecraft:air");
            cmd("fill 0 -62 -9 17 -62 9 minecraft:dirt");
            cmd("fill 0 -61 -9 17 -61 9 minecraft:grass_block");
            for (int i = 0; i < 5; i++) cmd("fill " + (27 + i) + " -60 -8 " + (27 + i) + " " + (-60 + i) + " 12 minecraft:stone_bricks");
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd("summon jjkcraft:training_dummy 24 -60 1 {Rotation:[90.0f,0.0f]}");
            cmd("difficulty peaceful");
            cmd("gamerule doMobSpawning true");
        });
    }
}
