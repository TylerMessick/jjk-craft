package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cast.CastKeys;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Ten Shadows section of the CI smoke scene. Uses SmokeDriver's step helpers (add, cmd, shot, cast, rejected, log).
 * Every move is cast with targets in place (husks, slowed so they stay where the shot wants them) and shot at its key
 * beats: the pool, the rise, the attack, the aftermath. After a cast the camera player may step to a vantage point so
 * a shikigami is seen from the side instead of from behind. One cast is angled (Max Elephant at 30 degrees) and one is
 * on the slope (Max Elephant up the stone-brick steps).
 */
final class SmokeTenShadows {
    private SmokeTenShadows() {}

    /** Base spot for this section: flat ground away from the M2 slope, facing +X. */
    static final double OX = 0, OY = -60, OZ = 40;

    /** A small timeline: events at ticks from its start, turned into SmokeDriver steps. */
    static final class TL {
        final TreeMap<Integer, List<Runnable>> ev = new TreeMap<>();

        TL at(int t, Runnable r) {
            ev.computeIfAbsent(t, k -> new ArrayList<>()).add(r);
            return this;
        }

        TL shot(int t, String name) { return at(t, () -> SmokeDriver.shot(name)); }
        TL cam(int t, CameraType c) { return at(t, () -> Minecraft.getInstance().options.setCameraType(c)); }
        TL tp(int t, double x, double y, double z, float yaw, float pitch) {
            return at(t, () -> cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch)));
        }

        /** Holds {@code slot} from t for {@code hold} ticks; checks at {@code check} that {@code expect} started. */
        TL press(int t, String slot, int hold, String expect, int check) {
            int[] before = new int[1];
            at(t, () -> {
                before[0] = CastClient.startedCount;
                CastKeys.force(slot, true);
                log("SMOKE cast " + slot + " hold " + hold + "t" + (expect == null ? "" : " -> " + expect));
            });
            at(t + hold, () -> CastKeys.force(slot, false));
            if (expect != null) at(check, () -> checkCast(expect, before[0]));
            return this;
        }

        TL key(int from, int to, net.minecraft.client.KeyMapping k) {
            at(from, () -> k.setDown(true));
            at(to, () -> k.setDown(false));
            return this;
        }

        /** A side-on look: the camera player steps to (x, y, z) in first person with the HUD hidden, looking at (tx, ty, tz). */
        TL view(int t, double x, double y, double z, double tx, double ty, double tz) {
            double dx = tx - x, dy = ty - (y + 1.62), dz = tz - z;
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            tp(t, x, y, z, yawTo(x, z, tx, tz), pitch);
            return at(t, () -> {
                Minecraft.getInstance().options.setCameraType(FP);
                Minecraft.getInstance().options.hideGui = true;
            });
        }

        TL unview(int t) {
            return at(t, () -> {
                Minecraft.getInstance().options.hideGui = false;
                Minecraft.getInstance().options.setCameraType(BACK);
            });
        }

        void commit(int total) {
            List<Map.Entry<Integer, List<Runnable>>> l = new ArrayList<>(ev.entrySet());
            int start = l.isEmpty() ? 0 : l.get(0).getKey();
            if (start > 0) add(start, () -> {});
            for (int i = 0; i < l.size(); i++) {
                int t = l.get(i).getKey();
                int next = i + 1 < l.size() ? l.get(i + 1).getKey() : Math.max(total, t + 1);
                List<Runnable> rs = l.get(i).getValue();
                add(next - t, () -> rs.forEach(Runnable::run));
            }
        }
    }

    /** Yaw (vanilla) for looking from (x, z) toward (tx, tz). */
    static float yawTo(double x, double z, double tx, double tz) {
        return (float) Math.toDegrees(Math.atan2(-(tx - x), tz - z));
    }

    /** Sends back everything out (switching technique cleans up) and clears cooldowns, CE full. */
    static void fresh() {
        cmd("jjk technique jjkcraft:limitless");
        cmd("jjk technique jjkcraft:ten_shadows");
        cmd("jjk debug cooldowns");
        cmd("jjk debug ce 100");
    }

    static void husk(double x, double z, float yaw) {
        cmd(String.format(Locale.ROOT,
                "summon minecraft:husk %.1f %.1f %.1f {PersistenceRequired:1b,Rotation:[%.1ff,0f],Tags:[\"jjk_smoke\"],attributes:[{id:\"minecraft:generic.max_health\",base:400}],Health:400f}",
                x, OY, z, yaw));
    }

    /** Takes the husks away out of sight (no death flash, no drops left lying around) and any item on the ground. */
    static void clearHusks() {
        cmd("tp @e[tag=jjk_smoke] 0 -200 0");
        cmd("kill @e[type=minecraft:item]");
        cmd("clear @s minecraft:rotten_flesh");
    }

    /** Epic Fight's client option for the red outline on the entity you face; set by reflection, Epic Fight is optional. */
    static void efTargetGuide(boolean on) {
        try {
            Class.forName("yesman.epicfight.config.ClientConfig").getField("enableTargetEntityGuide").setBoolean(null, on);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            // not installed or renamed: the shots just keep the outline
        }
    }

    /** Which model draws the hanging rider: Epic Fight's armature (nue_hang clip) or the vanilla model (hangPose). */
    static void logCarryPose() {
        Minecraft mc = Minecraft.getInstance();
        String ef = "n/a";
        try {
            Object patch = Class.forName("yesman.epicfight.world.capabilities.EpicFightCapabilities")
                    .getMethod("getEntityPatch", net.minecraft.world.entity.Entity.class, Class.class)
                    .invoke(null, mc.player, Class.forName("yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch"));
            if (patch != null) ef = String.valueOf(patch.getClass().getMethod("overrideRender").invoke(patch));
        } catch (ReflectiveOperationException | LinkageError ignored) {
        }
        log("SMOKE nue carry pose: riding=" + (mc.player != null && mc.player.getVehicle() != null)
                + " epicFightModel=" + ef + " vanillaHangPoseCalls=" + com.tylermessick.jjkcraft.client.tenshadows.TenShadowsClient.hangPoseCalls);
    }

    static void scene(Minecraft mc) {
        add(10, () -> {
            cmd("jjk technique jjkcraft:ten_shadows");
            cmd("jjk debug grade 3");
            cmd("jjk debug ce 100");
            cmd("jjk debug cooldowns");
            cmd("tp @s 20 -60 0 -90 0");
        });
        add(10, () -> shot("51_techbar_ten_shadows"));
        add(10, () -> {
            cmd("difficulty easy");
            cmd("gamerule doMobSpawning false");
            cmd("time set 6000");
            cmd("effect give @s minecraft:resistance 1200 4 true");
            // no Epic Fight target outline over the shots (it outlines whatever the camera player faces, buried parts too)
            efTargetGuide(false);
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 18", OX, OY, OZ));
            husk(OX + 9, OZ, 90);
            husk(OX + 10, OZ + 3, 90);
        });
        add(10, () -> cmd("effect give @e[tag=jjk_smoke] minecraft:slowness 1200 6 true"));

        // ---- Divine Dogs: two pools flow out of the caster's shadow, the wolves rise, flank and bite. The bites are
        // timed by the dogs' AI, so the two bite shots are taken when a bite mark (dog_bite) is 1 to 2 ticks old: jaws shut
        // over the target, the body still flashing white, the mark at full strength. The summoner stays where they cast
        // (moving them would change the dogs' target and flanks) and watches in first person: the dogs flank left and
        // right of the husk in frame.
        String[] biteShots = {"52e_dogs_bite", "52f_dogs_bite_b"};
        int[] bitesShot = {0};
        java.util.Set<Integer> seenBites = new java.util.HashSet<>();
        TL dogs = new TL().cam(0, BACK)
                .press(1, "z", 2, "divine_dogs", 20)
                .shot(6, "52a_dogs_pools_flow").shot(11, "52b_dogs_rising").shot(22, "52c_dogs_out")
                .view(22, OX, OY, OZ, OX + 9, OY + 1.0, OZ)
                // once the dogs have their target, step in along the same line (the flank sides stay as they are)
                .view(26, OX + 4.5, OY, OZ, OX + 9, OY + 1.0, OZ)
                .shot(28, "52d_dogs_flank");
        for (int k = 26; k < 84; k++) {
            dogs.at(k, () -> {
                if (bitesShot[0] >= biteShots.length || mc.level == null) return;
                for (var en : mc.level.entitiesForRendering()) {
                    if (en instanceof com.tylermessick.jjkcraft.entity.SpellFx fx && "dog_bite".equals(fx.kind())
                            && fx.tickCount >= 1 && seenBites.add(fx.getId())) {
                        log("SMOKE dog bite seen (bite mark " + fx.getId() + ", age " + fx.tickCount + ")");
                        shot(biteShots[bitesShot[0]++]);
                        return;
                    }
                }
            });
        }
        dogs.at(84, () -> {
            if (bitesShot[0] == 0) log("SMOKE FAIL no dog bite landed within 3 s of the dogs flanking");
            while (bitesShot[0] < biteShots.length) shot(biteShots[bitesShot[0]++]);
        });
        dogs.unview(86).commit(88);

        // ---- Totality: one dog destroyed, hold Z: the survivor's power rises as Totality
        add(4, () -> cmd("kill @e[type=jjkcraft:divine_dog,limit=1,sort=nearest]"));
        add(4, () -> {
            fresh();
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 10", OX, OY, OZ));
        });
        // the hold is sent once the key has been down 6 ticks, so the camera steps aside only after that
        new TL().cam(0, BACK)
                .press(1, "z", 12, "divine_dogs", 30)
                .view(11, OX + 7.5, OY, OZ - 5.5, OX + 2.4, OY + 1.3, OZ)
                .shot(13, "53a_totality_pool").shot(20, "53b_totality_rising").shot(34, "53c_totality_out")
                .unview(38)
                .commit(40);

        // ---- Nue (tap): rises, climbs, dives on the husk in lightning
        add(4, () -> {
            fresh();
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 -4", OX, OY, OZ));
            cmd(String.format(Locale.ROOT, "tp @e[tag=jjk_smoke,limit=1,sort=nearest] %.1f %.1f %.1f", OX + 9, OY, OZ));
        });
        new TL().cam(0, BACK)
                .press(1, "x", 2, "nue", 20)
                .shot(8, "54a_nue_rising").shot(21, "54b_nue_out")
                .view(23, OX + 4, OY, OZ - 8, OX + 8, OY + 2.6, OZ)
                .shot(31, "54c_nue_dive").shot(36, "54d_nue_dive_b").shot(40, "54e_nue_strike").shot(45, "54f_nue_strike_b")
                .unview(50)
                .commit(52);

        // ---- Nue (hold): carried in flight, steered forward, let go safely
        add(4, () -> {
            fresh();
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 12", OX, OY, OZ - 6));
        });
        new TL().cam(0, BACK)
                .press(1, "x", 12, "nue", 30)
                .shot(22, "55a_nue_climbs_over").shot(34, "55b_nue_carry_grab")
                .key(38, 62, mc.options.keyUp)
                .shot(52, "55c_nue_carry_flight").at(53, SmokeTenShadows::logCarryPose).cam(56, FRONT).shot(62, "55d_nue_carry_front")
                .cam(64, BACK).key(66, 69, mc.options.keyShift)
                .at(72, () -> {
                    if (mc.player != null && mc.player.isPassenger()) log("SMOKE FAIL still riding the Nue after sneaking");
                    else log("SMOKE nue carry released");
                })
                .shot(74, "55e_nue_release_slow_fall")
                .commit(92);

        // ---- Toad: tongue reels the husk in and binds it
        add(4, () -> {
            fresh();
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 6", OX, OY, OZ));
            cmd(String.format(Locale.ROOT, "tp @e[tag=jjk_smoke,limit=1,sort=nearest] %.1f %.1f %.1f", OX + 9, OY, OZ - 0.5));
        });
        new TL().cam(0, BACK)
                .press(1, "c", 2, "toad", 20)
                .shot(10, "56a_toad_rising").shot(22, "56b_toad_tongue_out")
                .view(24, OX + 4, OY, OZ - 4.5, OX + 3.5, OY + 0.3, OZ + 0.5)
                .shot(28, "56c_toad_reel").shot(40, "56d_toad_bound").shot(62, "56e_toad_bound_b").shot(96, "56f_toad_sinks")
                .unview(100)
                .commit(102);

        // ---- Max Elephant, angled (30 degrees off the axis): rises, stomps, floods the ground ahead
        float yaw = -60f;
        double dx = -Math.sin(Math.toRadians(yaw)), dz = Math.cos(Math.toRadians(yaw));
        double rx = -dz, rz = dx; // the caster's right hand
        double cz = OZ - 4;
        add(4, () -> {
            fresh();
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f %.1f 16", OX, OY, cz, yaw));
            cmd(String.format(Locale.ROOT, "tp @e[tag=jjk_smoke,limit=1,sort=nearest] %.2f %.1f %.2f", OX + dx * 10, OY, cz + dz * 10));
        });
        double vx = OX + dx * 4.5 + rx * 8, vz = cz + dz * 4.5 + rz * 8;
        new TL().cam(0, BACK)
                .press(1, "v", 2, "max_elephant", 20)
                .shot(10, "57a_elephant_pool_rising").shot(26, "57b_elephant_out")
                .view(30, vx, OY, vz, OX + dx * 6, OY + 1.4, cz + dz * 6)
                .shot(39, "57c_elephant_stomp").shot(52, "57d_elephant_spray").shot(64, "57e_flood_start")
                .shot(72, "57f_flood_wave").shot(80, "57g_flood_far").shot(100, "57h_flood_drains")
                .unview(108)
                .commit(112);

        // ---- Max Elephant on the slope: the wave climbs the stone-brick steps (and hits the dummy). The camera
        // stands on a barrier block off to the front-left, looking down on the treads, so the water is seen climbing them.
        add(4, () -> {
            fresh();
            cmd("tp @s 19 -60 0 -90 14");
        });
        new TL().cam(0, BACK)
                .press(1, "v", 2, "max_elephant", 20)
                .shot(28, "58a_elephant_slope")
                .at(32, () -> cmd("setblock 24 -57 -7 minecraft:barrier"))
                .view(34, 24, -56, -7, 29.5, -57.6, 0)
                .shot(66, "58b_flood_slope").shot(74, "58c_flood_slope_b").shot(86, "58d_flood_slope_drain")
                .unview(92).tp(92, 19, -60, 0, -90, 14).at(93, () -> cmd("setblock 24 -57 -7 minecraft:air"))
                .commit(96);

        // ---- Rabbit Escape: husks closing in are turned onto the rabbits
        add(4, () -> {
            fresh();
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 32", OX, OY, OZ));
            cmd("effect clear @e[tag=jjk_smoke] minecraft:slowness");
            cmd(String.format(Locale.ROOT, "tp @e[tag=jjk_smoke,limit=1,sort=nearest] %.1f %.1f %.1f", OX + 7, OY, OZ + 2));
            husk(OX + 6, OZ - 4, 90);
        });
        new TL().cam(0, BACK)
                .press(1, "v", 12, "rabbit_escape", 30)
                .shot(10, "59a_rabbits_burst").shot(18, "59b_rabbits_scatter").shot(40, "59c_rabbits_decoys")
                .tp(50, OX, OY, OZ, -130, 24).shot(66, "59d_rabbits_swirl").shot(88, "59e_rabbits_sink")
                .commit(96);
        add(4, () -> {
            CastKeys.force("v", false);
            clearHusks();
            fresh();
        });

        // ---- Shadow Travel: refused in daylight, then at night: sink, travel under, rise (night vision on the camera
        // player only, so the night shots stay readable; the light check is the block light, which it doesn't change)
        add(4, () -> cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 24", OX, OY, OZ)));
        int[] rej = new int[1];
        new TL().cam(0, BACK)
                .at(0, () -> rej[0] = CastClient.REJECTED.size())
                .press(1, "b", 2, null, 0)
                .shot(14, "5a_st_refused_daylight")
                .at(16, () -> {
                    var r = CastClient.REJECTED;
                    if (r.size() > rej[0] && r.get(r.size() - 1).startsWith("b:shadow_travel")) log("SMOKE refused ok " + r.get(r.size() - 1) + " (daylight)");
                    else log("SMOKE FAIL shadow travel in daylight was not refused: " + r);
                })
                .at(20, () -> {
                    cmd("time set 18000");
                    cmd("effect give @s minecraft:night_vision 400 0 true");
                    cmd("title @s actionbar \"\"");
                })
                .commit(60);
        new TL().cam(0, BACK)
                .press(1, "b", 2, "shadow_travel", 20)
                .shot(6, "5b_st_sinking").shot(11, "5c_st_sunk").shot(20, "5d_st_under_pool")
                .key(22, 44, mc.options.keyUp)
                .shot(36, "5e_st_travel_wake").cam(40, FP).shot(44, "5f_st_fp_vignette").cam(46, BACK)
                .press(48, "b", 2, null, 0)
                .shot(52, "5g_st_rise").shot(58, "5h_st_risen")
                .at(62, () -> { if (CastClient.toggleOn("shadow_travel")) log("SMOKE FAIL shadow travel still on after toggling off"); })
                .commit(64);

        add(4, () -> {
            mc.options.keyUp.setDown(false);
            mc.options.keyShift.setDown(false);
            mc.options.hideGui = false;
            clearHusks();
            cmd("effect clear @s");
            efTargetGuide(true);
            cmd("time set 13000");
            cmd("difficulty peaceful");
            cmd("jjk debug grade 5");
            cmd("jjk debug ce 100");
            cmd("tp @s 20 -60 0 -90 0");
            mc.options.setCameraType(FP);
        });
    }
}
