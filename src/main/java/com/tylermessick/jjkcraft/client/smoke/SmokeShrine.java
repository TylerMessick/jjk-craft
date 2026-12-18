package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.client.domain.DomainClient;
import com.tylermessick.jjkcraft.client.domain.Interiors;
import com.tylermessick.jjkcraft.client.shrine.ShrineClient;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.shrine.Sr;
import net.minecraft.client.Minecraft;

import java.util.Locale;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * M5 smoke section: Shrine and fingers (owner m5-shrine). Shots sr_NN_* (moves, Malevolent Shrine) and fg_NN_* (fingers,
 * Takeover). Site (SX, SZ) west of the shared areas, in daylight so the dark grooves read: a stone-brick wall east of the
 * player (+X) with a training dummy before it, a stepped dirt slope to the south-east (rising toward -Z) for the angled
 * casts, open grass to the west for Fuga and further south for Malevolent Shrine. Everything built here is removed at the end.
 */
final class SmokeShrine {
    private SmokeShrine() {}

    static final double SX = -160, SY = -60, SZ = 160;

    static String tp(double x, double z, float yaw, float pitch) {
        return String.format(Locale.ROOT, "tp @s %.2f %.1f %.2f %.1f %.1f", x, SY, z, yaw, pitch);
    }

    static String dummy(double x, double z, float yaw) {
        return String.format(Locale.ROOT, "summon jjkcraft:training_dummy %.2f %.1f %.2f {Rotation:[%.1ff,0f],Tags:[\"jjk_sr\"]}", x, SY, z, yaw);
    }

    /** True while a Shrine shape of {@code kind} is between {@code lo} and {@code hi} ticks old on this client. */
    static boolean fx(String kind, int lo, int hi) {
        for (SpellFx f : SmokeTenShadows.all(SpellFx.class)) {
            if (kind.equals(f.kind()) && f.tickCount >= lo && f.tickCount <= hi) return true;
        }
        return false;
    }

    static void ready() {
        cmd("jjk debug cooldowns");
        cmd("jjk debug ce 100");
        cmd("jjk debug burnout 0");
    }

    static void clearFull(Minecraft mc) {
        var srv = mc.getSingleplayerServer();
        if (srv != null) srv.execute(com.tylermessick.jjkcraft.cinematic.CinematicLock::clear);
    }

