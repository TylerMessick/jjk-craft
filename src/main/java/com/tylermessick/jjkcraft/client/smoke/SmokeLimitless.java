package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cast.CastKeys;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Limitless section of the CI smoke scene. Uses SmokeDriver's step helpers (add, cmd, shot, cast, rejected, log).
 * Geography (player base 20,-60,0): east is the shared dummy and stepped slope; Blue and Maximum Blue go west over open
 * grass; Hollow Purple goes north through a wall built here. What this section breaks is put back at its end.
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
        add(3, () -> shot("41a_infinity_on_shimmer"));
        add(3, () -> {
            expect("infinity");
            cmd("summon arrow 11.5 -58.7 -0.3 {Motion:[1.5d,0.06d,0.0d]}");
            cmd("summon arrow 11 -58.2 0.35 {Motion:[1.5d,0.08d,0.0d]}");
            cmd("summon arrow 10.5 -59.2 0.1 {Motion:[1.5d,0.10d,0.0d]}");
        });
        add(14, () -> shot("41_infinity_arrows_hang"));
        add(4, () -> cmd("summon husk 22.4 -60 0.2 {Rotation:[90.0f,0.0f],PersistenceRequired:1b}"));
        add(26, () -> shot("41b_infinity_husk_fist_stops"));
        add(4, () -> mc.options.setCameraType(FRONT));
        add(8, () -> shot("41c_infinity_front"));
        add(2, () -> {
            if (!CastClient.toggleOn("infinity")) log("SMOKE FAIL infinity is not on");
            cmd("kill @e[type=husk]");
        });

        // ---- Blue tap at an angle: blink onto the stepped slope
        add(4, () -> { ready(); place(mc, 21.5, -4, -60, -4, BACK); });
        add(4, () -> face(mc, -60, -4));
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
        // held long enough to be a hold, then released: the core stays where it was and lives out its 3 s;
        // turning away puts it beside the player instead of behind the head in the back view
        add(12, () -> down("x"));
        add(2, () -> up("x"));
        add(4, () -> turn(mc, 40));
        add(16, () -> shot("43_blue_hold_pull"));
        add(20, () -> shot("43b_blue_hold_debris"));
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
        // turn after it fires so the beam shows beside the player rather than behind the head
        add(1, () -> turn(mc, -45));
        add(2, () -> shot("44c_red_fire"));
        add(3, () -> shot("44cc_red_burst"));
        add(12, () -> shot("44d_red_impact"));
        add(10, () -> { up("c"); expect("red"); shot("44e_red_aftermath"); });

        // ---- Red at an angle into the slope
        add(4, () -> { ready(); place(mc, 20, 0, -60, 0, BACK); });
        add(4, () -> face(mc, -60, 0));
        add(21, () -> down("c"));
        add(1, () -> { up("c"); turn(mc, -40); });
        add(3, () -> shot("45_red_angled_slope"));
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
        add(16, () -> {}); // (no shot: the CI montage of every shot must stay under 100 MB)
        add(24, () -> { expect("maximum_blue"); shot("46b_maximum_blue_column"); });
        add(2, () -> turn(mc, 35));
        add(30, () -> shot("46c_maximum_blue_column_angle"));
        add(18, () -> shot("46d_maximum_blue_crush"));
        add(18, () -> shot("46e_maximum_blue_after"));
        add(4, () -> cmd("kill @e[type=husk]"));

        // ---- Hollow Purple north through a wall. FULL plays once per 900t per caster and the scene's Black Flash was
        // under that ago, so wait it out first; the second cast right after is SHORT (the PvP cut).
        add(300, () -> {
            ready();
            cmd("fill 13 -60 -15 27 -53 -13 minecraft:stone");
            cmd("fill 16 -60 -23 24 -55 -21 minecraft:dirt");
            cmd("summon husk 19 -60 -9 {PersistenceRequired:1b,NoAI:1b,Rotation:[0.0f,0.0f]}");
            cmd("summon husk 21.5 -60 -10 {PersistenceRequired:1b,NoAI:1b,Rotation:[0.0f,0.0f]}");
            place(mc, 20, -2, 180, 0, BACK);
        });
        add(8, () -> face(mc, 180, 0));
        add(4, () -> {});
        add(2, () -> down("b"));
        add(3, () -> up("b"));
        add(2, () -> {
            boolean seen = com.tylermessick.jjkcraft.client.cinematic.CinematicDirector.active();
            log(seen ? "SMOKE hollow purple cinematic playing" : "SMOKE FAIL hollow purple cinematic did not start");
        });
        // shots run about 5 ticks behind the cinematic clock on the CI client, so they are taken early
        add(6, () -> shot("47a_purple_blue_left"));
        add(5, () -> shot("47b_purple_red_right"));
        add(7, () -> shot("47c_purple_orbit_title"));
        add(1, () -> shot("47d_purple_fusion"));
        add(2, () -> shot("47e_purple_closeup")); // 1.68 s close-up, before the 1.65 s white frame lands on the CI clock
        add(11, () -> shot("47f_purple_launch_wide"));
        add(12, () -> shot("47g_purple_tearing"));
        add(8, () -> { expect("hollow_purple"); shot("47h_purple_wide_tunnel"); });
        add(16, () -> shot("47i_purple_full_end"));
        add(12, () -> shot("47j_purple_aftermath_back"));
        add(4, () -> mc.options.setCameraType(FRONT));
        add(6, () -> shot("47k_purple_aftermath_front"));
        add(4, () -> { ready(); place(mc, 23.5, -2, 180, 0, BACK); });
        add(6, () -> face(mc, 180, 0));
        add(2, () -> down("b"));
        add(16, () -> up("b"));
        add(10, () -> shot("47l_purple_short_orbit"));
        add(12, () -> { expect("hollow_purple"); shot("47m_purple_short_wide"); });
        add(16, () -> shot("47n_purple_short_released"));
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
            cmd("fill 14 -62 -64 30 -62 -3 minecraft:dirt");
            cmd("fill 14 -61 -64 30 -61 -3 minecraft:grass_block");
            cmd("fill 14 -60 -12 30 -55 -3 minecraft:air");
            // the target walls go too; structure_void (invisible, not air) so the temporary restore leaves no floating chunks
            cmd("fill 13 -60 -23 27 -53 -13 minecraft:structure_void");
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
