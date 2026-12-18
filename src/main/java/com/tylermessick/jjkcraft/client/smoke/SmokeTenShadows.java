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
 * a shikigami is seen from the side instead of from behind. Every move is also cast at an angle (35 to 40 degrees off
 * the axes, the husk on that diagonal) and Max Elephant, Toad and Shadow Travel on the stone-brick steps. Each hand
 * sign (dog, bird, toad, palms_thumb, prayer) is shot from the front during sign_summon's ticks 3 to 10.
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

        /**
         * The hand sign as its caster sees it: from the tick the cast starts on this client (the sign starts with it), first
         * person with the HUD hidden (by {@link #hudOff}: F1 would hide the hand pass too) for a shot at sign age 7, inside
         * sign_summon's ticks 3 to 10, then back behind. {@code from} is the tick the slot is pressed. (From the front in
         * third person the shikigami rising ahead of the caster stand between the camera and the hands.)
         */
        TL sign(int from, String name) {
            int[] before = new int[1], st = {-1};
            at(from, () -> { before[0] = CastClient.startedCount; st[0] = -1; });
            for (int k = from + 1; k <= from + 30; k++) {
                int kk = k;
                at(k, () -> {
                    if (st[0] < 0) {
                        if (CastClient.startedCount <= before[0]) return;
                        st[0] = kk;
                    }
                    Minecraft m = Minecraft.getInstance();
                    switch (kk - st[0]) {
                        case 5 -> { m.options.setCameraType(FP); hudOff = true; }
                        case 7 -> SmokeDriver.shot(name);
                        case 8 -> {
                            hudOff = false;
                            if (!m.options.hideGui) m.options.setCameraType(BACK); // unless a side view has begun
                        }
                        default -> {}
                    }
                });
            }
            return this;
        }

        /** Shoots {@code name} on the first tick in [from, to) that {@code moment} holds (or at {@code to}, noted). */
        TL when(int from, int to, java.util.function.BooleanSupplier moment, String name) {
            boolean[] done = {false};
            for (int k = from; k < to; k++) {
                at(k, () -> {
                    if (!done[0] && moment.getAsBoolean()) {
                        done[0] = true;
                        SmokeDriver.shot(name);
                    }
                });
            }
            return at(to, () -> {
                if (done[0]) return;
                log("SMOKE note " + name + ": its moment was not seen, shot at the end of its window");
                SmokeDriver.shot(name);
            });
        }

        /** Shots {@code names} as dog bite marks (dog_bite) turn 1 to 2 ticks old between {@code from} and {@code to}. */
        TL bites(int from, int to, String... names) {
            int[] taken = {0};
            java.util.Set<Integer> seen = new java.util.HashSet<>();
            for (int k = from; k < to; k++) {
                int kk = k;
                at(k, () -> {
                    Minecraft m = Minecraft.getInstance();
                    if (taken[0] >= names.length || m.level == null) return;
                    for (var en : m.level.entitiesForRendering()) {
                        if (en instanceof com.tylermessick.jjkcraft.entity.SpellFx fx && "dog_bite".equals(fx.kind())
                                && fx.tickCount >= 1 && seen.add(fx.getId())) {
                            log("SMOKE dog bite seen (bite mark " + fx.getId() + ", age " + fx.tickCount + ", tick " + kk + ")");
                            SmokeDriver.shot(names[taken[0]++]);
                            return;
                        }
                    }
                });
            }
            return at(to, () -> {
                if (taken[0] == 0) log("SMOKE FAIL no dog bite landed within " + (to - from) / 20 + " s of the dogs flanking");
                while (taken[0] < names.length) SmokeDriver.shot(names[taken[0]++]);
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

    /** Hides the whole HUD while true (hand pass still drawn, unlike F1). */
    static boolean hudOff;
    private static boolean hudHook;

    static void hookHud() {
        if (hudHook) return;
        hudHook = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, true,
                (net.neoforged.neoforge.client.event.RenderGuiEvent.Pre e) -> { if (hudOff) e.setCanceled(true); });
    }

    static <T extends net.minecraft.world.entity.Entity> List<T> all(Class<T> type) {
        List<T> out = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return out;
        for (var en : mc.level.entitiesForRendering()) if (type.isInstance(en)) out.add(type.cast(en));
        return out;
    }

    /** Both dogs within {@code r} blocks (flat) of (x, z): on their flanks of a target standing there. */
    static boolean dogsNear(double x, double z, double r) {
        int n = 0;
        for (var d : all(com.tylermessick.jjkcraft.entity.tenshadows.DivineDog.class))
            if (Math.hypot(d.getX() - x, d.getZ() - z) < r) n++;
        return n >= 2;
    }

    /** The Toad's tongue more than half out. */
    static boolean toadLash() {
        for (var t : all(com.tylermessick.jjkcraft.entity.tenshadows.Toad.class))
            if (t.actionId() == com.tylermessick.jjkcraft.entity.tenshadows.Toad.TONGUE && t.clientExt >= 0.55f) return true;
        return false;
    }

    /** A Nue diving and already below 3.2 blocks over the caster's feet. */
    static boolean nueLowDive() {
        Minecraft mc = Minecraft.getInstance();
        for (var n : all(com.tylermessick.jjkcraft.entity.tenshadows.Nue.class))
            if (n.diving() && mc.player != null && n.getY() < mc.player.getY() + 3.2) return true;
        return false;
    }

    /** A Nue strike mark one tick old or more. */
    static boolean nueStruck() {
        for (var fx : all(com.tylermessick.jjkcraft.entity.SpellFx.class))
            if ("nue_strike".equals(fx.kind()) && fx.tickCount >= 1) return true;
        return false;
    }

    /** Logs each Nue's mode and where it is from the caster's spot (cx, cz) along {@code yaw}: ahead, right, up. */
    static void logNue(String tag, double cx, double cz, float yaw) {
        double fx = ax(yaw), fz = az(yaw);
        for (var n : all(com.tylermessick.jjkcraft.entity.tenshadows.Nue.class)) {
            double dx = n.getX() - cx, dz = n.getZ() - cz;
            log(String.format(Locale.ROOT, "SMOKE nue %s: mode %d, ahead %.1f, right %.1f, up %.1f, facing %.0f (look %.0f)", tag, n.mode(),
                    dx * fx + dz * fz, dx * -fz + dz * fx, n.getY() - OY, net.minecraft.util.Mth.wrapDegrees(n.getYRot()), yaw));
        }
    }

    /** Flat look direction for a vanilla yaw: x and z. */
    static double ax(float yaw) { return -Math.sin(Math.toRadians(yaw)); }
    static double az(float yaw) { return Math.cos(Math.toRadians(yaw)); }

    /** Where the second husk waits during an angled cast: out of every shikigami's reach. */
    static final double PARK_X = OX - 34, PARK_Z = OZ;

    /**
     * An angled cast: everything sent back, the caster at (x, z) looking along {@code yaw} (pitch {@code pitch}), the
     * nearest husk {@code d} blocks out along that line (so the look ray picks it), the other one parked out of reach.
     */
    static void stage(double x, double z, float yaw, float pitch, double d) {
        fresh();
        cmd(String.format(Locale.ROOT, "tp @s %.2f %.1f %.2f %.1f %.1f", x, OY, z, yaw, pitch));
        cmd(String.format(Locale.ROOT, "tp @e[tag=jjk_smoke,limit=1,sort=nearest] %.2f %.1f %.2f", x + ax(yaw) * d, OY, z + az(yaw) * d));
        cmd(String.format(Locale.ROOT, "tp @e[tag=jjk_smoke,limit=1,sort=furthest] %.1f %.1f %.1f", PARK_X, OY, PARK_Z));
    }

    /** Brings the parked husk back to its usual spot. */
    static void unpark() {
        cmd(String.format(Locale.ROOT, "tp @e[tag=jjk_smoke,limit=1,sort=furthest] %.1f %.1f %.1f", OX + 10, OY, OZ + 3));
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
        hookHud();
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
        // timed by the dogs' AI, so the bite shot is taken when a bite mark (dog_bite) is 1 to 2 ticks old: jaws shut
        // over the target, the body still flashing white, the mark at full strength. The summoner stays where they cast
        // (moving them would change the dogs' target and flanks) and watches in first person: the dogs flank left and
        // right of the husk in frame.
        TL dogs = new TL().cam(0, BACK)
                .press(1, "z", 2, "divine_dogs", 20)
                .shot(6, "52a_dogs_pools_flow").shot(22, "52c_dogs_out")
                .view(22, OX, OY, OZ, OX + 9, OY + 1.0, OZ)
                // once the dogs have their target, step in along the same line (the flank sides stay as they are)
                .view(26, OX + 4.5, OY, OZ, OX + 9, OY + 1.0, OZ)
                .when(27, 60, () -> dogsNear(OX + 9, OZ, 3.4), "52d_dogs_flank")
                .bites(29, 84, "52e_dogs_bite");
        dogs.unview(86).commit(88);

        // ---- Divine Dogs, angled (35 degrees off the axis): the pair rises either side of the caster, runs out along the
        // diagonal and flanks the husk (white on its left, black on its right, seen from the caster); the sign is shot
        // from the front. The side view stands off the caster's right, square to the line, so black is the near dog.
        float dYaw = -125f;
        double dax = ax(dYaw), daz = az(dYaw), drx = -daz, drz = dax;
        add(4, () -> stage(OX, OZ, dYaw, 6, 9));
        new TL().cam(0, BACK)
                .sign(1, "52g_dogs_sign_dog")
                .press(1, "z", 2, "divine_dogs", 20)
                .view(15, OX + dax * 5 + drx * 6, OY, OZ + daz * 5 + drz * 6, OX + dax * 8, OY + 0.8, OZ + daz * 8)
                .shot(17, "52h_dogs_angled_run")
                .bites(18, 90, "52i_dogs_angled_bite")
                .unview(92)
                .at(93, SmokeTenShadows::unpark)
                .commit(94);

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
                .shot(13, "53a_totality_pool").shot(34, "53c_totality_out")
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
                .shot(31, "54c_nue_dive").shot(40, "54e_nue_strike")
                .unview(50)
                .commit(52);

        // ---- Nue (tap), angled (40 degrees off the axis): it climbs over the caster's side of the line and dives along
        // the diagonal onto the husk. Side view off the caster's left, square to the line.
        float nYaw = -50f;
        double nax = ax(nYaw), naz = az(nYaw), nrx = -naz, nrz = nax;
        add(4, () -> stage(OX, OZ, nYaw, 4, 9));
        new TL().cam(0, BACK)
                .sign(1, "54g_nue_sign_bird")
                .press(1, "x", 2, "nue", 20)
                .shot(22, "54h_nue_angled_out")
                .view(23, OX + nax * 4 - nrx * 8, OY, OZ + naz * 4 - nrz * 8, OX + nax * 6, OY + 2.6, OZ + naz * 6)
                .at(24, () -> logNue("takeoff", OX, OZ, nYaw)).at(30, () -> logNue("t30", OX, OZ, nYaw)).at(36, () -> logNue("t36", OX, OZ, nYaw))
                .when(24, 60, SmokeTenShadows::nueLowDive, "54i_nue_angled_dive")
                .when(26, 64, SmokeTenShadows::nueStruck, "54j_nue_angled_strike")
                .unview(66)
                .at(67, SmokeTenShadows::unpark)
                .commit(68);

        // ---- Nue (hold): carried in flight, steered forward, let go safely
        add(4, () -> {
            fresh();
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 12", OX, OY, OZ - 6));
        });
        new TL().cam(0, BACK)
                .press(1, "x", 12, "nue", 30)
                .shot(34, "55b_nue_carry_grab")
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
                .shot(28, "56c_toad_reel").shot(40, "56d_toad_bound").shot(96, "56f_toad_sinks")
                .unview(100)
                .commit(102);

        // ---- Toad, angled (35 degrees off the axis): it rises at the caster's right hand turned to the husk on the
        // diagonal and the tongue lashes along it; side view off the caster's right while the husk is reeled in.
        float tYaw = -55f;
        double tax = ax(tYaw), taz = az(tYaw), trx = -taz, trz = tax;
        add(4, () -> stage(OX, OZ, tYaw, 6, 9));
        new TL().cam(0, BACK)
                .sign(1, "56g_toad_sign_toad")
                .press(1, "c", 2, "toad", 20)
                .view(14, OX + tax * 4 + trx * 6, OY, OZ + taz * 4 + trz * 6, OX + tax * 4.5, OY + 0.4, OZ + taz * 4.5)
                .when(15, 40, SmokeTenShadows::toadLash, "56h_toad_angled_lash")
                .shot(40, "56i_toad_angled_bound")
                .unview(44)
                .at(45, SmokeTenShadows::unpark)
                .commit(46);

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
                .shot(72, "57f_flood_wave").shot(100, "57h_flood_drains")
                .unview(108)
                .commit(112);

        // ---- Max Elephant on the slope: the wave climbs the stone-brick steps (and hits the dummy). The camera
        // stands on a barrier block off to the front-left, looking down on the treads, so the water is seen climbing them.
        add(4, () -> {
            fresh();
            cmd("tp @s 19 -60 0 -90 14");
        });
        new TL().cam(0, BACK)
                .sign(1, "58e_elephant_sign_palms_thumb")
                .press(1, "v", 2, "max_elephant", 20)
                .shot(28, "58a_elephant_slope")
                .at(32, () -> cmd("setblock 24 -57 -7 minecraft:barrier"))
                .view(34, 24, -56, -7, 29.5, -57.6, 0)
                .shot(66, "58b_flood_slope").shot(86, "58d_flood_slope_drain")
                .unview(92).tp(92, 19, -60, 0, -90, 14).at(93, () -> cmd("setblock 24 -57 -7 minecraft:air"))
                .commit(96);

        // ---- Toad on the slope: the husk stands three steps up, the caster at the foot looks up at it; the tongue must
        // pitch up the steps to it in world space and drag it down to the caster. Side view from the first step, square to the tongue.
        add(4, () -> {
            fresh();
            cmd("tp @s 22.5 -60 4.5 -90 -22");
            cmd("tp @e[tag=jjk_smoke,limit=1,sort=nearest] 29.5 -57 4.5");
        });
        new TL().cam(0, BACK)
                .press(1, "c", 2, "toad", 20)
                .view(12, 27.5, -59, -3.5, 26.5, -58.2, 4.5)
                .when(13, 40, SmokeTenShadows::toadLash, "56j_toad_slope_lash").shot(30, "56k_toad_slope_reel")
                .unview(44)
                .commit(46);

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
                .shot(10, "59a_rabbits_burst").shot(40, "59c_rabbits_decoys")
                .tp(50, OX, OY, OZ, -130, 24).shot(66, "59d_rabbits_swirl").shot(88, "59e_rabbits_sink")
                .commit(96);
        // ---- Rabbit Escape, angled (35 degrees off the axis): the burst and swirl centre on the caster whatever the look,
        // each rabbit faces the way it hops; the husk closing in along the diagonal is turned onto them.
        float rYaw = -125f;
        add(4, () -> {
            CastKeys.force("v", false);
            stage(OX, OZ, rYaw, 30, 6);
            cmd("effect clear @e[tag=jjk_smoke] minecraft:slowness");
        });
        new TL().cam(0, BACK)
                .sign(1, "59f_rabbits_sign_prayer")
                .press(1, "v", 12, "rabbit_escape", 30)
                .shot(24, "59g_rabbits_angled_burst").shot(44, "59h_rabbits_angled_swirl")
                .commit(60);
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
                .shot(6, "5b_st_sinking").shot(20, "5d_st_under_pool")
                .key(22, 44, mc.options.keyUp)
                .shot(36, "5e_st_travel_wake").cam(40, FP).shot(44, "5f_st_fp_vignette").cam(46, BACK)
                .press(48, "b", 2, null, 0)
                .shot(52, "5g_st_rise").shot(58, "5h_st_risen")
                .at(62, () -> { if (CastClient.toggleOn("shadow_travel")) log("SMOKE FAIL shadow travel still on after toggling off"); })
                .commit(64);

        // ---- Shadow Travel on the slope: under at the foot of the stone-brick steps, up four steps (the pool and its wake
        // must lie on each tread and riser), turn round and back down. Off the dummy's line (z 5.5).
        add(4, () -> {
            fresh();
            cmd("tp @s 23.5 -60 5.5 -90 -35");
        });
        // the camera looks back from in front of the traveler (ahead and above), so it sees the treads the pool lies on
        double[] stY = new double[2];
        new TL().cam(0, BACK)
                .press(1, "b", 2, "shadow_travel", 20)
                .cam(16, FRONT)
                .key(18, 36, mc.options.keyUp)
                .shot(27, "5i_st_slope_up")
                .at(37, () -> { if (mc.player != null) stY[0] = mc.player.getY(); })
                .at(38, () -> cmd("tp @s ~ ~ ~ 90 -35"))
                .key(42, 58, mc.options.keyUp)
                .shot(48, "5j_st_slope_down")
                .at(59, () -> {
                    if (mc.player != null) stY[1] = mc.player.getY();
                    log(String.format(Locale.ROOT, "SMOKE shadow travel slope: up to y %.2f, back down to y %.2f", stY[0], stY[1]));
                    if (stY[0] < OY + 1.5) log("SMOKE FAIL shadow travel did not climb the steps (y " + stY[0] + ")");
                })
                .cam(59, BACK)
                .press(60, "b", 2, null, 0)
                .at(68, () -> { if (CastClient.toggleOn("shadow_travel")) log("SMOKE FAIL shadow travel still on after the slope run"); })
                .commit(70);

        add(4, () -> {
            mc.options.keyUp.setDown(false);
            mc.options.keyShift.setDown(false);
            mc.options.hideGui = false;
            hudOff = false;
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
