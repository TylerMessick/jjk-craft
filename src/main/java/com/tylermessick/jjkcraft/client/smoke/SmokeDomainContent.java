package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.client.domain.Overload;
import com.tylermessick.jjkcraft.config.JjkConfig;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.DivineDog;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import java.util.Locale;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Domain content section (m3-content): Unlimited Void and Chimera Shadow Garden interiors, the barrier look, the
 * expansion cinematics and the information-overload screen. Until the domain core lands this runs on the content's
 * own debug stand-ins (/jjk debug domainrun, /jjk debug barrier): the real cinematic through DomainFx.playExpansion,
 * the real sure-hit executors, a stand-in DomainView and S2C_DomainState, so every visual is the shipping code. Shots
 * are numbered 9x. The Unlimited Void cast faces yaw 35 and the garden yaw -35 (off the axes, as section 8 asks), and
 * the garden floor spreads over a stepped bank so it is seen pouring down risers.
 */
final class SmokeDomainContent {
    private SmokeDomainContent() {}

    static final double UX = 60, UY = -60, UZ = -30;   // Unlimited Void site
    static final double BX = 100, BZ = 0;               // barrier site
    static final double CX = 60, CZ = 30;               // Chimera Shadow Garden site

    static void scene(Minecraft mc) {
        SmokeTenShadows.hookHud();
        // ------------------------------------------------------------ Unlimited Void: FULL expansion cinematic, self cast at yaw 35
        add(10, () -> {
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("difficulty easy");
            cmd("time set 6000");
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f 35 4", UX, UY, UZ));
            mc.options.setCameraType(FP);
        });
        // a husk and a training dummy inside the radius, on the cast's diagonal and beside it
        add(30, () -> {
            double fx = -Math.sin(Math.toRadians(35)), fz = Math.cos(Math.toRadians(35));
            cmd(String.format(Locale.ROOT, "summon minecraft:husk %.2f %.1f %.2f {NoAI:1b,PersistenceRequired:1b,Rotation:[215f,0f],Tags:[\"jjk_dc\"],attributes:[{id:\"minecraft:generic.max_health\",base:400}],Health:400f}",
                    UX + fx * 4.5, UY, UZ + fz * 4.5));
            cmd(String.format(Locale.ROOT, "summon jjkcraft:training_dummy %.2f %.1f %.2f {Rotation:[215f,0f],Tags:[\"jjk_dc\"]}",
                    UX + fx * 3.5 + fz * 2.5, UY, UZ + fz * 3.5 - fx * 2.5));
        });
        SmokeTenShadows.TL uv = new SmokeTenShadows.TL();
        uv.at(0, () -> {
            cmd("jjk debug domainrun unlimited_void self 1 196");
            log("SMOKE domain content: Unlimited Void expansion (stand-in) cast at yaw 35");
        });
        uv.when(2, 14, () -> cineAt(0.3f), "90a_uv_sign_closeup");
        uv.when(14, 30, () -> cineAt(0.95f), "90b_uv_barrier_closing_wide");
        uv.when(30, 40, () -> cineAt(1.68f), "90c_uv_black_title");
        uv.when(40, 60, () -> cineAt(2.3f), "90d_uv_void_reveal");
        uv.when(60, 72, () -> cineAt(3.2f), "90e_uv_eyes");
        uv.when(72, 84, () -> cineAt(3.75f), "90f_uv_release");
        uv.at(86, () -> {
            log("SMOKE void interior " + (Interiors.in(Interiors.VOID) ? "on" : "OFF") + ", domain phase " + ClientDomainState.phase);
            if (!Interiors.in(Interiors.VOID)) log("SMOKE FAIL the Unlimited Void interior is not showing after the expansion");
        });
        // the frozen husk: light pouring into its head, seen from in front of the caster
        uv.at(100, () -> {
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
            long held = SmokeTenShadows.all(SpellFx.class).stream().filter(f -> "uv_overload".equals(f.kind())).count();
            log("SMOKE overload shapes on frozen bodies: " + held);
            if (held < 2) log("SMOKE FAIL expected the husk and the dummy frozen with overload shapes, found " + held);
        });
        uv.shot(102, "90g_uv_frozen_husk");
        uv.at(104, () -> mc.options.setCameraType(BACK));
        uv.shot(108, "90h_uv_mirror_back");
        uv.at(110, () -> { mc.options.setCameraType(FP); turnPitch(mc, 38); });
        uv.shot(114, "90i_uv_mirror_down");
        uv.at(116, () -> turnPitch(mc, -55));
        uv.shot(120, "90j_uv_galaxies_up");
        uv.at(122, () -> { turnPitch(mc, 2); SmokeDriver.turn(mc, 150); });
        uv.shot(126, "90k_uv_horizon_rim");
        uv.at(128, () -> { SmokeDriver.turn(mc, -150); mc.options.hideGui = false; });
        uv.at(236, () -> log("SMOKE void after the stand-in ended: " + (Interiors.in(Interiors.VOID) ? "STILL ON" : "off")));
        uv.commit(240);

        // ------------------------------------------------------------ the overload screen, as a frozen player sees it (a dummy casts)
        SmokeTenShadows.TL ov = new SmokeTenShadows.TL();
        ov.at(0, () -> {
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f 35 0", UX, UY, UZ));
            cmd("jjk debug domainrun unlimited_void victim 0 150");
            mc.options.setCameraType(FP);
        });
        ov.at(10, () -> {
            log("SMOKE overload screen " + (Overload.screenOn() ? "on" : "OFF"));
            if (!Overload.screenOn()) log("SMOKE FAIL no information-overload screen on the frozen player");
        });
        ov.shot(12, "91a_overload_screen");
        ov.shot(44, "91b_overload_mid");
        ov.shot(90, "91c_overload_free_second");
        ov.shot(108, "91d_overload_again");
        ov.at(112, () -> setReduced(true));
        ov.shot(116, "91e_overload_reduced_flashing");
        ov.at(118, () -> setReduced(false));
        ov.commit(160);

        // ------------------------------------------------------------ the barrier from outside: closing, cracked, shattering; and from inside
        SmokeTenShadows.TL br = new SmokeTenShadows.TL();
        br.at(0, () -> {
            cmd("kill @e[tag=jjk_dc]");
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f 90 -6", BX + 34, UY, BZ));
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        br.at(20, () -> cmd(String.format(Locale.ROOT, "jjk debug barrier unlimited_void %.1f %.1f %.1f 14 3 1 0", BX, UY, BZ)));
        br.shot(27, "92a_barrier_closing");
        br.shot(34, "92b_barrier_closing_top");
        br.shot(46, "92c_barrier_closed");
        br.at(48, () -> {
            cmd("kill @e[type=jjkcraft:domain_barrier]");
            // at an angle, from the south-east
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f 135 -8", BX + 24, UY, BZ + 24));
            cmd(String.format(Locale.ROOT, "jjk debug barrier unlimited_void %.1f %.1f %.1f 14 4 0.35 0", BX, UY, BZ));
        });
        br.shot(56, "92d_barrier_cracked_angled");
        br.at(58, () -> {
            cmd("kill @e[type=jjkcraft:domain_barrier]");
            cmd(String.format(Locale.ROOT, "jjk debug barrier unlimited_void %.1f %.1f %.1f 14 5 0.3 0", BX, UY, BZ));
        });
        br.shot(62, "92e_barrier_shatter_start");
        br.shot(70, "92f_barrier_shattering");
        br.shot(84, "92g_barrier_shards_falling");
        br.at(96, () -> {
            cmd("kill @e[type=jjkcraft:domain_barrier]");
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f 90 -18", BX + 4, UY, BZ));
            cmd(String.format(Locale.ROOT, "jjk debug barrier unlimited_void %.1f %.1f %.1f 14 4 0.5 1", BX, UY, BZ));
        });
        br.shot(104, "92h_barrier_from_inside");
        br.at(106, () -> {
            cmd("kill @e[type=jjkcraft:domain_barrier]");
            mc.options.hideGui = false;
        });
        br.commit(108);

        // ------------------------------------------------------------ Chimera Shadow Garden: FULL expansion at yaw -35 by a stepped bank
        SmokeTenShadows.TL cs = new SmokeTenShadows.TL();
        cs.at(0, () -> {
            cmd("jjk technique jjkcraft:ten_shadows");
            cmd("jjk debug shikigami_restore");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            // a bank stepping up toward +X ahead-right of the cast, so the ink pours down its risers
            for (int i = 0; i < 4; i++)
                cmd(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", (int) CX + 4 + i, (int) UY, (int) CZ - 2, (int) CX + 4 + i, (int) UY + i, (int) CZ + 10));
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -35 4", CX, UY, CZ));
            cmd(String.format(Locale.ROOT, "summon minecraft:husk %.1f %.1f %.1f {NoAI:1b,PersistenceRequired:1b,Rotation:[145f,0f],Tags:[\"jjk_dc\"],attributes:[{id:\"minecraft:generic.max_health\",base:400}],Health:400f}",
                    CX + 3.0, UY, CZ + 7.0));
            mc.options.setCameraType(FP);
        });
        cs.at(20, () -> {
            cmd("jjk debug domainrun chimera_shadow_garden self 1 420");
            log("SMOKE domain content: Chimera Shadow Garden expansion (stand-in) cast at yaw -35");
        });
        cs.when(22, 34, () -> cineAt(0.3f), "93a_csg_sign_closeup");
        cs.when(34, 46, () -> cineAt(0.95f), "93b_csg_ink_spreading_low");
        cs.when(44, 52, () -> cineAt(1.3f), "93c_csg_title");
        cs.when(52, 72, () -> cineAt(2.0f), "93d_csg_floor_wide");
        cs.at(90, () -> {
            boolean floor = SmokeTenShadows.all(SpellFx.class).stream().anyMatch(f -> "csg_floor".equals(f.kind()));
            log("SMOKE garden floor shape " + (floor ? "present" : "MISSING"));
            if (!floor) log("SMOKE FAIL no csg_floor shape while the garden runs");
            mc.options.setCameraType(BACK);
        });
        cs.press(92, "z", 2, "divine_dogs", 104);
        cs.at(112, () -> {
            long dogs = SmokeTenShadows.all(DivineDog.class).stream().filter(d -> d.distanceToSqr(mc.player) < 14 * 14).count();
            log("SMOKE garden summons: " + dogs + " Divine Dogs");
            if (dogs < 4) log("SMOKE FAIL expected two of each Divine Dog in the garden, found " + dogs);
        });
        cs.shot(114, "93e_csg_dogs_doubled");
        cs.at(116, () -> {
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f %.1f 22", CX - 8, UY, CZ - 6, SmokeTenShadows.yawTo(CX - 8, CZ - 6, CX + 2, CZ + 4)));
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        cs.shot(122, "93f_csg_floor_angled");
        cs.at(124, () -> {
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f %.1f 14", CX + 1, UY, CZ - 3, SmokeTenShadows.yawTo(CX + 1, CZ - 3, CX + 6, CZ + 4)));
        });
        cs.shot(130, "93g_csg_ink_over_steps");
        cs.at(132, () -> { mc.options.hideGui = false; mc.options.setCameraType(BACK); });
        // Shadow Travel in broad daylight: the garden's floor is shadow whatever the light
        cs.press(136, "b", 2, "shadow_travel", 150);
        cs.shot(162, "93h_csg_shadow_travel_daylight");
        cs.press(166, "b", 2, null, 170);
        cs.at(190, () -> cmd("kill @e[type=jjkcraft:divine_dog]"));
        cs.when(440, 470, () -> SmokeTenShadows.all(SpellFx.class).stream().anyMatch(f -> "csg_floor".equals(f.kind()) && f.style() == 1),
                "93i_csg_floor_receding");
        cs.at(480, () -> {
            cmd("kill @e[tag=jjk_dc]");
            cmd("difficulty peaceful");
            cmd("time set 13000");
            cmd("jjk technique jjkcraft:limitless");
            cmd("tp @s 20 -60 0 -90 0");
            mc.options.setCameraType(FP);
            mc.options.hideGui = false;
        });
        cs.commit(482);
    }

    /** True once the running cinematic is at or past {@code sec} (seconds into its full timeline). */
    static boolean cineAt(float sec) {
        if (!CinematicDirector.active()) return false;
        float t = CinematicDirector.time(0);
        if (t >= sec) {
            log(String.format(Locale.ROOT, "SMOKE cinematic %s at %.2f s", CinematicDirector.data().id(), t));
            return true;
        }
        return false;
    }

    static void turnPitch(Minecraft mc, float pitch) {
        if (mc.player == null) return;
        mc.player.setXRot(pitch);
        mc.player.xRotO = pitch;
    }

    static void setReduced(boolean on) {
        if (JjkConfig.CLIENT_SPEC.isLoaded()) JjkConfig.REDUCED_FLASHING.set(on);
    }

    static final CameraType FP = CameraType.FIRST_PERSON, BACK = CameraType.THIRD_PERSON_BACK;
}
