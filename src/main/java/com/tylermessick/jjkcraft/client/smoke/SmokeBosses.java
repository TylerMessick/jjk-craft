package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.boss.DisasterBoss;
import com.tylermessick.jjkcraft.boss.RerollToken;
import com.tylermessick.jjkcraft.boss.Rootmaw;
import com.tylermessick.jjkcraft.client.cinematic.CinematicDirector;
import com.tylermessick.jjkcraft.client.domain.ClientDomainState;
import com.tylermessick.jjkcraft.entity.SpellFx;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.add;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.cmd;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.log;

/**
 * M6 smoke section (owner m6-a): the four disaster bosses. Shots bo_NN_*. Own site at (300, -60, 300): a grass field.
 * Each boss is summoned facing the camera player (who wears Resistance V): its spawn clip, idle, two Phase 1 moves (the
 * telegraph on the ground and the boss-bar warning, then the hit), Phase 2 forced at 65% HP (its cinematic and a Phase 2
 * move), Phase 3 at 32% (its cinematic, then the domain where it has one, inside and out), then /kill and its death
 * clip and drops.
 */
final class SmokeBosses {
    private SmokeBosses() {}

    static final double X0 = 300, Y0 = -60, Z0 = 300;

    static String at(double dx, double dy, double dz) {
        return String.format(Locale.ROOT, "%.2f %.2f %.2f", X0 + dx, Y0 + dy, Z0 + dz);
    }

    /** Runs fn on the server with the boss of type id near the site (logs a FAIL if there is none). */
    static void boss(Minecraft mc, String id, Consumer<DisasterBoss> fn) {
        SmokeTechB.srv(mc, p -> {
            List<DisasterBoss> l = p.serverLevel().getEntitiesOfClass(DisasterBoss.class, p.getBoundingBox().inflate(60), b -> b.bossId().equals(id) && b.isAlive());
            if (l.isEmpty()) log("SMOKE FAIL bo: no " + id + " near the site");
            else fn.accept(l.get(0));
        });
    }

    static void withPlayer(Minecraft mc, String id, java.util.function.BiConsumer<ServerPlayer, DisasterBoss> fn) {
        SmokeTechB.srv(mc, p -> {
            List<DisasterBoss> l = p.serverLevel().getEntitiesOfClass(DisasterBoss.class, p.getBoundingBox().inflate(60), b -> b.bossId().equals(id) && b.isAlive());
            if (!l.isEmpty()) fn.accept(p, l.get(0));
        });
    }

    static long kinds(String kind) {
        return SmokeTenShadows.all(SpellFx.class).stream().filter(f -> kind.equals(f.kind())).count();
    }

    static BooleanSupplier has(String kind) {
        return () -> kinds(kind) > 0;
    }

    /** A move forced on the boss at the player; shots during the wind-up (telegraph) and at the hit. */
    static void move(SmokeTenShadows.TL s, Minecraft mc, int t, String id, String moveId, int wind, int hitAt, String n) {
        s.at(t, () -> withPlayer(mc, id, (p, b) -> {
            b.setTarget(p);
            if (!b.force(moveId)) log("SMOKE FAIL bo: " + id + " has no move " + moveId);
            else log("SMOKE bo " + id + " " + moveId);
        }));
        s.shot(t + Math.max(2, wind / 2), "bo_" + n + "a_" + id + "_" + moveId + "_telegraph");
        s.shot(t + wind + hitAt, "bo_" + n + "b_" + id + "_" + moveId);
    }

    static void phase(SmokeTenShadows.TL s, Minecraft mc, int t, String id, int n, float frac, String num) {
        s.at(t, () -> boss(mc, id, b -> b.setHealth(b.getMaxHealth() * frac)));
        s.when(t + 1, t + 20, CinematicDirector::active, "bo_" + num + "a_" + id + "_p" + n + "_cine");
        s.shot(t + 32, "bo_" + num + "b_" + id + "_p" + n + "_cine_impact");
        s.at(t + 34, () -> boss(mc, id, b -> log(b.phase() == n ? "SMOKE bo " + id + " phase " + n
                : "SMOKE FAIL bo: " + id + " is in phase " + b.phase() + ", not " + n)));
        s.shot(t + 62, "bo_" + num + "c_" + id + "_p" + n);
    }

