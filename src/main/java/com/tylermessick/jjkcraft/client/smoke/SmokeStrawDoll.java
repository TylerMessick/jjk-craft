package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cast.CastKeys;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.strawdoll.StrawDollProps;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.move.strawdoll.SdFx;
import com.tylermessick.jjkcraft.move.strawdoll.StrawDollMoves;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Straw Doll section of the CI smoke scene: Nail Volley at an angle onto the slope (the strike, nails in flight, nails
 * bitten into stone, the marks from the side at 18 blocks) and along open ground seen from 17 blocks to the side, a
 * volley into the dummy (embedded nails, the Remnant flying back), Hairpin from the side (primed nails, the ripple of
 * bursts), Resonance through a wall (every cinematic beat, the title), the refusal without a Remnant, Resonance again
 * inside the repeat window (SHORT), first person, and Hammer Slam on a villager at an angle, from the front, in first
 * person and up the slope.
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
            // the stepped slope whole again (the Limitless casts into it can leave holes)
            for (int i = 0; i < 5; i++) cmd("fill " + (27 + i) + " -60 -8 " + (27 + i) + " " + (-60 + i) + " 12 minecraft:stone_bricks");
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

        // Nail Volley, 35 degrees off +X onto the stepped slope from 25 blocks out. The shots follow the nails
        // themselves (not fixed ticks): the strike from behind, then the view turns 30 degrees so the flight is not
        // hidden behind the caster, the bite into the slope, and the embedded nails seen from the side at 18 blocks.
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("tp @s 6 -60 -15 -55 2"); });
        volley(mc, "angled", (st, mc2) -> {
            switch (st.stage) {
                case 0 -> { if (nailCount(mc2, true) > 0) st.next("nails in flight"); }
                case 1 -> { st.shot("61a_volley_strike_angled"); SmokeDriver.turn(mc2, 30); st.next(null); }
                case 2 -> { st.shot("61b_volley_in_flight_angled"); st.next(null); }
                case 3 -> { if (nailCount(mc2, false) > st.embeddedBefore) st.next("nails landed"); }
                case 4 -> { st.shot("61c_volley_landing_angled"); st.next(null); }
                default -> {}
            }
        }, "61a_volley_strike_angled", "61b_volley_in_flight_angled", "61c_volley_landing_angled");
        add(4, () -> view(mc, 13, -60, -12, 27, -59.3, -0.6));
        add(6, () -> shot("61d_volley_embedded_side_18"));
        add(2, () -> unview(mc));

        // a volley along open ground seen from the side: once the nails are off the camera steps 17 blocks to the
        // side of their path, so they cross the frame at 15 to 20 blocks
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("tp @s 22 -60 -4 90 -2"); });
        volley(mc, "side", (st, mc2) -> {
            switch (st.stage) {
                case 0 -> { if (nailCount(mc2, true) > 0) { st.next("nails in flight"); view(mc2, 6, -60, -21, 6, -58.6, -4); } }
                case 3 -> { st.shot("61e_volley_flight_side_17"); st.next(null); }
                case 5 -> { st.shot("61f_volley_flight_side_17b"); st.next(null); }
                default -> { if (st.stage < 6) st.next(null); }
            }
        }, "61e_volley_flight_side_17", "61f_volley_flight_side_17b");
        add(2, () -> unview(mc));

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
        // shots on the cinematic's own clock (seconds into the timeline), so a slow CI client cannot miss the beats
        cine(mc, "resonance", new float[]{0.15f, 0.42f, 0.7f, 1.0f, 1.15f, 1.45f}, "64a_resonance_doll", "64b_resonance_hammer_down",
                "64d_resonance_doll_glow", "64e_resonance_cut_target", "64f_resonance_light_nail", "64g_resonance_title");
        add(1, () -> log("SMOKE resonance cut camera: " + CinematicDirector.lastClear));
        add(1, () -> log("SMOKE hand positions in the body frame {right, up, forward}: left " + StrawDollProps.debugHandL + " right " + StrawDollProps.debugHandR));
        add(10, () -> {
            if (hasRemnant(mc)) log("SMOKE FAIL the Remnant was not spent by Resonance, still carried: " + remnantNames(mc));
            else log("SMOKE remnant spent by Resonance");
            cmd("fill 22 -60 -3 22 -58 4 minecraft:air");
            cmd("jjk debug cooldowns");
        });
        rejected(mc, "64h_resonance_needs_remnant", "c", "NEEDS");

        // Resonance again inside the 900 t repeat window: CinematicLock plays SHORT (0.25 to 1.35 s). A fresh Remnant
        // first, from a volley into the dummy (no shots).
        add(4, () -> { cmd("jjk debug cooldowns"); cmd("jjk debug ce 100"); cmd("tp @s 20 -60 0 -90 3"); mc.options.setCameraType(BACK); });
        add(2, () -> { CastKeys.force("z", true); log("SMOKE cast z -> nail_volley (Remnant for the SHORT Resonance)"); });
        add(2, () -> CastKeys.force("z", false));
        // the Remnant arrives once a nail lands and the item syncs: poll for it instead of judging at a fixed tick
        boolean[] got = new boolean[1];
        for (int i = 0; i < 12; i++) add(5, () -> {
            if (!got[0] && hasRemnant(mc)) { got[0] = true; log("SMOKE remnant taken again for the SHORT Resonance"); }
        });
        add(0, () -> { if (!got[0]) log("SMOKE FAIL no Remnant for the SHORT Resonance"); });
        add(4, () -> {
            cmd("jjk debug cooldowns");
            cmd("jjk debug ce 100");
            cmd("tp @s 17.5 -60 0.5 -90 2");
        });
        add(6, () -> {});
        cine(mc, "resonance_short", new float[]{0.5f, 1.15f}, "64i_resonance_short_doll", "64j_resonance_short_title");
        add(10, () -> log(hasRemnant(mc) ? "SMOKE FAIL the Remnant was not spent by the SHORT Resonance" : "SMOKE remnant spent by the SHORT Resonance"));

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
        multi(mc, "c", "resonance", FP, new int[]{2, 6, 8, 12}, "66h_fp_resonance_doll", "66j_fp_resonance_drive",
                "66k_fp_resonance_struck", "66l_fp_resonance_after");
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
        // Hammer Slam on the stepped slope: caster on the first step, the villager a step higher (centred on its
        // step, clear of the next one, so nothing stops the launch)
        add(30, () -> {
            cmd("jjk debug cooldowns");
            cmd("jjk debug ce 100");
            cmd("tp @s 27.5 -59 0.5 -75 2");
            cmd("tp @e[type=minecraft:villager] 28.5 -58 1.2 90 0");
            cmd("effect give @e[type=minecraft:villager] minecraft:slowness 30 255 true");
        });
        add(6, () -> cmd("tp @e[type=minecraft:villager] 28.5 -58 1.2 90 0"));
        slopeSlam(mc);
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

    // ---------------------------------------------------------------- event-driven shots

    /** State of one {@link #volley}: the step machine's stage, ticks since the press, and what was shot. */
    static final class VState {
        int stage, ticks, embeddedBefore;
        final StringBuilder notes = new StringBuilder();
        final java.util.Set<String> taken = new java.util.HashSet<>();

        void next(String note) {
            stage++;
            if (note != null) notes.append(note).append(" at +").append(ticks).append("t; ");
        }

        void shot(String name) {
            SmokeDriver.shot(name);
            taken.add(name);
            Minecraft mc = Minecraft.getInstance();
            log("SMOKE " + name + " at +" + ticks + "t, nails flying " + nailCount(mc, true) + ", embedded " + nailCount(mc, false));
        }
    }

    interface VStep {
        void run(VState st, Minecraft mc);
    }

    /**
     * Taps Nail Volley, then runs {@code step} every tick for 40 ticks so the shots follow the nails themselves (a slow
     * CI client cannot keep fixed tick offsets in step with the server). Any name not shot by then is shot late and
     * logged, so the file always exists.
     */
    static void volley(Minecraft mc, String label, VStep step, String... names) {
        VState st = new VState();
        int[] before = new int[1];
        add(2, () -> mc.options.setCameraType(BACK));
        add(1, () -> {
            before[0] = CastClient.startedCount;
            st.embeddedBefore = nailCount(mc, false);
            CastKeys.force("z", true);
            log("SMOKE cast z -> nail_volley (" + label + ")");
        });
        for (int i = 0; i < 40; i++) {
            int tick = i + 1;
            add(1, () -> {
                st.ticks = tick;
                if (tick == 2) CastKeys.force("z", false);
                step.run(st, mc);
            });
        }
        add(1, () -> {
            for (String n : names) if (!st.taken.contains(n)) { SmokeDriver.shot(n); log("SMOKE " + n + " taken late: the nails were not seen at that beat"); }
            log("SMOKE volley " + label + ": " + st.notes + "stage " + st.stage);
            checkCast("nail_volley", before[0]);
        });
    }

    /** Straw Doll nails in the client world: flying, or embedded (in a block or a body). */
    static int nailCount(Minecraft mc, boolean flying) {
        int n = 0;
        for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof SpellFx fx) || !SdFx.NAIL.equals(fx.kind())) continue;
            boolean fl = (fx.style() & (SdFx.NAIL_IN_ENTITY | SdFx.NAIL_IN_BLOCK)) == 0;
            if (fl == flying) n++;
        }
        return n;
    }

    /** A side-on look: the camera player steps to (x, y, z) in first person with the HUD hidden, looking at (tx, ty, tz). */
    static void view(Minecraft mc, double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - (y + 1.62), dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        cmd(String.format(java.util.Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
        mc.options.setCameraType(FP);
        mc.options.hideGui = true;
    }

    static void unview(Minecraft mc) {
        mc.options.hideGui = false;
        mc.options.setCameraType(BACK);
    }

    /**
     * Taps Resonance and, for up to 70 ticks, takes each shot once the cinematic's own clock (seconds into the full
     * timeline) passes its time. Logs where the clock started: 0 is FULL, 0.25 is SHORT. A label ending in "short"
     * must play SHORT.
     */
    static void cine(Minecraft mc, String label, float[] at, String... names) {
        int[] before = new int[1], next = new int[1];
        float[] first = {-1};
        add(2, () -> mc.options.setCameraType(BACK));
        add(1, () -> {
            before[0] = CastClient.startedCount;
            CastKeys.force("c", true);
            log("SMOKE cast c -> resonance (" + label + ")");
        });
        for (int i = 0; i < 70; i++) {
            int tick = i + 1;
            add(1, () -> {
                if (tick == 2) CastKeys.force("c", false);
                if (!CinematicDirector.active() || next[0] >= at.length) return;
                float t = CinematicDirector.time(0);
                if (first[0] < 0) {
                    first[0] = t;
                    boolean full = t < 0.15f;
                    log(String.format(java.util.Locale.ROOT, "SMOKE %s: cinematic %s starts at %.2f s, %s", label,
                            CinematicDirector.data().id(), t, full ? "FULL" : "SHORT"));
                    if (label.endsWith("short") && full) log("SMOKE FAIL " + label + " played FULL inside the repeat window");
                }
                if (t >= at[next[0]]) {
                    shot(names[next[0]]);
                    log(String.format(java.util.Locale.ROOT, "SMOKE %s at %.2f s (+%dt)", names[next[0]], t, tick));
                    next[0]++;
                }
            });
        }
        add(1, () -> {
            if (first[0] < 0) log("SMOKE FAIL " + label + ": no cinematic seen");
            for (; next[0] < at.length; next[0]++) {
                shot(names[next[0]]);
                log("SMOKE " + names[next[0]] + " taken after the cinematic ended");
            }
            checkCast("resonance", before[0]);
        });
    }

    /** Hammer Slam up the slope: the impact at a fixed beat, the launch shot once the villager has left its step. */
    static void slopeSlam(Minecraft mc) {
        int[] before = new int[1], state = new int[1];
        double[] y0 = new double[1];
        add(2, () -> mc.options.setCameraType(BACK));
        add(1, () -> {
            before[0] = CastClient.startedCount;
            var v = villager(mc);
            y0[0] = v == null ? 0 : v.getY();
            CastKeys.force("v", true);
            log("SMOKE cast v -> hammer_slam (slope)");
        });
        for (int i = 0; i < 40; i++) {
            int tick = i + 1;
            add(1, () -> {
                if (tick == 2) CastKeys.force("v", false);
                if (state[0] == 0 && tick >= 7) { shot("65l_hammer_impact_slope"); state[0] = 1; }
                var v = villager(mc);
                if (state[0] == 1 && v != null && v.getY() - y0[0] > 0.8) {
                    shot("65m_hammer_launch_slope");
                    log(String.format(java.util.Locale.ROOT, "SMOKE 65m_hammer_launch_slope at +%dt, villager %.2f above its step", tick, v.getY() - y0[0]));
                    state[0] = 2;
                }
            });
        }
        add(1, () -> {
            if (state[0] < 2) {
                shot("65m_hammer_launch_slope");
                var v = villager(mc);
                log("SMOKE 65m_hammer_launch_slope taken late: the villager did not leave its step (" + (v == null ? "gone" : String.format(java.util.Locale.ROOT, "%.2f", v.getY() - y0[0])) + ")");
            }
            checkCast("hammer_slam", before[0]);
        });
    }

    static net.minecraft.world.entity.npc.Villager villager(Minecraft mc) {
        var l = mc.level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, mc.player.getBoundingBox().inflate(12));
        return l.isEmpty() ? null : l.get(0);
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
