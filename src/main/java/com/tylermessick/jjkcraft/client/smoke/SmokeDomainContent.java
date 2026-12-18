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
 * expansion cinematics and the information-overload screen, all on real domains (the core's /jjk domain cast and
 * /jjk domain dummy, /jjk domain barrier to crack and break a shell). Shots are numbered 9x. The Unlimited Void cast faces yaw 35 and the garden yaw -35 (off the axes, as section 8 asks), and
 * the garden floor spreads over a stepped bank so it is seen pouring down risers.
 */
final class SmokeDomainContent {
    private SmokeDomainContent() {}

    static final double UX = 60, UY = -60, UZ = -30;   // Unlimited Void site
    static final double BX = 100, BZ = 0;               // barrier site
    static final double CX = 60, CZ = 30;               // Chimera Shadow Garden site

    static void scene(Minecraft mc) {
        SmokeTenShadows.hookHud();
        // ------------------------------------------------------------ Unlimited Void: expanded for real, FULL cinematic, cast at yaw 35
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:limitless");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            cmd("difficulty easy");
            cmd("time set 6000");
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 35 4", UX, UY, UZ));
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
            mc.options.setCameraType(FRONT);
            cmd("jjk domain cast unlimited_void");
            log("SMOKE domain content: Unlimited Void expanded at yaw 35");
        });
        uv.shot(7, "90a_uv_casting_sign");
        uv.when(10, 30, () -> cineAt(0.3f), "90b_uv_sign_closeup");
        uv.when(20, 44, () -> cineAt(1.0f), "90c_uv_barrier_closing_wide");
        uv.when(36, 54, () -> cineAt(1.68f), "90d_uv_black_title");
        uv.when(46, 70, () -> cineAt(2.3f), "90e_uv_void_reveal");
        uv.when(62, 90, () -> cineAt(3.25f), "90f_uv_eyes");
        uv.when(72, 100, () -> cineAt(3.75f), "90g_uv_release");
        uv.at(104, () -> {
            cmd("jjk domain time 400");
            log("SMOKE void interior " + (Interiors.in(Interiors.VOID) ? "on" : "OFF") + ", domain phase " + ClientDomainState.phase);
            if (!Interiors.in(Interiors.VOID)) log("SMOKE FAIL the Unlimited Void interior is not showing after the expansion");
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        // the frozen husk and dummy: light pouring into their heads
        uv.at(110, () -> {
            long held = SmokeTenShadows.all(SpellFx.class).stream().filter(f -> "uv_overload".equals(f.kind())).count();
            log("SMOKE overload shapes on frozen bodies: " + held);
            if (held < 2) log("SMOKE FAIL expected the husk and the dummy frozen with overload shapes, found " + held);
        });
        uv.shot(112, "90h_uv_frozen_husk");
        uv.at(114, () -> mc.options.setCameraType(BACK));
        uv.shot(118, "90i_uv_mirror_back");
        uv.at(120, () -> { mc.options.setCameraType(FP); turnPitch(mc, 38); });
        uv.shot(124, "90j_uv_mirror_down");
        uv.at(126, () -> turnPitch(mc, -55));
        uv.shot(130, "90k_uv_galaxies_up");
        uv.at(132, () -> { turnPitch(mc, 2); SmokeDriver.turn(mc, 150); });
        uv.shot(136, "90l_uv_horizon_rim_shell");
        uv.at(138, () -> { SmokeDriver.turn(mc, -150); cmd("jjk domain end"); });
        uv.shot(142, "90m_uv_collapse_shards");
        uv.at(150, () -> mc.options.hideGui = false);
        uv.at(170, () -> log("SMOKE void after the domain ended: " + (Interiors.in(Interiors.VOID) ? "STILL ON" : "off")));
        uv.commit(172);

        // ------------------------------------------------------------ the overload screen, as a frozen player sees it (a dummy casts)
        SmokeTenShadows.TL ov = new SmokeTenShadows.TL();
        ov.at(0, () -> {
            cmd("kill @e[tag=jjk_dc]");
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 90 0", UX, UY, UZ));
            cmd(String.format(Locale.ROOT, "jjk domain dummy unlimited_void 3 %.1f %.1f %.1f 270", UX - 5, UY, UZ));
            mc.options.setCameraType(FP);
            mc.options.hideGui = false;
        });
        ov.at(56, () -> {
            log("SMOKE overload screen " + (Overload.screenOn() ? "on" : "OFF") + ", cinematic locked " + CinematicDirector.locked());
            if (!Overload.screenOn()) log("SMOKE FAIL no information-overload screen on the frozen player");
        });
        ov.shot(58, "91a_overload_screen");
        ov.shot(86, "91b_overload_mid");
        ov.when(112, 140, () -> !Overload.screenOn(), "91c_overload_free_second");
        ov.when(130, 170, Overload::screenOn, "91d_overload_again");
        ov.at(172, () -> setReduced(true));
        ov.shot(176, "91e_overload_reduced_flashing");
        ov.at(178, () -> {
            setReduced(false);
            cmd("jjk domain endall");
        });
        ov.commit(210);

        // ------------------------------------------------------------ a barrier from outside: closing, cracked, broken and shattering
        SmokeTenShadows.TL br = new SmokeTenShadows.TL();
        br.at(0, () -> {
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 90 -8", BX + 52, UY, BZ));
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        br.at(20, () -> cmd(String.format(Locale.ROOT, "jjk domain dummy unlimited_void 5 %.1f %.1f %.1f 90", BX, UY, BZ)));
        br.when(30, 60, () -> cineAt(0.95f), "92a_barrier_closing");
        br.when(40, 70, () -> cineAt(1.35f), "92b_barrier_closing_top");
        br.shot(80, "92c_barrier_closed");
        br.at(82, () -> {
            // at an angle, from the south-east, and struck from outside
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 135 -10", BX + 38, UY, BZ + 38));
            cmd("jjk domain barrier outer 60");
        });
        br.shot(90, "92d_barrier_cracked_angled");
        br.at(92, () -> cmd("jjk domain barrier outer 40"));
        br.shot(98, "92e_barrier_cracked_heavy");
        br.at(100, () -> cmd("jjk domain barrier outer 60"));
        br.shot(103, "92f_barrier_shatter_start");
        br.shot(110, "92g_barrier_shattering");
        br.shot(122, "92h_barrier_shards_falling");
        br.at(140, () -> {
            cmd("jjk domain endall");
            cmd("kill @e[type=jjkcraft:training_dummy]");
            mc.options.hideGui = false;
        });
        br.commit(150);

        // ------------------------------------------------------------ Chimera Shadow Garden: in place, FULL cinematic at yaw -35 by a stepped bank
        SmokeTenShadows.TL cs = new SmokeTenShadows.TL();
        cs.at(0, () -> {
            cmd("jjk technique jjkcraft:ten_shadows");
            cmd("jjk debug shikigami_restore");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            // a bank stepping up toward +X ahead-right of the cast, so the ink pours down its risers
            for (int i = 0; i < 4; i++)
                cmd(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", (int) CX + 4 + i, (int) UY, (int) CZ - 2, (int) CX + 4 + i, (int) UY + i, (int) CZ + 10));
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f -35 4", CX, UY, CZ));
            cmd(String.format(Locale.ROOT, "summon minecraft:husk %.1f %.1f %.1f {NoAI:1b,PersistenceRequired:1b,Rotation:[145f,0f],Tags:[\"jjk_dc\"],attributes:[{id:\"minecraft:generic.max_health\",base:400}],Health:400f}",
                    CX + 3.0, UY, CZ + 7.0));
            mc.options.setCameraType(FRONT);
        });
        cs.at(20, () -> {
            cmd("jjk domain cast chimera_shadow_garden");
            log("SMOKE domain content: Chimera Shadow Garden expanded at yaw -35");
        });
        cs.shot(27, "93a_csg_casting_sign");
        cs.when(30, 50, () -> cineAt(0.3f), "93b_csg_sign_closeup");
        cs.when(40, 62, () -> cineAt(0.95f), "93c_csg_ink_spreading_low");
        cs.when(50, 70, () -> cineAt(1.3f), "93d_csg_title");
        cs.when(60, 90, () -> cineAt(2.0f), "93e_csg_floor_wide");
        cs.at(110, () -> {
            cmd("jjk domain time 600");
            boolean floor = SmokeTenShadows.all(SpellFx.class).stream().anyMatch(f -> "csg_floor".equals(f.kind()));
            log("SMOKE garden floor shape " + (floor ? "present" : "MISSING"));
            if (!floor) log("SMOKE FAIL no csg_floor shape while the garden runs");
            mc.options.setCameraType(BACK);
        });
        cs.press(112, "z", 2, "divine_dogs", 124);
        cs.at(132, () -> {
            long dogs = SmokeTenShadows.all(DivineDog.class).stream().filter(d -> d.distanceToSqr(mc.player) < 14 * 14).count();
            log("SMOKE garden summons: " + dogs + " Divine Dogs");
            if (dogs < 4) log("SMOKE FAIL expected two of each Divine Dog in the garden, found " + dogs);
        });
        cs.shot(134, "93f_csg_dogs_doubled");
        cs.at(136, () -> {
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f %.1f 22", CX - 8, UY, CZ - 6, SmokeTenShadows.yawTo(CX - 8, CZ - 6, CX + 2, CZ + 4)));
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        cs.shot(142, "93g_csg_floor_angled");
        cs.at(144, () -> cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f %.1f 14", CX + 1, UY, CZ - 3, SmokeTenShadows.yawTo(CX + 1, CZ - 3, CX + 6, CZ + 4))));
        cs.shot(150, "93h_csg_ink_over_steps");
        cs.at(152, () -> { mc.options.hideGui = false; mc.options.setCameraType(BACK); });
        // Shadow Travel in broad daylight: the garden's floor is shadow whatever the light
        cs.press(156, "b", 2, "shadow_travel", 170);
        cs.shot(182, "93i_csg_shadow_travel_daylight");
        cs.press(186, "b", 2, null, 190);
        cs.at(206, () -> {
            cmd("kill @e[type=jjkcraft:divine_dog]");
            cmd("jjk domain end");
        });
        cs.when(208, 236, () -> SmokeTenShadows.all(SpellFx.class).stream().anyMatch(f -> "csg_floor".equals(f.kind()) && f.style() == 1),
                "93j_csg_floor_receding");
        cs.at(240, () -> {
            cmd("jjk domain endall");
            cmd("kill @e[tag=jjk_dc]");
            cmd("difficulty peaceful");
            cmd("time set 13000");
            cmd("jjk debug burnout 0");
            cmd("jjk technique jjkcraft:limitless");
            cmd("execute in minecraft:overworld run tp @s 20 -60 0 -90 0");
            mc.options.setCameraType(FP);
            mc.options.hideGui = false;
        });
        cs.commit(244);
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

    static final CameraType FP = CameraType.FIRST_PERSON, BACK = CameraType.THIRD_PERSON_BACK, FRONT = CameraType.THIRD_PERSON_FRONT;
}