    static void scene(Minecraft mc) {
        add(1, () -> log("SMOKE section SmokeBosses"));
        SmokeTenShadows.TL s = new SmokeTenShadows.TL();
        s.at(0, () -> {
            cmd("jjk domain endall");
            cmd("time set 6000");
            cmd("weather clear");
            cmd("difficulty easy");
            cmd("tp @s " + at(0, 0, -12) + " 0 8");
        });
        s.at(10, () -> {
            cmd("fill " + at(-24, 0, -24) + " " + at(24, 16, 24) + " minecraft:air");
            cmd("fill " + at(-24, -1, -24) + " " + at(24, -1, 24) + " minecraft:grass_block");
            cmd("effect give @s minecraft:resistance 900 4 true");
            cmd("effect give @s minecraft:fire_resistance 900 0 true");
            cmd("effect give @s minecraft:regeneration 900 2 true");
            Minecraft.getInstance().options.setCameraType(CameraType.THIRD_PERSON_BACK);
            Minecraft.getInstance().options.hideGui = false;
            SmokeLimitless.cinematics("full");
        });
        s.commit(20);
        one(mc, "rootmaw", "10", new String[][]{{"root_eruption", "18", "8"}, {"branch_sweep", "10", "2"}, {"flower_field", "20", "12"}, {"root_cage", "24", "14"}}, false);
        add(1, () -> boss(mc, "rootmaw", b -> log("SMOKE bo rootmaw bark plates " + ((Rootmaw) b).plates())));
        one(mc, "tidewyrm", "20", new String[][]{{"tide_surge", "16", "6"}, {"fish_swarm", "14", "16"}, {"whirlpool", "20", "20"}, {"fin_slash", "9", "2"}}, true);
        one(mc, "cindercrown", "30", new String[][]{{"volcano", "12", "30"}, {"ember_insects", "14", "14"}, {"maximum_meteor", "30", "70"}, {"crown_flare", "18", "2"}}, true);
        one(mc, "patchwork", "40", new String[][]{{"stitch_lash", "10", "2"}, {"transfigured_horde", "20", "16"}, {"spike_shell", "14", "2"}, {"instant_spirit_body", "16", "14"}}, true);
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("kill @e[type=jjkcraft:transfigured_human]");
            cmd("effect clear @s");
            Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        });
    }

    /** One boss: spawn, two Phase 1 moves, Phase 2 and a move, Phase 3 and a move, the domain, death and drops. */
    static void one(Minecraft mc, String id, String num, String[][] moves, boolean domain) {
        SmokeTenShadows.TL s = new SmokeTenShadows.TL();
        int n0 = Integer.parseInt(num);
        s.at(0, () -> {
            cmd("jjk domain endall");
            cmd("kill @e[type=jjkcraft:transfigured_human]");
            cmd("tp @s " + at(0, 0, -12) + " 0 8");
            cmd("summon jjkcraft:" + id + " " + at(0, 0, 0) + " {Rotation:[180f,0f]}");
            log("SMOKE bo summon " + id);
        });
        s.shot(14, "bo_" + n0 + "a_" + id + "_spawn");
        s.shot(48, "bo_" + n0 + "b_" + id + "_idle");
        int t = 52;
        move(s, mc, t, id, moves[0][0], Integer.parseInt(moves[0][1]), Integer.parseInt(moves[0][2]), String.valueOf(n0 + 1));
        t += 26 + Integer.parseInt(moves[0][1]) + Integer.parseInt(moves[0][2]);
        s.at(t - 4, () -> cmd("tp @s " + at(0, 0, -5) + " 0 20"));   // closer for the melee move
        move(s, mc, t, id, moves[1][0], Integer.parseInt(moves[1][1]), Integer.parseInt(moves[1][2]), String.valueOf(n0 + 2));
        t += 24 + Integer.parseInt(moves[1][1]) + Integer.parseInt(moves[1][2]);
        s.at(t - 4, () -> cmd("tp @s " + at(0, 0, -11) + " 0 8"));
        phase(s, mc, t, id, 2, 0.65f, String.valueOf(n0 + 3));
        t += 66;
        move(s, mc, t, id, moves[2][0], Integer.parseInt(moves[2][1]), Integer.parseInt(moves[2][2]), String.valueOf(n0 + 4));
        t += 24 + Integer.parseInt(moves[2][1]) + Integer.parseInt(moves[2][2]);
        s.at(t - 4, () -> cmd("tp @s " + at(0, 0, -9) + " 0 10"));
        phase(s, mc, t, id, 3, 0.32f, String.valueOf(n0 + 5));
        t += 66;
        if (domain) {
            // the domain is cast as the Phase 3 change ends (52 ticks after it began): expansion cinematic, then inside
            int d0 = t;
            s.when(d0 - 20, d0 + 40, () -> ClientDomainState.phase != com.tylermessick.jjkcraft.net.S2CDomainState.NONE, "bo_" + (n0 + 6) + "a_" + id + "_domain_cast");
            s.shot(d0 + 60, "bo_" + (n0 + 6) + "b_" + id + "_domain_expansion");
            s.shot(d0 + 110, "bo_" + (n0 + 6) + "c_" + id + "_domain_inside");
            s.at(d0 + 112, () -> log("SMOKE bo " + id + " domain phase " + ClientDomainState.phase));
            s.shot(d0 + 150, "bo_" + (n0 + 6) + "d_" + id + "_domain_surehit");
            s.at(d0 + 156, () -> cmd("jjk domain endall"));
            t = d0 + 176;
        }
        move(s, mc, t, id, moves[3][0], Integer.parseInt(moves[3][1]), Integer.parseInt(moves[3][2]), String.valueOf(n0 + 7));
        t += 24 + Integer.parseInt(moves[3][1]) + Integer.parseInt(moves[3][2]);
        s.at(t, () -> cmd("kill @e[type=jjkcraft:" + id + "]"));
        s.shot(t + 22, "bo_" + (n0 + 8) + "a_" + id + "_death");
        s.at(t + 70, () -> SmokeTechB.srv(mc, p -> {
            var items = p.serverLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(40));
            StringBuilder sb = new StringBuilder("SMOKE bo " + id + " drops:");
            for (ItemEntity it : items) {
                String tech = RerollToken.technique(it.getItem());
                sb.append(' ').append(it.getItem().getItem().toString()).append(tech != null ? "(" + tech + ")" : "");
            }
            log(sb.toString());
            items.forEach(ItemEntity::discard);
        }));
        s.at(t + 72, () -> cmd("kill @e[type=jjkcraft:transfigured_human]"));
        s.commit(t + 76);
    }
}
