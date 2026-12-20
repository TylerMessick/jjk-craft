package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.idle.SoulIsomer;
import com.tylermessick.jjkcraft.entity.idle.TransfiguredHuman;
import net.minecraft.client.Minecraft;

import java.util.Locale;
import java.util.function.BooleanSupplier;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * M5 smoke section (owner m5-c): Blood Manipulation (bm_), Disaster Flames and Coffin of the Iron Mountain (df_), Idle
 * Transfiguration and Self-Embodiment of Perfection (it_). Every move is cast at least once; travelling moves are also
 * cast at an angle (yaw off the axes) onto a stepped slope; self-buffs are shot from the front; the three cinematics and
 * both domain expansions are shot on their own clocks. The site is its own patch of the flat world at (-80, -60, 80),
 * the caster facing +X at a line of training dummies, the slope beyond them.
 */
final class SmokeTechC {
    private SmokeTechC() {}

    static final double X0 = -80, Y0 = -60, Z0 = 80;

    static String at(double dx, double dy, double dz) {
        return String.format(Locale.ROOT, "%.2f %.2f %.2f", X0 + dx, Y0 + dy, Z0 + dz);
    }

    static void tp(SmokeTenShadows.TL tl, int t, double dx, double dz, float yaw, float pitch) {
        tl.tp(t, X0 + dx, Y0, Z0 + dz, yaw, pitch);
    }

    static long count(Class<? extends net.minecraft.world.entity.Entity> type) {
        return SmokeTenShadows.all(type).size();
    }

    static long kinds(String kind) {
        return SmokeTenShadows.all(SpellFx.class).stream().filter(f -> kind.equals(f.kind())).count();
    }

    static BooleanSupplier has(String kind) {
        return () -> kinds(kind) > 0;
    }

    static BooleanSupplier cine(float sec) {
        return () -> SmokeDomainContent.cineAt(sec);
    }

    /** Cooldowns, CE and health topped up between casts. */
    static void refill(SmokeTenShadows.TL tl, int t) {
        tl.at(t, () -> {
            cmd("jjk debug cooldowns");
            cmd("jjk debug ce 100");
            cmd("effect give @s minecraft:instant_health 1 4 true");
        });
    }

    static void tech(SmokeTenShadows.TL tl, int t, String id) {
        tl.at(t, () -> {
            cmd("jjk domain endall");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:" + id);
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug burnout 0");
            cmd("jjk debug cooldowns");
        });
    }

    static void dummies(SmokeTenShadows.TL tl, int t) {
        tl.at(t, () -> {
            cmd("kill @e[type=jjkcraft:training_dummy,distance=..40]");
            for (int i = 0; i < 3; i++) cmd("summon jjkcraft:training_dummy " + at(7 + i * 3, 0, (i - 1) * 0.6) + " {Rotation:[90.0f,0.0f],Tags:[\"jjk_m5c\"]}");
        });
    }

    static void scene(Minecraft mc) {
        add(1, () -> log("SMOKE section SmokeTechC"));
        SmokeTenShadows.hookHud();
        // ------------------------------------------------------------ the site
        SmokeTenShadows.TL s = new SmokeTenShadows.TL();
        s.at(0, () -> {
            cmd("jjk domain endall");
            cmd("time set 6000");
            cmd("difficulty peaceful");
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %s -90 2", at(0, 0, 0)));
        });
        s.at(10, () -> {
            cmd("fill " + at(-6, -1, -14) + " " + at(30, -1, 14) + " minecraft:grass_block");
            cmd("fill " + at(-6, 0, -14) + " " + at(30, 12, 14) + " minecraft:air");
            for (int i = 0; i < 6; i++) cmd("fill " + at(18 + i, 0, -10) + " " + at(18 + i, i, 10) + " minecraft:stone_bricks");
            cmd("difficulty easy");
        });
        s.commit(20);

        blood(mc);
        flames(mc);
        idle(mc);
        add(4, () -> {
            cmd("jjk domain endall");
            cmd("kill @e[tag=jjk_m5c]");
            cmd("kill @e[type=jjkcraft:transfigured_human]");
            cmd("jjk reset");
            mc.options.hideGui = false;
            mc.options.setCameraType(BACK);
        });
    }

    // ================================================================ Blood Manipulation

