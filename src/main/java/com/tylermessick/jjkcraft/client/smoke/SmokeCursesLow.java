package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Locale;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Grade 4 and Grade 3 curses section (m4-curses-low), shots "cl_NN?_<id>_...": for each of the 12 curses, on its own
 * patch of the flat world (x -110 + 14 n, z -90): summon it in front of an awakened Grade 5 sorcerer, an idle shot at a
 * 3/4 view by day, the same at night (its glowmask), then its AI is switched on with the player standing where its
 * signature attack starts (walls built for Hospital Hand and Stair Crawler, Jar Head's jar broken first, the player
 * striking Mirror Twin first, the player turned away from Bus Stop Mother), shot the moment it lands on the player, and
 * finally its death clip from the 3/4 view. Logs "SMOKE curse ok &lt;id&gt; spawned / attacked / died" (the milestone test)
 * or a SMOKE FAIL. The player wears Resistance IV and Regeneration so the whole section is survivable.
 */
final class SmokeCursesLow {
    private SmokeCursesLow() {}

    static final double Y = -60, Z0 = -90;
    static final String TAG = "jjk_cl";

    /** One curse's run. viewDist: camera distance for the 3/4 shots; attackDist: where the player stands (ahead of it). */
    record Spec(String id, double hover, double viewDist, double attackDist, int window, String sig) {}

    static final List<Spec> SPECS = List.of(
            new Spec("fly_head", 1.2, 2.6, 2.6, 120, "nip"),
            new Spec("crawling_mouth", 0, 3.4, 3.6, 120, "lunge"),
            new Spec("grass_lurker", 0, 3.4, 5.5, 140, "snare"),
            new Spec("jar_head", 0, 3.4, 3.1, 160, "spill"),
            new Spec("lamp_moth", 2.2, 3.4, 3.2, 180, "dust"),
            new Spec("drain_eye", 0, 2.8, 5.0, 140, "glare"),
            new Spec("roppongi_lump", 0, 5.2, 2.9, 140, "slam"),
            new Spec("hospital_hand", 0, 5.0, 4.4, 160, "grab"),
            new Spec("stair_crawler", 0, 4.2, 4.5, 220, "pounce"),
            new Spec("bus_stop_mother", 0, 5.2, 6.0, 200, "embrace"),
            new Spec("mirror_twin", 0, 3.6, 2.4, 140, "mirror"),
            new Spec("school_bell", 0, 4.2, 4.0, 140, "toll"));

