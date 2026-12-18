package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cast.CastKeys;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.strawdoll.StrawDollProps;
import com.tylermessick.jjkcraft.move.strawdoll.StrawDollMoves;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Straw Doll section of the CI smoke scene: Nail Volley at an angle onto the slope (the strike, nails in flight, nails
 * bitten into stone), a second volley into the dummy (embedded nails, the Remnant flying back), Hairpin from the side
 * (primed nails, the ripple of bursts), Resonance through a wall (every cinematic beat), the refusal without a
 * Remnant, and Hammer Slam on a villager at an angle (wind-up, smear, impact frame, launch).
 */
final class SmokeStrawDoll {
    private SmokeStrawDoll() {}

    static void scene(Minecraft mc) {
        // Earlier sections leave living things about (the flat world's own horses and chickens, anything that spawned
        // during the night on easy): a Hairpin burst or a nail that catches one tears off a second Remnant, and
        // Resonance then has two owners to choose from. Name them in the log, then take them out of the scene.
        add(2, () -> {
            log("SMOKE straw doll: living things in the scene before the section: " + livingAround(mc));
            cmd("tp @e[type=!minecraft:player,type=!jjkcraft:training_dummy,type=!jjkcraft:spell_fx,distance=..96] 0 -250 0");
            cmd("kill @e[type=minecraft:item]");
            cmd("kill @e[type=minecraft:experience_orb]");
            cmd("clear @s jjkcraft:remnant");
            // the ground in front of the slope whole again (an earlier section leaves a pit by the start point)
            cmd("fill 10 -63 -12 26 -62 12 minecraft:dirt replace minecraft:air");
            cmd("fill 10 -61 -12 26 -61 12 minecraft:grass_block replace minecraft:air");
            // exactly one dummy, where this section expects it
            cmd("kill @e[type=jjkcraft:training_dummy]");
            cmd("summon jjkcraft:training_dummy 24 -60 1 {Rotation:[90.0f,0.0f]}");
        });
        add(10, () -> {
            cmd("jjk reset");
            cmd("time set 6000");
            cmd("jjk technique jjkcraft:straw_doll");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("jjk debug cooldowns");
            cmd("tp @s 20 -60 0 -90 4");
            mc.options.setCameraType(BACK);
        });
        add(10, () -> shot("60_techbar_straw_doll"));

        // Nail Volley, 35 degrees off +X onto the stepped slope
        add(4, () -> cmd("tp @s 20 -60 0 -55 9"));
        multi(mc, "z", "nail_volley", BACK, new int[]{4, 6, 9, 20},
                "61a_volley_strike_angled", "61b_volley_in_flight_angled", "61c_volley_landing_angled", "61d_volley_embedded_slope");

        // the same volley seen from the side: the view turns away once the nails are off, so their flight crosses the frame
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("tp @s 20 -60 -4 90 -3"); });
        add(2, () -> mc.options.setCameraType(BACK));
        add(7, () -> { CastKeys.force("z", true); log("SMOKE cast z -> nail_volley (side view)"); });
        add(1, () -> { CastKeys.force("z", false); SmokeDriver.turn(mc, -38); });
        add(2, () -> shot("61e_volley_flight_side"));
        add(2, () -> shot("61f_volley_flight_side_b"));
        add(26, () -> shot("61g_volley_flight_side_c"));

        // a second volley into the dummy: nails stick in its body and a Remnant tears off and flies back
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("tp @s 20 -60 0 -90 3"); });
        multi(mc, "z", "nail_volley", BACK, new int[]{5, 9}, "62a_volley_into_dummy", "62b_remnant_flies_back");
        add(2, () -> log(hasRemnant(mc) ? "SMOKE remnant taken from the dummy" : "SMOKE FAIL no Remnant after nails hit the dummy"));

        // the marks from the side, then Hairpin: primed, the ripple of bursts, the shards
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("tp @s 20 -60 -3 -25 14"); });
        add(8, () -> shot("63a_embedded_marks_side"));
        multi(mc, "x", "hairpin", BACK, new int[]{5, 7, 9, 12},
                "63b_hairpin_snap_primed", "63c_hairpin_burst", "63d_hairpin_ripple", "63e_hairpin_shards");

        // Resonance through a wall: doll close-up, hammer down, cut to the target, the nail of light, the title
        add(4, () -> {
            log("SMOKE remnants carried before Resonance: " + remnantNames(mc));
            cmd("jjk debug cooldowns");
            cmd("jjk debug ce 100");
            // the wall stands 2 blocks short of the dummy: the authored cut camera (2.9 back toward the caster) would sit
            // behind it, so the director has to swing the camera to a clear side
            cmd("fill 22 -60 -3 22 -58 4 minecraft:stone_bricks");
            cmd("tp @s 17.5 -60 0.5 -90 2");
        });
        add(6, () -> {});
        multi(mc, "c", "resonance", BACK, new int[]{3, 7, 9, 13, 20, 24, 30},
                "64a_resonance_doll", "64b_resonance_hammer_down", "64c_resonance_strike", "64d_resonance_doll_glow",
                "64e_resonance_cut_target", "64f_resonance_light_nail", "64g_resonance_title");
        add(1, () -> log("SMOKE resonance cut camera: " + CinematicDirector.lastClear));
        add(1, () -> log("SMOKE hand positions in the body frame {right, up, forward}: left " + StrawDollProps.debugHandL + " right " + StrawDollProps.debugHandR));
        add(10, () -> {
            if (hasRemnant(mc)) log("SMOKE FAIL the Remnant was not spent by Resonance, still carried: " + remnantNames(mc));
            else log("SMOKE remnant spent by Resonance");
            cmd("fill 22 -60 -3 22 -58 4 minecraft:air");
            cmd("jjk debug cooldowns");
        });
        rejected(mc, "64h_resonance_needs_remnant", "c", "NEEDS");

        // first person: the hammer meets the tossed nails, the snap, the doll and the nail (cinematic off so the camera
        // stays in the eyes), all against the dummy
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("jjk debug ce 100"); cmd("tp @s 20.5 -60 0 -90 6"); });
        multi(mc, "z", "nail_volley", FP, new int[]{2, 3, 4, 7}, "66a_fp_volley_nails_up", "66b_fp_volley_toss",
                "66c_fp_volley_strike", "66d_fp_volley_away");
        add(2, () -> log("SMOKE first-person props drawn " + StrawDollProps.fpFrames + " frames"));
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("jjk debug ce 100"); });
        multi(mc, "x", "hairpin", FP, new int[]{3, 5, 8}, "66e_fp_hairpin_gather", "66f_fp_hairpin_snap", "66g_fp_hairpin_burst");
        add(4, () -> {
            cmd("jjk debug cooldowns");
            cmd("jjk debug ce 100");
            log("SMOKE remnants carried before first-person Resonance: " + remnantNames(mc));
            setCinematicMode("off");
        });
        multi(mc, "c", "resonance", FP, new int[]{2, 4, 6, 8, 12}, "66h_fp_resonance_doll", "66i_fp_resonance_raise",
                "66j_fp_resonance_drive", "66k_fp_resonance_struck", "66l_fp_resonance_after");
        add(4, () -> setCinematicMode("full"));

        // Hammer Slam on a sturdy villager 37 degrees off the look line: wind-up, smear, impact frame, launch, trail.
        // Slowness keeps it from wandering off before the swing (movement only: the launch is not affected).
        add(4, () -> {
            cmd("jjk debug cooldowns");
            cmd("jjk debug ce 100");
            cmd("tp @s 20 -60 0 -90 6");
            cmd("summon minecraft:villager 22 -60 1.5 {Rotation:[90.0f,0.0f],Health:100.0f,"
                    + "attributes:[{id:\"minecraft:generic.max_health\",base:100.0d}]}");
            cmd("effect give @e[type=minecraft:villager] minecraft:slowness 30 255 true");
        });
        add(6, () -> cmd("tp @e[type=minecraft:villager] 22 -60 1.5 90 0"));
        multi(mc, "v", "hammer_slam", BACK, new int[]{3, 6, 8, 12, 16},
                "65a_hammer_windup_angled", "65b_hammer_swing_angled", "65c_hammer_impact_angled", "65d_hammer_launch_angled",
                "65e_hammer_airborne_angled");
        add(30, () -> { cmd("jjk debug cooldowns"); cmd("tp @s 20 -60 0 -90 6"); cmd("tp @e[type=minecraft:villager] 22 -60 1.5 90 0"); });
        add(6, () -> {});
        multi(mc, "v", "hammer_slam", FRONT, new int[]{4, 7}, "65f_hammer_windup_front", "65g_hammer_impact_front");
        add(30, () -> { cmd("jjk debug cooldowns"); cmd("tp @s 20 -60 0 -90 10"); cmd("tp @e[type=minecraft:villager] 21.8 -60 0.4 90 0"); });
        add(6, () -> {});
        multi(mc, "v", "hammer_slam", FP, new int[]{3, 6, 8, 11}, "65h_fp_hammer_windup", "65i_fp_hammer_swing",
                "65j_fp_hammer_impact", "65k_fp_hammer_launch");
        add(6, () -> {
            cmd("tp @e[type=minecraft:villager] 0 -250 0");
            cmd("time set 13000");
            cmd("jjk debug cooldowns");
            mc.options.setCameraType(FP);
        });
    }

    static java.util.List<String> remnantNames(Minecraft mc) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (ItemStack s : mc.player.getInventory().items) {
            if (!s.is(StrawDollMoves.REMNANT.get())) continue;
            var l = s.get(StrawDollMoves.REMNANT_LINK.get());
            out.add(l == null ? "blank" : l.name());
        }
        return out;
    }

    static java.util.List<String> livingAround(Minecraft mc) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (var e : mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, mc.player.getBoundingBox().inflate(96))) {
            if (e == mc.player) continue;
            out.add(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()
                    + String.format(java.util.Locale.ROOT, "@%.0f,%.0f,%.0f", e.getX(), e.getY(), e.getZ()));
        }
        return out;
    }

    static void setCinematicMode(String mode) {
        try {
            com.tylermessick.jjkcraft.config.JjkConfig.CINEMATIC_MODE.set(mode);
        } catch (Throwable t) {
            log("SMOKE could not set cinematic_mode " + mode + ": " + t);
        }
    }

    static boolean hasRemnant(Minecraft mc) {
        for (ItemStack s : mc.player.getInventory().items) if (s.is(StrawDollMoves.REMNANT.get())) return true;
        return false;
    }

    /** Taps {@code slot} (2 ticks) and takes a screenshot at each tick in {@code at} counted from the press; 44 ticks in all. */
    static void multi(Minecraft mc, String slot, String expect, CameraType cam, int[] at, String... names) {
        int[] before = new int[1];
        add(2, () -> mc.options.setCameraType(cam));
        add(2, () -> {
            before[0] = CastClient.startedCount;
            CastKeys.force(slot, true);
            log("SMOKE cast " + slot + " -> " + expect);
        });
        add(Math.max(0, at[0] - 2), () -> CastKeys.force(slot, false));
        for (int i = 0; i < at.length; i++) {
            String name = names[i];
            int next = i + 1 < at.length ? at[i + 1] : 44;
            add(next - at[i], () -> {
                shot(name);
                if (CinematicDirector.active()) log("SMOKE " + name + " in cinematic " + CinematicDirector.data().id()
                        + " handL " + StrawDollProps.debugHandL + " handR " + StrawDollProps.debugHandR);
            });
        }
        add(2, () -> checkCast(expect, before[0]));
    }
}