    static void blood(Minecraft mc) {
        SmokeTenShadows.TL b = new SmokeTenShadows.TL();
        tech(b, 0, "blood_manipulation");
        dummies(b, 2);
        tp(b, 4, 0, 0, -90, 2);
        b.cam(6, BACK);
        b.shot(10, "bm_00_techbar_blood");
        // Piercing Blood, full charge: the ball compressing, then the cinematic (palms, the cut behind the beam)
        refill(b, 12);
        b.press(16, "z", 26, "piercing_blood", 70);
        b.shot(24, "bm_01a_charge_ball_back");
        b.cam(27, FRONT);
        b.shot(30, "bm_01b_charge_ball_front");
        b.cam(33, BACK);
        b.when(36, 70, cine(0.45f), "bm_01c_cine_palms");
        b.when(40, 80, cine(0.97f), "bm_01d_cine_beam_fires");
        b.when(44, 90, cine(1.12f), "bm_01e_cine_beam_line");
        b.at(92, () -> log("SMOKE piercing blood splashes " + kinds("bm_splash")));
        // early release at an angle onto the slope: no cinematic, the beam and its muzzle ring
        refill(b, 96);
        tp(b, 98, 2, -9, -58, 1);
        b.press(102, "z", 8, "piercing_blood", 130);
        b.when(110, 126, has("bm_beam"), "bm_02a_beam_angled_slope");
        b.at(112, () -> SmokeDriver.turn(mc, 45));
        b.shot(113, "bm_02b_beam_angled_side");
        // Slicing Exorcism into the dummies: the disks leave the hands, cross, cut and bounce
        refill(b, 130);
        tp(b, 132, 0, 0, -90, 3);
        b.press(136, "x", 2, "slicing_exorcism", 170);
        b.when(140, 150, has("bm_disc"), "bm_03a_discs_launch");
        b.at(143, () -> SmokeDriver.turn(mc, 60));
        b.shot(145, "bm_03b_discs_flight_side");
        b.when(146, 170, has("bm_splash"), "bm_03c_disc_cuts");
        // and at an angle onto the slope
        refill(b, 172);
        tp(b, 174, 2, 7, -125, 2);
        b.press(178, "x", 2, "slicing_exorcism", 210);
        b.shot(186, "bm_03d_discs_angled_slope");
        // Flowing Red Scale, self-buff: from the front at its contact frame, then from behind
        refill(b, 212);
        tp(b, 214, 0, 0, -90, 0);
        b.cam(216, FRONT);
        b.press(218, "c", 2, "flowing_red_scale", 250);
        b.shot(232, "bm_04a_scale_front");
        b.cam(240, BACK);
        b.shot(244, "bm_04b_scale_back");
        b.at(246, () -> SmokeDriver.turn(mc, 35));
        b.shot(248, "bm_04c_scale_angled");
        // Supernova: the ring forming, circling (angled), the burst into shrapnel
        refill(b, 252);
        b.at(253, () -> cmd("tp @e[tag=jjk_m5c] " + at(3, 0, 0)));
        tp(b, 254, 0, 0, -90, 8);
        b.cam(256, FRONT);
        b.press(258, "v", 2, "supernova", 300);
        b.shot(270, "bm_05a_orbs_forming_front");
        b.cam(276, BACK);
        b.at(277, () -> SmokeDriver.turn(mc, 35));
        b.shot(282, "bm_05b_orbs_ring_angled");
        b.when(286, 300, has("bm_shrapnel"), "bm_05c_shrapnel_burst");
        b.commit(306);
    }

    // ================================================================ Disaster Flames