    static void scene(Minecraft mc) {
        add(1, () -> log("SMOKE section SmokeShrine"));
        SmokeTenShadows.hookHud();
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("jjk reset");
            cmd("jjk technique jjkcraft:shrine");
            cmd("jjk debug origin vessel");
            cmd("jjk debug grade 5");
            cmd("shrine fingers 0");
            ready();
            cmd("difficulty easy");
            cmd("gamerule doMobSpawning false");
            cmd("time set 1000");
            cmd(tp(SX, SZ, -90, 4));
            mc.options.setCameraType(FRONT);
        });
        add(40, () -> {
            // the wall east, the slope south-east, the dummy before the wall
            cmd(String.format(Locale.ROOT, "fill %d -60 %d %d -55 %d minecraft:stone_bricks", (int) SX + 14, (int) SZ - 8, (int) SX + 15, (int) SZ + 8));
            SmokeLimitless.ramp((int) SX + 3, (int) SZ - 18, (int) SX + 15, (int) SZ - 7, 5, 2, false);
            cmd(dummy(SX + 7.5, SZ + 0.5, 90));
        });

        // ------------------------------------------------------------ fingers and Takeover
        SmokeTenShadows.TL f = new SmokeTenShadows.TL();
        f.at(0, () -> {
            // 40 HP first: a non-Vessel's finger costs 20 of them
            cmd("attribute @s minecraft:generic.max_health base set 40");
            cmd("effect give @s minecraft:instant_health 1 9");
        });
        f.at(4, () -> { cmd("jjk debug origin sorcerer"); cmd("shrine eat 0"); log("SMOKE finger eaten by a Sorcerer"); });
        f.shot(10, "fg_01_non_vessel_rejected");
        f.at(12, () -> { cmd("jjk debug origin vessel"); cmd("effect give @s minecraft:instant_health 1 4"); cmd("shrine fingers 0"); });
        f.at(22, () -> { cmd("shrine eat 0"); log("SMOKE finger 1 eaten by the Vessel"); });
        f.shot(30, "fg_02_first_finger_flare");
        f.cam(34, FP);
        f.shot(38, "fg_03_techbar_one_finger");
        f.at(42, () -> { cmd("shrine fingers 9"); cmd("shrine eat 9"); });
        f.shot(48, "fg_04_tenth_finger_domain");
        f.at(52, () -> cmd("shrine fingers 20"));
        f.shot(58, "fg_05_twenty_pips");
        f.at(62, () -> {
            cmd(String.format(Locale.ROOT, "summon minecraft:husk %.2f %.1f %.2f {NoAI:1b,PersistenceRequired:1b,Rotation:[90f,0f],Tags:[\"jjk_sr\"],attributes:[{id:\"minecraft:generic.max_health\",base:300}],Health:300f}",
                    SX + 4.5, SY, SZ - 3.0));
            cmd("shrine takeover 160");
            log("SMOKE takeover forced for 160t");
        });
        f.cam(66, FRONT);
        f.shot(74, "fg_06_takeover_front");
        f.at(76, () -> {
            if (!ShrineClient.takenOver()) log("SMOKE FAIL the client was not told about the Takeover");
            else log("SMOKE takeover on the client, input locked");
        });
        f.cam(80, FP);
        f.shot(90, "fg_07_takeover_red_view");
        f.cam(96, BACK);
        f.shot(130, "fg_08_takeover_strikes");
        f.at(140, () -> { cmd("shrine takeover end"); cmd("kill @e[tag=jjk_sr,type=minecraft:husk]"); });
        f.shot(148, "fg_09_takeover_ended");
        f.at(150, () -> {
            if (ShrineClient.takenOver()) log("SMOKE FAIL the Takeover did not end on the client");
            cmd("attribute @s minecraft:generic.max_health base set 20");
            cmd("effect give @s minecraft:instant_health 1 4");
        });
        f.commit(154);

        // ------------------------------------------------------------ Dismantle, Cleave, Dismantle Web
        SmokeTenShadows.TL m = new SmokeTenShadows.TL();
        m.at(0, () -> { ready(); cmd(tp(SX, SZ, -90, 2)); mc.options.setCameraType(BACK); SmokeLimitless.cinematics("full"); });
        m.press(4, "z", 2, "dismantle", 18);
        m.when(6, 14, () -> fx(Sr.CUT, 0, 1), "sr_01_dismantle_line");
        m.shot(16, "sr_02_dismantle_grooves");
        m.at(20, () -> { ready(); SmokeLimitless.face(mc, -90, 6); });
        m.press(22, "z", 2, null, 0);
        m.when(24, 32, () -> fx(Sr.CUT, 0, 1), "sr_03_dismantle_second_line");
        m.cam(36, FP);
        m.shot(40, "sr_04_dismantle_x_on_wall");
        // at an angle, onto the slope
        m.at(44, () -> {
            ready();
            float yaw = SmokeTenShadows.yawTo(SX, SZ, SX + 9, SZ - 13);
            cmd(tp(SX, SZ, yaw, 14));
            mc.options.setCameraType(BACK);
        });
        m.at(48, () -> SmokeLimitless.logFacing(mc, "dismantle onto the slope"));
        m.press(50, "z", 2, null, 0);
        m.when(52, 60, () -> fx(Sr.CUT, 0, 1), "sr_05_dismantle_slope_angle");
        m.cam(62, FP);
        m.shot(66, "sr_06_dismantle_slope_grooves");
        // Cleave on the dummy, close
        m.at(70, () -> { ready(); cmd(tp(SX + 5.6, SZ + 0.5, -90, 12)); mc.options.setCameraType(BACK); });
        m.press(76, "x", 2, "cleave", 92);
        m.when(80, 88, () -> fx(Sr.CLEAVE, 1, 2), "sr_07_cleave_contact");
        m.at(88, () -> SmokeDriver.turn(mc, 70));
        m.shot(90, "sr_08_cleave_star_side");
        // Dismantle Web onto the dummy in front of the wall
        m.at(94, () -> cmd(dummy(SX + 12.3, SZ + 3.5, 90)));
        m.at(96, () -> { ready(); cmd(tp(SX - 2, SZ + 3.5, -90, 0)); mc.options.setCameraType(BACK); });
        m.press(100, "c", 2, "dismantle_web", 130);
        m.when(104, 114, () -> fx(Sr.WEB, 2, 3), "sr_09_web_flight");
        m.when(108, 124, () -> fx(Sr.WEB, 6, 7), "sr_10_web_cuts");
        m.cam(128, FP);
        m.shot(134, "sr_11_web_lattice_carved");
        m.commit(138);

        // ------------------------------------------------------------ Fuga: FULL cinematic west over open grass, then off at an angle
        SmokeTenShadows.TL fu = new SmokeTenShadows.TL();
        fu.at(0, () -> {
            ready();
            cmd(dummy(SX - 20.5, SZ + 0.5, -90));
            cmd(tp(SX, SZ, 90, 3));
            mc.options.setCameraType(BACK);
            clearFull(mc);
        });
        fu.press(8, "v", 2, "fuga", 30);
        fu.when(10, 40, () -> SmokeDomainContent.cineAt(0.25f), "sr_12_fuga_palm_fire");
        fu.when(20, 54, () -> SmokeDomainContent.cineAt(0.95f), "sr_13_fuga_bow_side");
        fu.when(30, 66, () -> SmokeDomainContent.cineAt(1.58f), "sr_14_fuga_arrow_flight");
        fu.when(36, 72, () -> SmokeDomainContent.cineAt(1.9f), "sr_15_fuga_dome_wide");
        fu.when(44, 84, () -> SmokeDomainContent.cineAt(2.5f), "sr_16_fuga_blast");
        fu.shot(110, "sr_17_fuga_fire_field");
        fu.cam(112, FRONT);
        fu.shot(116, "sr_18_fuga_field_front");
        // cinematics off, at an angle onto the slope: the bow in the world from the front, then the blast on the steps
        fu.at(120, () -> {
            ready();
            SmokeLimitless.cinematics("off");
            float yaw = SmokeTenShadows.yawTo(SX, SZ, SX + 9, SZ - 14);
            cmd(tp(SX, SZ, yaw, 12));
            mc.options.setCameraType(FRONT);
        });
        fu.at(124, () -> SmokeLimitless.logFacing(mc, "fuga onto the slope"));
        fu.press(126, "v", 2, null, 0);
        fu.shot(140, "sr_19_fuga_bow_front_world");
        fu.shot(148, "sr_20_fuga_drawn");
        fu.cam(156, BACK);
        fu.shot(170, "sr_21_fuga_slope_blast");
        fu.commit(176);

        // ------------------------------------------------------------ World-Cutting Slash: at the wall, then onto the slope
        SmokeTenShadows.TL w = new SmokeTenShadows.TL();
        w.at(0, () -> {
            ready();
            SmokeLimitless.cinematics("full");
            cmd("kill @e[tag=jjk_sr]");
            cmd(dummy(SX + 9.5, SZ + 1.5, 90));
            cmd(dummy(SX + 6.5, SZ - 2.5, 90));
            cmd(tp(SX, SZ, -90, 3));
            mc.options.setCameraType(BACK);
            clearFull(mc);
        });
        w.press(6, "b", 2, "world_cutting_slash", 30);
        w.when(8, 40, () -> SmokeDomainContent.cineAt(0.4f), "sr_22_world_sign_closeup");
        w.when(20, 60, () -> SmokeDomainContent.cineAt(1.35f), "sr_23_world_chant_low");
        w.when(40, 76, () -> ShrineClient.splitFrames > 0 && ShrineClient.splitFrames <= 3, "sr_24_world_screen_split");
        w.when(44, 80, () -> SmokeDomainContent.cineAt(2.25f), "sr_25_world_cut_wide");
        w.shot(96, "sr_26_world_slice_after");
        w.cam(98, FP);
        w.at(98, () -> SmokeLimitless.face(mc, -90, 22));
        w.shot(102, "sr_27_world_slice_ground");
        w.at(106, () -> {
            ready();
            SmokeLimitless.cinematics("off");
            float yaw = SmokeTenShadows.yawTo(SX, SZ, SX + 8, SZ - 15);
            cmd(tp(SX, SZ, yaw, 10));
            mc.options.setCameraType(BACK);
        });
        w.at(110, () -> SmokeLimitless.logFacing(mc, "world cut onto the slope"));
        w.press(112, "b", 2, null, 0);
        w.when(150, 160, () -> fx(Sr.WORLD_CUT, 0, 2), "sr_28_world_slope_angle");
        w.shot(176, "sr_29_world_slope_after");
        w.at(178, () -> SmokeLimitless.cinematics("full"));
        w.commit(180);

        // ------------------------------------------------------------ Malevolent Shrine: expanded for real (hold G), FULL cinematic
        double DX = SX, DZ = SZ + 34;
        SmokeTenShadows.TL d = new SmokeTenShadows.TL();
        d.at(0, () -> {
            ready();
            cmd("kill @e[tag=jjk_sr]");
            cmd(tp(DX, DZ, -60, 4));
            mc.options.setCameraType(FRONT);
        });
        d.at(20, () -> {
            cmd(dummy(DX + 7, DZ + 4, 120));
            cmd(dummy(DX + 9, DZ - 3, 100));
            cmd(String.format(Locale.ROOT, "summon minecraft:husk %.2f %.1f %.2f {NoAI:1b,PersistenceRequired:1b,Rotation:[110f,0f],Tags:[\"jjk_sr\"],attributes:[{id:\"minecraft:generic.max_health\",base:500}],Health:500f}",
                    DX + 12, SY, DZ + 1));
            clearFull(mc);
        });
        d.at(30, () -> { DomainClient.forceHold = true; log("SMOKE domain key held (Malevolent Shrine)"); });
        d.shot(38, "sr_30_shrine_casting_sign");
        d.at(48, () -> DomainClient.forceHold = false);
        d.when(44, 80, () -> SmokeDomainContent.cineAt(0.3f), "sr_31_shrine_sign_low");
        d.when(54, 96, () -> SmokeDomainContent.cineAt(1.15f), "sr_32_shrine_cracks");
        d.when(70, 110, () -> SmokeDomainContent.cineAt(2.1f), "sr_33_shrine_rising");
        d.when(80, 124, () -> SmokeDomainContent.cineAt(2.75f), "sr_34_shrine_title_aerial");
        d.when(96, 140, () -> SmokeDomainContent.cineAt(3.55f), "sr_35_shrine_first_slashes");
        d.at(150, () -> log("SMOKE malevolent shrine: domain " + ClientDomainState.domainId + " phase " + ClientDomainState.phase
                + ", interior " + (Interiors.in(ShrineClient.INTERIOR) ? "on" : "OFF")));
        d.at(152, () -> { if (!Interiors.in(ShrineClient.INTERIOR)) log("SMOKE FAIL the Malevolent Shrine interior is not showing"); });
        d.cam(152, FRONT);
        d.shot(170, "sr_36_shrine_storm_front");
        d.cam(172, BACK);
        d.shot(182, "sr_37_shrine_storm_back");
        d.at(184, () -> {
            cmd(String.format(Locale.ROOT, "tp @s %.2f %.1f %.2f %.1f %.1f", DX - 14, SY + 9, DZ + 14, -135f, 22f));
            mc.options.setCameraType(FP);
            SmokeTenShadows.hudOff = true;
        });
        d.shot(196, "sr_38_shrine_aerial");
        d.at(198, () -> cmd(String.format(Locale.ROOT, "tp @s %.2f %.1f %.2f %.1f %.1f", DX + 3, SY, DZ + 3, 60f, 50f)));
        d.shot(208, "sr_39_shrine_ground_diced");
        d.at(210, () -> { SmokeTenShadows.hudOff = false; cmd(tp(DX + 1, DZ, -80, 4)); mc.options.setCameraType(BACK); });
        d.at(214, () -> { cmd("jjk domain end"); log("SMOKE malevolent shrine ended (20 fingers: closing Fuga)"); });
        d.when(216, 250, () -> fx(Sr.FUGA_DRAW, 20, 24), "sr_40_shrine_closing_fuga_bow");
        d.when(240, 270, () -> fx(Sr.FUGA_BLAST, 2, 4), "sr_41_shrine_closing_fuga_blast");
        d.commit(300);

        // ------------------------------------------------------------ clean up what this section built
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("kill @e[tag=jjk_sr]");
            cmd(String.format(Locale.ROOT, "fill %d -60 %d %d -55 %d minecraft:air", (int) SX + 14, (int) SZ - 8, (int) SX + 15, (int) SZ + 8));
            cmd(String.format(Locale.ROOT, "fill %d -60 %d %d -56 %d minecraft:air", (int) SX + 3, (int) SZ - 18, (int) SX + 15, (int) SZ - 7));
            SmokeLimitless.cinematics("full");
            SmokeTenShadows.hudOff = false;
            cmd("shrine takeover end");
            cmd("jjk reset");
            cmd("time set 13000");
            mc.options.setCameraType(FP);
            log("SMOKE section SmokeShrine done");
        });
    }
}
