package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.high.HighCurses;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.FP;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.add;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.cmd;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.log;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.shot;

/**
 * Grade 2, Grade 1 and Special curses (m4-curses-high). For each of the 17: summoned held still (NoAI) at a 3/4 angle
 * to the camera in daylight, again at night so its glowmask reads, then its signature attack forced against a training
 * dummy (the dummy shows the hit; the observer stands off to the side), for the Specials the turn at half health and
 * the phase-two aura, and its death. Logs "SMOKE curse ok id spawned/attacked/died" (and "phase" for the Specials)
 * from what the server-side behaviour recorded. Shots are 8h_NN_id_*.
 */
final class SmokeCursesHigh {
    private SmokeCursesHigh() {}

    static final double CX = 200.5, CY = -60, CZ = 0.5;

    /** id, dummy distance in front of it, hover height, attack to force, shot ticks after the force, special. */
    record Spec(String id, double dummy, double hover, String atk, int[] shots, String[] names, boolean special) {}

    static Spec s(String id, double dummy, double hover, String atk, int[] shots, String... names) {
        return new Spec(id, dummy, hover, atk, shots, names, false);
    }

    static final List<Spec> SPECS = List.of(
            s("smile_curse", 6, 0, "blink", new int[]{5, 17}, "teleport_behind", "bite"),
            s("bridge_weeper", 3.2, 0, "weep", new int[]{40}, "tear_pool"),
            s("rail_centipede", 9, 0, "charge", new int[]{12, 31, 46}, "rails_laid", "charge", "derail"),
            s("well_mouth", 5, 0, "pull", new int[]{24}, "pull_under"),
            s("doll_choir", 6, 0, "sing", new int[]{30}, "song_roots"),
            s("fog_tailor", 7, 0, "needles", new int[]{17}, "stitched"),
            s("prism_serpent", 10, 3, "ram", new int[]{7, 17}, "ram_line", "ram"),
            s("tunnel_maw", 7, 0, "inhale", new int[]{22}, "inhale"),
            s("hanging_shrine", 5, 3, "noose", new int[]{26}, "hoisted"),
            s("crowd_of_hands", 7, 0, "grasp", new int[]{21}, "hands_erupt"),
            s("kiln_father", 9, 0, "throw", new int[]{20, 34}, "clay_flight", "clay_hardened"),
            s("orchard_widow", 6, 0, "roots", new int[]{25}, "roots_erupt"),
            new Spec("grave_bloom", 8, 0, "petals", new int[]{17}, new String[]{"petals"}, true),
            new Spec("night_parade_herald", 8, 0, "procession", new int[]{44}, new String[]{"procession"}, true),
            new Spec("shibuya_conductor", 8, 0, "last_train", new int[]{30, 58}, new String[]{"rails", "last_train"}, true),
            new Spec("veil_keeper", 5, 0, "drape", new int[]{34}, new String[]{"veil_drop"}, true),
            new Spec("wanderer_of_ruin", 7, 0, "collapse", new int[]{20, 40}, new String[]{"rubble_warn", "rubble_fall"}, true));

