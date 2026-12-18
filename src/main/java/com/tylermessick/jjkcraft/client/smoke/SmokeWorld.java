package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.curse.CurseRenderer;
import com.tylermessick.jjkcraft.client.world.WorldClient;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.world.NegativeEnergy;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.BACK;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.FP;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.add;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.cmd;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.log;
import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.shot;

/**
 * M4 world section (m4-world), shots 8x: a curse as a non-sorcerer sees it (heat shimmer) and as a sorcerer and a
 * Heavenly Restriction see it, the Negative Energy readout on F3 (villagers + night, then pinned), curses spawned at
 * night by the value (forced attempts in front of the player, so the shot shows them), and an exorcism lowering the
 * value with the death clip and the dissolve. Site: around (-40, -60, 70), away from the other sections.
 */
final class SmokeWorld {
    private SmokeWorld() {}

    static final double X = -40, Y = -60, Z = 70;
    private static final int[] before = {-1};

    static void scene(Minecraft mc) {
        // add(wait, step) runs the step, then waits: each wait below is the time until the next step.
        // ------------------------------------------------------------ visibility, by day so the shimmer is judged fairly
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("jjk ne purge");
            cmd(String.format(Locale.ROOT, "kill @e[type=!minecraft:player,x=%.0f,y=%.0f,z=%.0f,distance=..48]", X, Y, Z));
            cmd("gamerule doMobSpawning false");
            cmd("difficulty easy");
            cmd("time set 6000");
            cmd("jjk reset");
            // yaw 30: the curse stands off the axes, 4.5 blocks ahead on the look line
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 30 8", X, Y, Z));
            mc.options.setCameraType(FP);
            mc.options.hideGui = true;
        });
        add(40, () -> {
            double fx = -Math.sin(Math.toRadians(30)), fz = Math.cos(Math.toRadians(30));
            cmd(String.format(Locale.ROOT, "summon jjkcraft:roppongi_lump %.2f %.1f %.2f {NoAI:1b,PersistenceRequired:1b,Rotation:[210f,0f],Tags:[\"jjk_w\"]}",
                    X + fx * 4.5, Y, Z + fz * 4.5));
        });
        add(4, () -> {
            boolean awake = mc.player.getData(ModAttachments.SORCERER).awakened();
            log("SMOKE world: non-sorcerer view, awakened=" + awake + ", shimmer=" + CurseRenderer.shimmerView());
            if (!CurseRenderer.shimmerView()) log("SMOKE FAIL a non-sorcerer should see curses only as a shimmer");
            shot("80_world_shimmer_non_sorcerer");
        });
        add(6, () -> mc.options.setCameraType(BACK));
        add(4, () -> shot("81_world_shimmer_third_person"));
        add(30, () -> {
            mc.options.setCameraType(FP);
            cmd("jjk awaken");
        });
        add(10, () -> {
            cmd("title @s clear");
            cmd("jjk debug origin sorcerer");
        });
        add(4, () -> {
            log("SMOKE world: sorcerer view, shimmer=" + CurseRenderer.shimmerView());
            if (CurseRenderer.shimmerView()) log("SMOKE FAIL a sorcerer should see curses");
            shot("82_world_seen_by_sorcerer");
        });
        add(10, () -> cmd("jjk debug origin heavenly_restriction"));
        add(4, () -> {
            if (CurseRenderer.shimmerView()) log("SMOKE FAIL Heavenly Restriction should see curses");
            shot("83_world_seen_by_heavenly_restriction");
        });

        // ------------------------------------------------------------ the Negative Energy readout: 8 villagers at night
        add(6, () -> {
            cmd("jjk ne purge");
            cmd("jjk ne clear");
            cmd("jjk debug origin sorcerer");
            cmd("time set 18000");
            for (int i = 0; i < 8; i++)
                cmd(String.format(Locale.ROOT, "summon minecraft:villager %.1f %.1f %.1f {NoAI:1b,PersistenceRequired:1b,Tags:[\"jjk_w\"],Rotation:[180f,0f]}",
                        X - 6 + i * 1.3, Y, Z - 4.5));
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 160 12", X + 0.5, Y, Z + 0.5));
        });
        add(30, () -> {
            cmd("jjk ne recount");
            if (!mc.getDebugOverlay().showDebugScreen()) mc.getDebugOverlay().toggleOverlay();
            mc.options.hideGui = false;
        });
        add(4, () -> {
            var ne = WorldClient.ne;
            log("SMOKE world: NE readout " + (ne == null ? "none" : ne.value() + " (villagers " + ne.villagers() + ", deaths " + ne.deaths()
                    + ", night " + ne.night() + ", structures " + ne.structures() + ", exorcised -" + ne.relief() + ")"));
            if (ne == null || ne.villagers() != 8 || ne.night() != NegativeEnergy.NIGHT || ne.value() != 8 + NegativeEnergy.NIGHT)
                log("SMOKE FAIL expected 8 villagers and night in the Negative Energy readout, adding up");
            shot("84_world_ne_readout_villagers_night");
        });
        add(30, () -> {
            cmd("kill @e[tag=jjk_w]");
            cmd("jjk ne set 45");
        });
        add(4, () -> {
            if (WorldClient.value() != 45) log("SMOKE FAIL pinned Negative Energy reads " + WorldClient.value() + ", not 45");
            shot("85_world_ne_pinned_45");
            if (mc.getDebugOverlay().showDebugScreen()) mc.getDebugOverlay().toggleOverlay();
        });

        // ------------------------------------------------------------ night spawns by value (forced attempts ahead)
        spawnAt(mc, 45, "86_world_night_spawn_ne45");
        spawnAt(mc, 70, "87_world_night_spawn_ne70");

        // ------------------------------------------------------------ an exorcism lowers the value
        add(10, () -> {
            cmd("jjk ne purge");
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 30 14", X, Y, Z));
            mc.options.setCameraType(FP);
        });
        add(40, () -> {
            cmd("jjk ne set 45");
            double fx = -Math.sin(Math.toRadians(30)), fz = Math.cos(Math.toRadians(30));
            cmd(String.format(Locale.ROOT, "summon jjkcraft:fly_head %.2f %.1f %.2f {NoAI:1b,PersistenceRequired:1b,Rotation:[210f,0f],Tags:[\"jjk_wk\"]}",
                    X + fx * 3.2, Y, Z + fz * 3.2));
        });
        add(8, () -> {
            before[0] = WorldClient.value();
            log("SMOKE world: before the exorcism NE " + before[0] + ", xp " + mc.player.getData(ModAttachments.SORCERER).xp);
            cmd("damage @e[tag=jjk_wk,limit=1] 1000 minecraft:player_attack by @s");
        });
        add(14, () -> shot("88_world_exorcism_death_clip"));
        add(10, () -> shot("89a_world_exorcism_dissolve"));
        add(24, () -> shot("89b_world_exorcism_gone"));
        add(4, () -> {
            if (!mc.getDebugOverlay().showDebugScreen()) mc.getDebugOverlay().toggleOverlay();
        });
        add(4, () -> {
            int after = WorldClient.value();
            log("SMOKE world: after the exorcism NE " + after + ", xp " + mc.player.getData(ModAttachments.SORCERER).xp);
            if (after < 0 || after >= before[0]) log("SMOKE FAIL exorcising a curse did not lower Negative Energy (" + before[0] + " -> " + after + ")");
            else log("SMOKE world: exorcism lowered Negative Energy " + before[0] + " -> " + after);
            shot("89c_world_ne_after_exorcism");
        });
        add(4, () -> {
            if (mc.getDebugOverlay().showDebugScreen()) mc.getDebugOverlay().toggleOverlay();
            cmd("jjk ne clear");
            cmd("jjk ne purge");
            cmd("time set 13000");
            cmd("difficulty peaceful");
            mc.options.setCameraType(FP);
            mc.options.hideGui = false;
        });
    }

    /** Pins the value, forces a spawn attempt in front of the player, and checks what came against the band. */
    private static void spawnAt(Minecraft mc, int value, String name) {
        add(40, () -> {
            cmd("jjk ne purge");
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 30 10", X, Y, Z));
            cmd("jjk ne set " + value);
            mc.options.setCameraType(FP);
        });
        java.util.Set<Integer> old = new java.util.HashSet<>();
        add(30, () -> {
            mc.level.entitiesForRendering().forEach(en -> { if (en instanceof CurseEntity) old.add(en.getId()); });
            cmd("jjk ne spawn");
        });
        add(4, () -> {
            List<CurseEntity> cs = mc.level.getEntitiesOfClass(CurseEntity.class, new AABB(X - 24, Y - 4, Z - 24, X + 24, Y + 8, Z + 24),
                    c -> c.isAlive() && !old.contains(c.getId()));
            var reg = mc.level.registryAccess().registry(JjkRegistries.CURSE);
            int data = reg.map(r -> r.size()).orElse(0);
            int band = CurseGrades.band(value);
            String what = cs.stream().map(c -> c.curseId() + "/g" + c.grade()).collect(Collectors.joining(", "));
            log("SMOKE world: NE " + value + " (band " + band + ") spawned [" + what + "], curse data files " + data);
            if (data == 0) {
                log("SMOKE world: no curse data on this build, the spawn by value is checked once the curse agents' data is in");
            } else {
                boolean bandHasData = reg.get().stream().anyMatch((CurseDef d) -> CurseGrades.tier(d.grade()) == band && d.spawn().weight() > 0);
                if (bandHasData && cs.isEmpty()) log("SMOKE FAIL no curse spawned at night at Negative Energy " + value);
                for (CurseEntity c : cs)
                    if (CurseGrades.tier(c.grade()) != band) log("SMOKE FAIL " + c.curseId() + " (grade " + c.grade() + ") spawned at Negative Energy " + value);
            }
            shot(name);
        });
        add(6, () -> mc.options.setCameraType(BACK));
        add(4, () -> shot(name + "_back"));
    }
}