    static void flames(Minecraft mc) {
        SmokeTenShadows.TL f = new SmokeTenShadows.TL();
        tech(f, 0, "disaster_flames");
        dummies(f, 2);
        tp(f, 4, 0, 0, -90, 2);
        f.cam(6, BACK);
        f.shot(10, "df_00_techbar_flames");
        // Ember Insects: lift-off from the hand, homing (from the side), the bursts on the dummies
        refill(f, 12);
        f.press(14, "z", 2, "ember_insects", 60);
        f.when(18, 26, has("df_insect"), "df_06a_insects_takeoff");
        f.at(24, () -> SmokeDriver.turn(mc, 70));
        f.shot(26, "df_06b_insects_homing_side");
        f.when(28, 60, has("df_burst"), "df_06c_insects_burst");
        // at an angle onto the slope (no body in the way: they fly to the look point)
        refill(f, 62);
        f.at(63, () -> cmd("kill @e[tag=jjk_m5c]"));
        tp(f, 64, 2, -9, -58, 4);
        f.press(66, "z", 2, "ember_insects", 110);
        f.shot(80, "df_06d_insects_angled_slope");
        // Volcano: the mark cracking open, the eruption, the lava pool; then on the slope
        dummies(f, 112);
        refill(f, 114);
        tp(f, 116, 0, 0, -90, 14);
        f.press(118, "x", 2, "volcano", 170);
        f.when(126, 140, has("df_mark"), "df_07a_mark_cracks");
        f.when(140, 160, has("df_eruption"), "df_07b_eruption");
        f.shot(166, "df_07c_lava_pool");
        refill(f, 172);
        tp(f, 174, 4, -8, -60, 12);
        f.press(176, "x", 2, "volcano", 230);
        f.when(200, 222, has("df_eruption"), "df_07d_eruption_slope");
        // Flame Breath, held: from behind, then from the front, then turned for the side of the cone
        refill(f, 232);
        tp(f, 234, 0, 0, -90, 4);
        f.press(236, "c", 44, "flame_breath", 290);
        f.shot(250, "df_08a_breath_back");
        f.cam(256, FRONT);
        f.shot(262, "df_08b_breath_front");
        f.cam(266, BACK);
        f.at(267, () -> SmokeDriver.turn(mc, 50));
        f.shot(272, "df_08c_breath_angled");
        // Maximum: Meteor, FULL cinematic (hand up, the sky, the fall from wide, impact, dust wall), then the crater
        refill(f, 292);
        tp(f, 294, -10, 0, -90, 2);
        f.press(298, "b", 2, "maximum_meteor", 380);
        f.when(300, 330, cine(0.3f), "df_09a_cine_hand");
        f.when(306, 350, cine(1.05f), "df_09b_cine_sky_meteor");
        f.when(318, 370, cine(1.8f), "df_09c_cine_falling_wide");
        f.when(330, 380, cine(2.52f), "df_09d_cine_impact");
        f.when(336, 390, cine(2.85f), "df_09e_cine_dust_wall");
        f.at(396, () -> SmokeDriver.turn(mc, 25));
        f.at(397, () -> SmokeDomainContent.turnPitch(mc, 22));
        f.shot(400, "df_09f_crater_fire_field");
        // Coffin of the Iron Mountain: expanded for real with a husk and a dummy inside, FULL cinematic, the interior
        f.at(410, () -> {
            cmd("fill " + at(-6, 0, -14) + " " + at(30, 6, 14) + " minecraft:air");
            cmd("fill " + at(-6, -1, -14) + " " + at(30, -4, 14) + " minecraft:grass_block");
            cmd("kill @e[tag=jjk_m5c]");
            cmd("jjk debug cooldowns");
            cmd("jjk debug ce 100");
        });
        tp(f, 412, 0, 0, -55, 4);
        f.at(420, () -> {
            cmd("summon minecraft:husk " + at(4, 0, 3) + " {NoAI:1b,PersistenceRequired:1b,Tags:[\"jjk_m5c\"],attributes:[{id:\"minecraft:generic.max_health\",base:400}],Health:400f}");
            cmd("summon jjkcraft:training_dummy " + at(4, 0, -2) + " {Rotation:[90f,0f],Tags:[\"jjk_m5c\"]}");
            mc.options.setCameraType(FRONT);
        });
        f.at(430, () -> { cmd("jjk domain cast coffin_of_the_iron_mountain"); log("SMOKE m5-c: Coffin of the Iron Mountain expanded at yaw -55"); });
        f.when(432, 460, cine(0.3f), "df_10a_coffin_sign");
        f.when(440, 470, cine(1.0f), "df_10b_coffin_barrier_closing");
        f.when(452, 480, cine(1.6f), "df_10c_coffin_title");
        f.when(460, 500, cine(2.3f), "df_10d_coffin_reveal");
        f.when(470, 520, cine(2.95f), "df_10e_coffin_eyes");
        f.at(530, () -> {
            cmd("jjk domain time 400");
            log("SMOKE coffin interior " + (Interiors.in("jjkcraft:volcano") ? "on" : "OFF") + ", domain phase " + ClientDomainState.phase);
            if (!Interiors.in("jjkcraft:volcano")) log("SMOKE FAIL the Coffin of the Iron Mountain interior is not showing after the expansion");
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        f.shot(536, "df_10f_coffin_lava_floor");
        f.at(538, () -> SmokeDomainContent.turnPitch(mc, 35));
        f.shot(542, "df_10g_coffin_floor_down");
        f.at(544, () -> SmokeDomainContent.turnPitch(mc, -50));
        f.shot(548, "df_10h_coffin_vault");
        f.at(550, () -> { SmokeDomainContent.turnPitch(mc, 5); mc.options.setCameraType(BACK); });
        f.at(552, () -> log("SMOKE coffin sear shapes on occupants: " + kinds("df_sear")));
        f.when(553, 580, has("df_sear"), "df_10i_coffin_sear_husk");
        f.at(582, () -> { cmd("jjk domain end"); mc.options.hideGui = false; });
        f.at(600, () -> log("SMOKE coffin after the domain ended: " + (Interiors.in("jjkcraft:volcano") ? "STILL ON" : "off")));
        f.commit(606);
    }

    // ================================================================ Idle Transfiguration

    static void idle(Minecraft mc) {
        SmokeTenShadows.TL i = new SmokeTenShadows.TL();
        tech(i, 0, "idle_transfiguration");
        i.at(1, () -> { cmd("kill @e[tag=jjk_m5c]"); cmd("jjk domain endall"); });
        dummies(i, 2);
        tp(i, 4, 0, 0, -90, 2);
        // put out the Disaster Flames fire field here, whose smoke would otherwise drift through every Idle shot
        i.at(5, () -> cmd("execute as @p at @s run fill ~-20 ~-6 ~-20 ~20 ~9 ~20 minecraft:air replace minecraft:fire"));
        i.cam(6, BACK);
        i.shot(10, "it_00_techbar_idle");
        // Soul Touch on the first dummy (stepped up to it): the handprint and the soul jolted out of the back
        refill(i, 12);
        tp(i, 14, 5.2, 0, -90, 4);
        i.press(18, "z", 2, "soul_touch", 50);
        i.when(22, 34, has("it_palm"), "it_11a_soul_touch_contact");
        i.at(27, () -> SmokeDriver.turn(mc, 75));
        i.shot(28, "it_11b_soul_touch_side");
        // Transfigured Humans: a villager, a zombie and a skeleton in reach become minions
        i.at(52, () -> {
            cmd("kill @e[tag=jjk_m5c]");
            String fr = ",active_effects:[{id:\"minecraft:fire_resistance\",duration:20000}]";
            cmd("summon minecraft:villager " + at(3, 0, -1.5) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[90f,0f],Tags:[\"jjk_m5c\"]}");
            cmd("summon minecraft:zombie " + at(3.2, 0, 1.6) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[90f,0f],Tags:[\"jjk_m5c\"]" + fr + "}");
            cmd("summon minecraft:skeleton " + at(4.2, 0, 0) + " {NoAI:1b,PersistenceRequired:1b,Rotation:[90f,0f],Tags:[\"jjk_m5c\"]" + fr + "}");
        });
        tp(i, 54, 0, 0, -90, 8);
        for (int k = 0; k < 3; k++) {
            int t0 = 60 + k * 34;
            refill(i, t0);
            i.press(t0 + 2, "x", 2, "transfigured_humans", t0 + 30);
            if (k == 0) {
                i.when(t0 + 8, t0 + 18, has("it_transfig"), "it_12a_transfig_twist");
                i.when(t0 + 18, t0 + 32, () -> count(TransfiguredHuman.class) > 0, "it_12b_transfigured_rising");
            }
        }
        i.at(164, () -> log("SMOKE transfigured humans: " + count(TransfiguredHuman.class)));
        i.cam(166, FRONT);
        i.at(167, () -> SmokeDriver.turn(mc, 180));
        i.shot(180, "it_12c_transfigured_group");
        i.at(181, () -> SmokeDriver.turn(mc, 180));
        i.cam(182, BACK);
        // Polymorphic Soul Isomer: the minions fold and fly at the dummies, cast at an angle
        dummies(i, 186);
        refill(i, 188);
        tp(i, 190, 0, -3, -70, 4);
        i.press(194, "c", 2, "polymorphic_soul_isomer", 250);
        i.when(198, 220, () -> count(SoulIsomer.class) > 0, "it_13a_isomer_launch");
        i.at(206, () -> SmokeDriver.turn(mc, 60));
        i.shot(208, "it_13b_isomer_flight_side");
        i.when(210, 250, has("it_burst"), "it_13c_isomer_burst");
        // Body Repel: each form from the front (self), the wings while gliding, then back to its own shape
        refill(i, 252);
        tp(i, 254, 0, 0, -90, 0);
        i.cam(256, FRONT);
        i.press(258, "v", 2, "body_repel", 280);
        i.shot(270, "it_14a_blade_arm_front");
        i.cam(272, BACK);
        i.at(273, () -> SmokeDriver.turn(mc, 40));
        i.shot(276, "it_14b_blade_arm_angled");
        refill(i, 282);
        i.press(284, "v", 2, "body_repel", 306);
        i.shot(298, "it_14c_wings_back");
        i.at(300, () -> cmd(String.format(Locale.ROOT, "tp @s %s -90 10", at(0, 12, 0))));
        i.shot(312, "it_14d_wings_glide");
        refill(i, 330);
        i.cam(332, FRONT);
        i.press(334, "v", 2, "body_repel", 356);
        i.shot(348, "it_14e_spike_shell_front");
        refill(i, 358);
        i.press(360, "v", 2, "body_repel", 380);
        i.cam(382, BACK);
        // Instant Spirit Body: FULL cinematic (the fold, the new face, the wide), then the body from the front and back
        refill(i, 386);
        tp(i, 388, 0, 0, -90, 2);
        i.press(392, "b", 2, "instant_spirit_body", 460);
        i.when(394, 420, cine(0.5f), "it_15a_cine_fold");
        i.when(400, 440, cine(1.45f), "it_15b_cine_face");
        i.when(410, 450, cine(2.2f), "it_15c_cine_wide");
        i.cam(462, FRONT);
        i.shot(468, "it_15d_spirit_body_front");
        i.cam(470, BACK);
        i.shot(474, "it_15e_spirit_body_back");
        // Self-Embodiment of Perfection: expanded with a golem and a dummy inside, the cinematic, the ribcage of hands
        i.at(480, () -> {
            cmd("kill @e[tag=jjk_m5c]");
            cmd("kill @e[type=jjkcraft:transfigured_human]");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:idle_transfiguration");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug cooldowns");
        });
        tp(i, 484, 0, 0, 35, 4);
        i.at(490, () -> {
            cmd("summon minecraft:iron_golem " + at(-2.5, 0, 3.5) + " {NoAI:1b,PersistenceRequired:1b,Tags:[\"jjk_m5c\"],attributes:[{id:\"minecraft:generic.max_health\",base:400}],Health:400f}");
            cmd("summon jjkcraft:training_dummy " + at(1, 0, 4) + " {Rotation:[215f,0f],Tags:[\"jjk_m5c\"]}");
            mc.options.setCameraType(FRONT);
        });
        i.at(500, () -> { cmd("jjk domain cast self_embodiment_of_perfection"); log("SMOKE m5-c: Self-Embodiment of Perfection expanded at yaw 35"); });
        i.when(502, 530, cine(0.3f), "it_16a_perfection_sign");
        i.when(510, 540, cine(1.0f), "it_16b_perfection_barrier_closing");
        i.when(522, 550, cine(1.6f), "it_16c_perfection_title");
        i.when(530, 570, cine(2.3f), "it_16d_perfection_reveal");
        i.at(600, () -> {
            cmd("jjk domain time 400");
            log("SMOKE perfection interior " + (Interiors.in("jjkcraft:hands_ribcage") ? "on" : "OFF") + ", domain phase " + ClientDomainState.phase);
            if (!Interiors.in("jjkcraft:hands_ribcage")) log("SMOKE FAIL the Self-Embodiment of Perfection interior is not showing after the expansion");
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        i.at(602, () -> SmokeDomainContent.turnPitch(mc, -30));
        i.shot(606, "it_16e_ribcage_overhead");
        i.at(608, () -> { SmokeDomainContent.turnPitch(mc, -8); SmokeDriver.turn(mc, 140); });
        i.shot(612, "it_16f_ribcage_wall");
        i.at(614, () -> { SmokeDriver.turn(mc, -140); SmokeDomainContent.turnPitch(mc, 10); });
        i.at(616, () -> log("SMOKE soul marks on occupants: " + kinds("it_soul_mark")));
        i.when(617, 650, has("it_soul_mark"), "it_16g_soul_marks_golem");
        i.at(652, () -> { cmd("jjk domain end"); mc.options.hideGui = false; mc.options.setCameraType(BACK); });
        i.at(672, () -> log("SMOKE perfection after the domain ended: " + (Interiors.in("jjkcraft:hands_ribcage") ? "STILL ON" : "off")));
        i.commit(676);
    }
}
