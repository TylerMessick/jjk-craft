package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cast.CastKeys;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Limitless section of the CI smoke scene. Uses SmokeDriver's step helpers (add, cmd, shot, cast, rejected, log).
 * Geography (player base 20,-60,0): east is the shared dummy and stepped slope. Blue hold and Maximum Blue are cast at
 * angles off the axes (yaw 55 and 125) over open grass to the west, then Maximum Blue onto a dirt hill built west-south-west
 * (rising toward -X, cast obliquely). Hollow Purple goes north through a wall built here (FULL), then north-west at yaw
 * 145 into a stepped dirt ramp rising toward -Z (SHORT), then twice more down the same tunnel with cinematics off for the
 * crossed-fingers hand sign seen from the front and in first person. What this section breaks is put back at its end.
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

    static void cinematics(String mode) {
        try {
            com.tylermessick.jjkcraft.config.JjkConfig.CINEMATIC_MODE.set(mode);
        } catch (Throwable t) {
            log("SMOKE could not set cinematic_mode " + mode + ": " + t);
        }
    }

    /** Logs the player's yaw so an angled shot can be checked against where the player looked. */
    static void logFacing(Minecraft mc, String what) {
        var p = mc.player;
        if (p == null) return;
        var l = p.getLookAngle();
        log(String.format(java.util.Locale.ROOT, "SMOKE %s facing yaw %.1f pitch %.1f look %.2f %.2f %.2f at %.1f %.1f %.1f",
                what, p.getYRot(), p.getXRot(), l.x, l.y, l.z, p.getX(), p.getY(), p.getZ()));
    }

    /**
     * A stepped dirt slope with a grass skin: step i (1..steps) covers x0..x1 and z0..z1 shrunk by {@code run} blocks
     * per step from the {@code lowX}/{@code lowZ} edge, each step one block higher.
     */
    static void ramp(int x0, int z0, int x1, int z1, int steps, int run, boolean alongX) {
        for (int i = 1; i <= steps; i++) {
            int ax = x0, az = z0, bx = x1, bz = z1;
            if (alongX) bx = x1 - run * i; else bz = z1 - run * i;
            int top = -61 + i;
            cmd("fill " + ax + " -60 " + az + " " + bx + " " + top + " " + bz + " minecraft:dirt");
            cmd("fill " + ax + " " + top + " " + az + " " + bx + " " + top + " " + bz + " minecraft:grass_block");
        }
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

        // ---- Blue hold at an angle (yaw 55, 35 degrees off west toward south): a singularity 12 blocks out at
        // (10.2, 6.9) drags mobs and loose ground in
        add(4, () -> {
            ready();
            place(mc, 20, 0, 55, 0, BACK);
            cmd("summon pig 11.5 -60 4.8");
            cmd("summon sheep 8.4 -60 9.2");
            cmd("summon husk 13 -60 8 {PersistenceRequired:1b}");
        });
        add(6, () -> { face(mc, 55, 0); logFacing(mc, "blue hold"); });
        // held long enough to be a hold, then released: the core stays where it was and lives out its 3 s;
        // turning right 40 degrees puts it left of the player (not behind the head) in the back view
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

        // ---- Red at the dummy and the slope behind it (charge, glint, fire, aftermath). The impact is shot at fixed
        // ages of the red_beam shape (ticks since it fired), so the core flash and the shock front are caught every run.
        add(4, () -> { ready(); place(mc, 20, 0, -90, 0, BACK); });
        add(4, () -> face(mc, -90, 0));
        add(8, () -> { redMark(mc); down("c"); });
        add(6, () -> shot("44a_red_charge"));
        add(2, () -> shot("44b_red_charge_glint"));
        // turn once it has fired so the beam shows beside the player rather than behind the head
        // (age 2 is still inside the inverted impact frame, so the first shot is at 3)
        redShots(mc, 40, () -> turn(mc, -45), 3, "44c_red_fire", 4, "44cc_red_burst", 6, "44cd_red_shock_front",
                9, "44ce_red_dust_wave", 18, "44d_red_impact");
        add(10, () -> { up("c"); expect("red"); shot("44e_red_aftermath"); });

        // ---- Red at an angle into the slope (yaw -110 passes north of the dummy, so the slope's face takes it and the
        // blast splashes back off the face); the camera turns once it has fired
        add(4, () -> { ready(); place(mc, 20, 0, -110, 0, BACK); });
        add(4, () -> face(mc, -110, 0));
        add(21, () -> { redMark(mc); down("c"); });
        add(0, () -> up("c"));
        redShots(mc, 34, () -> turn(mc, -35), 6, "45_red_angled_slope", 8, "45a_red_slope_splash", 11, "45ab_red_slope_dust",
                24, "45b_red_angled_aftermath");
        add(2, () -> expect("red"));

        // ---- Red in first person at the dummy (the caster's own view of the blast)
        add(4, () -> { ready(); place(mc, 20, 0, -90, 0, FP); });
        add(4, () -> face(mc, -90, 0));
        add(21, () -> { redMark(mc); down("c"); });
        add(0, () -> up("c"));
        redShots(mc, 12, () -> {}, 4, "45c_red_first_person");
        add(16, () -> expect("red"));

        // ---- Red at the dummy from 20 blocks away: the blast must still read at that range (cast from 4 blocks north of
        // the line, so the M1 dummy at x 2.6 is not between the camera and the player)
        add(4, () -> { ready(); place(mc, 4.5, 4.5, -99, 0, BACK); });
        add(4, () -> face(mc, -99, 0));
        add(21, () -> { redMark(mc); down("c"); });
        add(0, () -> up("c"));
        redShots(mc, 24, () -> turn(mc, 14), 5, "45d_red_from_20_blocks", 9, "45e_red_from_20_blocks_late"); // turned so it shows beside the player
        add(2, () -> expect("red"));

        // ---- Maximum Blue among mobs at an angle (yaw 125, 35 degrees off west toward north): the well lands 12 blocks
        // out at (10.2, -6.9); lift, churn, crush
        add(4, () -> {
            ready();
            place(mc, 20, 0, 125, 4, BACK);
            cmd("summon pig 9 -60 -5.5");
            cmd("summon sheep 8 -60 -8.5");
            cmd("summon cow 11.5 -60 -9");
            cmd("summon husk 7 -60 -5 {PersistenceRequired:1b}");
            cmd("summon husk 9.5 -60 -10.5 {PersistenceRequired:1b}");
        });
        add(6, () -> { face(mc, 125, 4); logFacing(mc, "maximum blue angled"); });
        add(2, () -> down("v"));
        add(2, () -> up("v"));
        add(16, () -> {}); // (no shot: the CI montage of every shot must stay under 100 MB)
        add(24, () -> { expect("maximum_blue"); shot("46b_maximum_blue_column"); });
        // turned right 35 degrees: the column must stand left of the player
        add(2, () -> turn(mc, 35));
        add(48, () -> shot("46c_maximum_blue_column_angle"));
        add(36, () -> shot("46e_maximum_blue_after"));
        add(4, () -> {
            for (String t : new String[]{"husk", "pig", "sheep", "cow", "item"}) cmd("kill @e[type=" + t + "]");
            // a dirt hill west-south-west rising toward -X (one block per two), cast at obliquely from yaw 55
            ramp(3, 1, 15, 13, 5, 2, true);
        });

        // ---- Maximum Blue onto the hill (yaw 55, looking a little up): the well sits on the second step at about
        // (11.2, 7.9); the funnel lifts dirt from every height of the slope it covers
        // (a step's action runs first, then its wait; the dummy steps aside so the turned back camera is not inside it,
        // the end of the section puts a fresh one back)
        add(4, () -> {
            ready();
            cmd("tp @e[type=jjkcraft:training_dummy] 40 -60 1");
            place(mc, 21, 1, 55, -5, BACK);
        });
        add(6, () -> { face(mc, 55, -5); logFacing(mc, "maximum blue slope"); });
        add(2, () -> down("v"));
        add(30, () -> up("v"));
        add(2, () -> { expect("maximum_blue"); shot("46f_maximum_blue_slope_lift"); turn(mc, 35); });
        add(30, () -> shot("46g_maximum_blue_slope_column"));
        add(2, () -> cmd("kill @e[type=item]"));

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
        // the second cast (SHORT) at an angle, yaw 145 (35 degrees off north toward west), into a stepped dirt ramp
        // rising toward -Z (one block per two, six steps), so the tunnel cuts the steps obliquely
        add(4, () -> {
            ready();
            ramp(-16, -44, 12, -8, 6, 2, false);
            place(mc, 14, -3, 145, 0, BACK);
        });
        add(6, () -> { face(mc, 145, 0); logFacing(mc, "hollow purple angled"); });
        add(2, () -> down("b"));
        add(16, () -> up("b"));
        add(10, () -> shot("47l_purple_short_orbit"));
        add(12, () -> { expect("hollow_purple"); shot("47m_purple_short_wide"); });
        add(16, () -> shot("47n_purple_short_released"));
        // the crossed-fingers sign (up from hand_sign_t 25; the collision spray peaks at 28, the 1.65 s white frame and
        // the launch come at 33-34) seen from the front (HUD hidden, so the title card does not cover the hands) and in
        // first person, each from its own cast at cast tick 30 with cinematics off so the camera stays put; both run
        // down the SHORT cast's tunnel
        for (int k = 0; k < 2; k++) {
            boolean front = k == 0;
            add(30, () -> {
                ready();
                cinematics("off");
                place(mc, 14, -3, 145, 0, front ? FRONT : FP);
            });
            add(6, () -> face(mc, 145, 0));
            add(3, () -> down("b"));
            add(27, () -> { up("b"); if (front) mc.options.hideGui = true; });
            add(1, () -> {
                shot(front ? "47o_purple_sign_front" : "47p_purple_sign_first_person");
                mc.options.hideGui = false;
            });
            add(30, () -> { expect("hollow_purple"); cinematics("full"); });
        }
        add(2, () -> mc.options.setCameraType(BACK));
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
            // the Maximum Blue hill and the Hollow Purple ramp, the angled tunnel's floor out to its end
            cmd("fill 2 -60 0 16 -55 14 minecraft:air");
            cmd("fill -17 -60 -45 13 -54 -7 minecraft:air");
            cmd("fill -22 -62 -56 17 -62 0 minecraft:dirt");
            cmd("fill -22 -61 -56 17 -61 0 minecraft:grass_block");
            cmd("fill 0 -62 0 17 -62 15 minecraft:dirt");
            cmd("fill 0 -61 0 17 -61 15 minecraft:grass_block");
            cmd("fill 0 -62 -9 17 -62 9 minecraft:dirt");
            cmd("fill 0 -61 -9 17 -61 9 minecraft:grass_block");
            for (int i = 0; i < 5; i++) cmd("fill " + (27 + i) + " -60 -8 " + (27 + i) + " " + (-60 + i) + " 12 minecraft:stone_bricks");
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd("summon jjkcraft:training_dummy 24 -60 1 {Rotation:[90.0f,0.0f]}");
            cmd("difficulty peaceful");
            cmd("gamerule doMobSpawning true");
        });
    }

    // ---------------------------------------------------------------- Red's impact, shot by the shape's age

    private static final int[] RED_BEFORE = {-1};

    /** Remembers the newest red_beam shape before a cast, so {@link #redShots} only follows the new one. */
    static void redMark(Minecraft mc) {
        RED_BEFORE[0] = newestRed(mc) == null ? -1 : newestRed(mc).getId();
    }

    private static com.tylermessick.jjkcraft.entity.SpellFx newestRed(Minecraft mc) {
        com.tylermessick.jjkcraft.entity.SpellFx best = null;
        if (mc.level == null) return null;
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof com.tylermessick.jjkcraft.entity.SpellFx fx && "red_beam".equals(fx.kind()) && (best == null || fx.getId() > best.getId())) best = fx;
        }
        return best;
    }

    /**
     * Polls every tick for {@code ticks} ticks: once the new red_beam shape appears runs {@code onFire}, then at each
     * given age of the shape takes a shot or runs an action ({@code agesAndNames}: age, name or Runnable, ...).
     */
    static void redShots(Minecraft mc, int ticks, Runnable onFire, Object... agesAndNames) {
        boolean[] fired = new boolean[1];
        boolean[] taken = new boolean[agesAndNames.length / 2];
        for (int i = 0; i < ticks; i++) {
            boolean last = i == ticks - 1;
            add(0, () -> {
                var fx = newestRed(mc);
                if (fx == null || fx.getId() <= RED_BEFORE[0]) {
                    if (last) log("SMOKE FAIL red never fired");
                    return;
                }
                if (!fired[0]) {
                    fired[0] = true;
                    log("SMOKE red fired, shape " + fx.getId());
                    onFire.run();
                }
                for (int k = 0; k < taken.length; k++) {
                    if (!taken[k] && fx.tickCount >= (Integer) agesAndNames[2 * k]) {
                        taken[k] = true;
                        if (agesAndNames[2 * k + 1] instanceof Runnable r) r.run();
                        else shot((String) agesAndNames[2 * k + 1]);
                        break; // one per tick
                    }
                }
                if (last) for (int k = 0; k < taken.length; k++) if (!taken[k] && agesAndNames[2 * k + 1] instanceof String n) shot(n);
            });
        }
    }
}