    static void scene(Minecraft mc) {
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("jjk reset");
            cmd("difficulty easy");
            cmd("time set 6000");
            cmd("effect give @s minecraft:resistance infinite 4 true");
            cmd("effect give @s minecraft:saturation infinite 0 true");
            cmd("gamemode creative");               // the observer is never the target; the dummy is
            cmd(String.format(Locale.ROOT, "fill %d -60 %d %d -50 %d minecraft:air", (int) CX - 20, (int) CZ - 24, (int) CX + 20, (int) CZ + 20));
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
            log("SMOKE curses-high begin");
        });
        int n = 0;
        for (Spec sp : SPECS) one(mc, sp, n++);
        add(10, () -> {
            cmd("kill @e[tag=jjk_ch]");
            cmd("kill @e[tag=jjk_chd]");
            cmd("effect clear @s");
            cmd("difficulty peaceful");
            cmd("gamemode survival");
            cmd("time set 13000");
            mc.options.hideGui = false;
            mc.options.setCameraType(FP);
            log("SMOKE curses-high end");
        });
    }

    static void one(Minecraft mc, Spec sp, int n) {
        String pre = String.format(Locale.ROOT, "8h_%02d_%s_", n, sp.id());
        double cy = CY + sp.hover();
        double dz = CZ - sp.dummy();
        // the observer: off to the curse's front-right at 3/4, far enough to frame it, the dummy and the attack
        CurseH h = heights(sp.id());
        double r = 2.5 + h.h * 1.15 + sp.dummy() * 0.3;
        double ox = CX + r * 0.72, oz = CZ - sp.dummy() * 0.45 - r * 0.69;
        // aimed nearer the dummy than the curse, so Epic Fight's target outline lands on the dummy and the curse reads plainly
        double lookX = CX, lookY = CY + 0.4 + h.h * 0.45 + sp.hover() * 0.5, lookZ = CZ - sp.dummy() * 0.62;
        add(4, () -> {
            cmd("kill @e[tag=jjk_ch]");
            cmd("kill @e[tag=jjk_chd]");
            cmd("time set 6000");
            cmd("effect clear @s minecraft:darkness");
            cmd("kill @e[type=jjkcraft:spell_fx]");
            cmd("effect clear @s minecraft:nausea");
            if (sp.id().equals("rail_centipede")) {     // a wall behind the dummy for it to derail into
                cmd(String.format(Locale.ROOT, "fill %d -60 %d %d -58 %d minecraft:stone_bricks", (int) CX - 3, (int) (dz - 2.5), (int) CX + 3, (int) (dz - 2.5)));
            }
        });
        add(30, () -> {
            cmd(String.format(Locale.ROOT, "summon jjkcraft:%s %.2f %.2f %.2f {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f],Tags:[\"jjk_ch\"]}", sp.id(), CX, cy, CZ));
            cmd(String.format(Locale.ROOT, "summon jjkcraft:training_dummy %.2f %.2f %.2f {Rotation:[0f,0f],Tags:[\"jjk_chd\"]}", CX, CY, dz));
            look(ox, CY, oz, lookX, lookY, lookZ);
        });
        add(2, () -> shot(pre + "a_idle_day"));
        add(20, () -> cmd("time set 18000"));          // the server can lag the client a few ticks: wait well past the change
        add(2, () -> shot(pre + "b_idle_night_glow"));
        add(20, () -> cmd("time set 6000"));
        add(4, () -> {
            server(mc, srv -> {
                CurseEntity c = curse(srv);
                TrainingDummy d = dummy(srv);
                if (c == null || d == null) {
                    log("SMOKE FAIL curse " + sp.id() + " not found to attack (curse " + (c != null) + ", dummy " + (d != null) + ")");
                    return;
                }
                c.setNoAi(false);                       // it moves and turns for real from here
                c.setTarget(d);
                if (sp.atk().equals("blink")) {
                    if (!HighCurses.blink(c)) log("SMOKE FAIL smile curse could not teleport behind the dummy");
                } else {
                    HighCurses.force(c, sp.atk());
                }
            });
        });
        // add(wait, r) runs r and then waits: each shot is preceded by a wait step so it lands that many ticks after the force
        int prev = 4;
        for (int i = 0; i < sp.shots().length; i++) {
            int at = sp.shots()[i];
            String name = pre + "c" + (char) ('a' + i) + "_" + sp.names()[i];
            if (at - prev > 0) add(at - prev, () -> {});
            add(0, () -> shot(name));
            prev = at;
        }
        add(6, () -> {});
        if (sp.special()) {
            add(2, () -> server(mc, srv -> {
                CurseEntity c = curse(srv);
                if (c == null) return;
                c.moveTo(CX, cy, CZ, 180f, 0f);        // fast movers (the conductor's rush) can leave the frame: bring it back first
                TrainingDummy d = dummy(srv);
                if (d != null) {                        // knockback attacks (the last train) can throw the dummy out of frame too
                    d.setDeltaMovement(0, 0, 0);
                    d.moveTo(CX, CY, dz, 0f, 0f);
                    c.setTarget(d);
                }
                c.hurt(c.damageSources().generic(), c.getMaxHealth() * 0.9f);
            }));
            add(17, () -> {});
            add(40, () -> shot(pre + "d_phase_burst"));
            add(4, () -> server(mc, srv -> {
                CurseEntity c = curse(srv);
                if (c != null && c.distanceToSqr(CX, cy, CZ) > 36) c.moveTo(CX, cy, CZ, 180f, 0f);
                TrainingDummy d = dummy(srv);
                if (d != null && d.distanceToSqr(CX, CY, dz) > 4) d.moveTo(CX, CY, dz, 0f, 0f);
            }));
            add(4, () -> shot(pre + "e_phase_two_aura"));
        }
        add(2, () -> server(mc, srv -> {
            CurseEntity c = curse(srv);
            if (c != null) c.kill();
        }));
        add(9, () -> {});
        add(16, () -> shot(pre + "f_death"));
        add(4, () -> {
            String id = sp.id();
            boolean ok = true;
            for (String what : sp.special() ? new String[]{"spawned", "attacked", "phase", "died"} : new String[]{"spawned", "attacked", "died"}) {
                if (!HighCurses.SEEN.contains(id + " " + what)) {
                    log("SMOKE FAIL curse " + id + " never " + what);
                    ok = false;
                }
            }
            if (ok) log("SMOKE curse ok " + id + " spawned/attacked/" + (sp.special() ? "phase/" : "") + "died");
            if (id.equals("rail_centipede")) {
                log("SMOKE curse rail_centipede derailed: " + HighCurses.SEEN.contains("rail_centipede derailed"));
                cmd(String.format(Locale.ROOT, "fill %d -60 %d %d -58 %d minecraft:air", (int) CX - 3, (int) (dz - 2.5), (int) CX + 3, (int) (dz - 2.5)));
            }
        });
    }

    record CurseH(double h) {}

    static CurseH heights(String id) {
        return switch (id) {
            case "rail_centipede", "doll_choir", "well_mouth" -> new CurseH(1.6);
            case "night_parade_herald", "veil_keeper", "hanging_shrine" -> new CurseH(3.5);
            case "tunnel_maw", "kiln_father", "orchard_widow", "grave_bloom", "wanderer_of_ruin", "shibuya_conductor" -> new CurseH(3.0);
            default -> new CurseH(2.5);
        };
    }

    static void look(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dz = tz - z, dy = ty - (y + 1.62);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
    }

    static void server(Minecraft mc, Consumer<MinecraftServer> r) {
        MinecraftServer srv = mc.getSingleplayerServer();
        if (srv == null) {
            log("SMOKE FAIL no integrated server");
            return;
        }
        srv.execute(() -> {
            try {
                r.accept(srv);
            } catch (RuntimeException ex) {
                log("SMOKE FAIL curses-high server step " + ex);
            }
        });
    }

    static CurseEntity curse(MinecraftServer srv) {
        return first(srv.overworld(), CurseEntity.class, "jjk_ch");
    }

    static TrainingDummy dummy(MinecraftServer srv) {
        return first(srv.overworld(), TrainingDummy.class, "jjk_chd");
    }

    static <T extends Entity> T first(ServerLevel lvl, Class<T> type, String tag) {
        for (T e : lvl.getEntities(EntityTypeTest.forClass(type), x -> x.getTags().contains(tag) && x.isAlive())) return e;
        return null;
    }
}