    static void scene(Minecraft mc) {
        SmokeTenShadows.hookHud();
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("gamerule doMobSpawning false");
            cmd("difficulty easy");
            cmd("jjk reset");
            cmd("jjk awaken");
        });
        add(30, () -> {
            cmd("title @s clear");
            cmd("jjk debug grade 5");
            cmd("jjk debug origin sorcerer");
            cmd("jjk debug ce 100");
            log("SMOKE curses-low: 12 curses, Grade 5 sorcerer, awakened");
        });
        for (int n = 0; n < SPECS.size(); n++) run(mc, n, SPECS.get(n));
        add(6, () -> {
            cmd("effect clear @s");
            cmd(String.format(Locale.ROOT, "kill @e[type=#jjkcraft:curses,x=-30,y=%.0f,z=%.0f,distance=..120]", Y, Z0));
            cmd("time set 13000");
            cmd("difficulty peaceful");
            mc.options.hideGui = false;
            mc.options.setCameraType(FP);
        });
    }

    static double cx(int n) {
        return -110 + 14 * n;
    }

    /** The curse's living body nearest the site (client side). */
    static CurseEntity find(Minecraft mc, String id, double x, double z) {
        if (mc.level == null) return null;
        CurseEntity best = null;
        double bd = 1e9;
        for (CurseEntity c : mc.level.getEntitiesOfClass(CurseEntity.class, new AABB(x - 16, Y - 4, z - 16, x + 16, Y + 12, z + 16))) {
            if (!c.curseId().equals(id)) continue;
            double d = c.distanceToSqr(x, Y, z);
            if (d < bd) {
                bd = d;
                best = c;
            }
        }
        return best;
    }

    private static void run(Minecraft mc, int n, Spec s) {
        String nn = String.format(Locale.ROOT, "%02d", n + 1), id = s.id();
        double x = cx(n), z = Z0;
        // the curse faces -z (yaw 180); the attack stand is straight ahead of it; the 3/4 view 35 degrees off its nose
        double vx = x + Math.sin(Math.toRadians(35)) * s.viewDist(), vz = z - Math.cos(Math.toRadians(35)) * s.viewDist();
        double ax = x, az = z - s.attackDist();
        SmokeTenShadows.TL tl = new SmokeTenShadows.TL();
        boolean[] hit = {false};
        int[] seenHurt = {0};
        tl.at(0, () -> {
            cmd("effect clear @s");
            cmd("effect give @s minecraft:resistance infinite 3 true");
            cmd("effect give @s minecraft:regeneration infinite 2 true");
            cmd("effect give @s minecraft:saturation infinite 0 true");
            cmd(String.format(Locale.ROOT, "kill @e[type=#jjkcraft:curses,x=%.1f,y=%.1f,z=%.1f,distance=..40]", x, Y, z));
            cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:air", x - 6, Y, z - 8, x + 6, Y + 5, z + 6));
            cmd("time set 6000");
            String nbt = "{NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f],Tags:[\"" + TAG + "\"]"
                    + ("crawling_mouth".equals(id) ? ",CurseState:{hidden:0b}" : "") + "}";
            int count = "fly_head".equals(id) ? 3 : 1;
            for (int i = 0; i < count; i++) {
                double ox = count == 1 ? 0 : (i - 1) * 1.1, oz = count == 1 ? 0 : (i == 1 ? -0.6 : 0.3);
                cmd(String.format(Locale.ROOT, "summon jjkcraft:%s %.2f %.2f %.2f %s", id, x + ox, Y + s.hover() + (i == 1 ? 0.35 : 0), z + oz, nbt));
            }
        });
        tl.view(1, vx, Y, vz, x, Y + 0.7 + s.hover() * 0.8, z);
        tl.at(8, () -> {
            CurseEntity c = find(mc, id, x, z);
            if (c == null) log("SMOKE FAIL curse " + id + " did not spawn");
            else log("SMOKE curse ok " + id + " spawned (" + c.getBbWidth() + "x" + c.getBbHeight() + ", grade " + c.grade() + ")");
        });
        tl.shot(32, "cl_" + nn + "a_" + id + "_idle");
        // the server syncs the time to the client about once a second: leave room before the night shot
        tl.at(34, () -> cmd("time set 18000"));
        tl.shot(64, "cl_" + nn + "b_" + id + "_night");
        tl.at(66, () -> cmd("time set 6000"));
        int t0 = 70;
        // ---- curse-specific set-up before the fight
        switch (id) {
            case "jar_head" -> {
                tl.at(t0, () -> cmd("damage @e[tag=" + TAG + ",limit=1] 8 minecraft:player_attack by @s"));
                tl.shot(t0 + 10, "cl_" + nn + "e_jar_head_shatter");
                t0 += 20;
            }
            case "hospital_hand" -> tl.at(t0, () -> cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:stone_bricks",
                    x - 2, Y, z - 3, x + 2, Y + 2, z - 3)));   // a wall 1 thick between it and the player
            case "stair_crawler" -> tl.at(t0, () -> cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:stone_bricks",
                    x - 1, Y, z - 5, x + 1, Y + 2, z - 3)));   // a pillar 3 high: the player waits on top, it has to climb
            default -> {}
        }
        final int fight = t0 + 2;
        tl.at(fight, () -> {
            // facing the curse (yaw 0 looks along +z); Bus Stop Mother is watched first, then turned from
            if ("stair_crawler".equals(id))   // on the pillar, looking down its face at the curse coming up it
                cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", x, Y + 3, z - 4.3, 0f, 55f));
            else
                cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", ax, Y, az, 0f, s.hover() > 1.5 ? -12f : 10f));
            mc.options.hideGui = true;
            mc.options.setCameraType(FP);
            cmd("execute as " + sel(id, x, z) + " run data merge entity @s {NoAI:0b}");
            log("SMOKE curse " + id + ": fight on, player " + s.attackDist() + " blocks ahead of it");
        });
        if ("bus_stop_mother".equals(id)) {
            // watched: she must not move; then the player turns round and she comes
            double[] before = new double[1];
            tl.at(fight + 4, () -> {
                CurseEntity c = find(mc, id, x, z);
                before[0] = c == null ? 0 : c.getZ();
            });
            tl.shot(fight + 30, "cl_" + nn + "e_bus_stop_mother_watched");
            tl.at(fight + 34, () -> {
                CurseEntity c = find(mc, id, x, z);
                double moved = c == null ? 0 : Math.abs(c.getZ() - before[0]);
                if (moved > 0.4) log("SMOKE FAIL bus_stop_mother moved " + String.format(Locale.ROOT, "%.2f", moved) + " blocks while watched");
                else log("SMOKE curse bus_stop_mother stayed still while watched (moved " + String.format(Locale.ROOT, "%.2f", moved) + ")");
                cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", ax, Y, az, 180f, 5f));
                mc.options.setCameraType(FRONT);
            });
        }
        if ("mirror_twin".equals(id)) {
            tl.at(fight + 6, () -> {
                CurseEntity c = find(mc, id, x, z);
                if (c != null) {
                    mc.gameMode.attack(mc.player, c);
                    mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    log("SMOKE curse mirror_twin: struck by the player first (its next blow copies it)");
                }
            });
        }
        if ("stair_crawler".equals(id)) {
            tl.when(fight + 2, fight + 120, () -> {
                CurseEntity c = find(mc, id, x, z);
                return c != null && c.getY() > Y + 1.2;
            }, "cl_" + nn + "e_stair_crawler_climbing");
        }
        // ---- the hit on the player: first fresh hurt in the window
        int from = fight + ("bus_stop_mother".equals(id) ? 36 : 2), to = fight + s.window();
        for (int k = from; k < to; k++) {
            tl.at(k, () -> {
                if (hit[0] || mc.player == null) return;
                if (mc.player.hurtTime >= 8 && mc.player.hurtTime > seenHurt[0]) {
                    hit[0] = true;
                    log("SMOKE curse ok " + id + " attacked (" + s.sig() + " landed on the player)");
                    shot("cl_" + nn + "c_" + id + "_" + s.sig());
                }
                seenHurt[0] = mc.player.hurtTime;
            });
        }
        tl.at(to, () -> {
            if (!hit[0]) {
                log("SMOKE FAIL curse " + id + ": its attack did not land on the player within " + s.window() / 20 + " s");
                diagnose(mc, id, x, z);
                shot("cl_" + nn + "c_" + id + "_" + s.sig() + "_missed");
            }
        });
        // ---- the extra beat for Roppongi Lump: tear it in two
        int d0 = to + 2;
        if ("roppongi_lump".equals(id)) {
            tl.at(d0, () -> {
                cmd("effect clear @s");
                cmd("effect give @s minecraft:resistance infinite 3 true");
                cmd("damage @e[tag=" + TAG + ",limit=1] 16 minecraft:player_attack by @s");
            });
            tl.at(d0 + 26, () -> {
                int lumps = 0;
                if (mc.level != null)
                    for (CurseEntity c : mc.level.getEntitiesOfClass(CurseEntity.class, new AABB(x - 16, Y - 4, z - 16, x + 16, Y + 12, z + 16)))
                        if (c.curseId().equals(id) && c.isAlive()) lumps++;
                if (lumps < 2) log("SMOKE FAIL roppongi_lump did not split at half health (" + lumps + " lump)");
                else log("SMOKE curse roppongi_lump split into " + lumps + " lumps");
                cmd("tp @s " + String.format(Locale.ROOT, "%.2f %.2f %.2f 180 25", x, Y + 0.5, z + 5.5));
            });
            tl.shot(d0 + 30, "cl_" + nn + "e_roppongi_lump_split");
            d0 += 34;
        }
        // ---- death from the 3/4 view (taken where the curse now stands)
        final int dd = d0;
        tl.at(dd, () -> {
            cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:air", x - 6, Y, z - 8, x + 6, Y + 5, z + 6));
            cmd("effect clear @s");
            cmd("effect give @s minecraft:resistance infinite 3 true");
            cmd("execute as " + sel(id, x, z) + " run data merge entity @s {NoAI:1b}");
            CurseEntity c = find(mc, id, x, z);
            double px = c == null ? x : c.getX(), pz = c == null ? z : c.getZ(), py = c == null ? Y : c.getY();
            float yr = c == null ? 180 : c.getYRot();
            double fx = -Math.sin(Math.toRadians(yr)), fz = Math.cos(Math.toRadians(yr));
            double a = Math.toRadians(35), rx = fx * Math.cos(a) - fz * Math.sin(a), rz = fx * Math.sin(a) + fz * Math.cos(a);
            double ex = px + rx * s.viewDist(), ez = pz + rz * s.viewDist();
            double dy = (py + 0.6) - (Y + 1.62);
            float pitch = (float) -Math.toDegrees(Math.atan2(dy, s.viewDist()));
            cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", ex, Y, ez, SmokeTenShadows.yawTo(ex, ez, px, pz), pitch));
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        tl.at(dd + 4, () -> cmd("execute as " + sel(id, x, z) + " run damage @s 1000 minecraft:player_attack by @p"));
        boolean[] dying = {false};
        tl.at(dd + 9, () -> {
            CurseEntity c = find(mc, id, x, z);
            dying[0] = c == null || c.isDeadOrDying();
        });
        tl.shot(dd + 14, "cl_" + nn + "d_" + id + "_death");
        tl.at(dd + 60, () -> {
            var srv = mc.getSingleplayerServer();
            boolean gone = srv == null || srv.submit(() -> srv.overworld().getEntitiesOfClass(CurseEntity.class,
                    new AABB(x - 16, Y - 4, z - 16, x + 16, Y + 12, z + 16), c -> c.curseId().equals(id) && !c.isRemoved()).isEmpty()).join();
            if (dying[0] && gone) log("SMOKE curse ok " + id + " died");
            else log("SMOKE FAIL curse " + id + " did not die (dying " + dying[0] + ", removed " + gone + ")");
            mc.options.hideGui = false;
        });
        tl.commit(dd + 62);
    }

    /** Why an attack never landed: the server-side curse's target, gap, walls in between, state and NoAI. */
    static void diagnose(Minecraft mc, String id, double x, double z) {
        var srv = mc.getSingleplayerServer();
        if (srv != null) srv.submit(() -> diagnoseOnServer(srv.overworld(), id, x, z)).join();
    }

    private static void diagnoseOnServer(net.minecraft.server.level.ServerLevel lvl, String id, double x, double z) {
        for (CurseEntity c : lvl.getEntitiesOfClass(CurseEntity.class, new AABB(x - 16, Y - 4, z - 16, x + 16, Y + 12, z + 16))) {
            if (!c.curseId().equals(id)) continue;
            var t = c.getTarget();
            String walls = t == null ? "-" : String.valueOf(com.tylermessick.jjkcraft.entity.curse.low.LowKit.blocksBetween(c,
                    c.position().add(0, c.getBbHeight() * 0.72, 0), t.position().add(0, t.getBbHeight() * 0.6, 0)));
            StringBuilder goals = new StringBuilder();
            c.goalSelector.getAvailableGoals().forEach(g -> goals.append(g.getGoal().getClass().getSimpleName()).append(g.isRunning() ? "*" : "").append(' '));
            c.targetSelector.getAvailableGoals().forEach(g -> goals.append("T:").append(g.getGoal().getClass().getSimpleName()).append(g.isRunning() ? "*" : "").append(' '));
            log("SMOKE diag " + id + ": target " + (t == null ? "none" : t.getName().getString()) + ", gap "
                    + (t == null ? "-" : String.format(Locale.ROOT, "%.2f", com.tylermessick.jjkcraft.entity.curse.CurseMelee.gap(c, t)))
                    + ", walls " + walls + ", noAI " + c.isNoAi() + ", pos " + String.format(Locale.ROOT, "%.1f %.1f %.1f", c.getX(), c.getY(), c.getZ())
                    + ", state " + c.state() + ", goals " + goals);
        }
    }

    /** Every curse of this kind on its patch (Roppongi Lump's second half carries no tag). */
    static String sel(String id, double x, double z) {
        return String.format(Locale.ROOT, "@e[type=jjkcraft:%s,x=%.1f,y=%.1f,z=%.1f,distance=..24]", id, x, Y, z);
    }
}
