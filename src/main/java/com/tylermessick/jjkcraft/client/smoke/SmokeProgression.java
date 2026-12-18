package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.client.Minecraft;

import java.util.Locale;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * Progression section, shots pg_*: the climb as a player meets it, with no /jjk debug for origin, grade or XP. A reset
 * player (a non-sorcerer) sees a Grade 4 curse only as a shimmer, kills it with an ordinary blow and awakens; then
 * exorcises Grade 4 curses (ordinary player kills) until the XP promotes them to Grade 3 on its own; the technique bar
 * before and after shows the unlocks. The exam and mission steps are in the hub section; the full climb to Special is
 * ProgressionTests.climbFromAwakeningToSpecial.
 */
final class SmokeProgression {
    private SmokeProgression() {}

    static final double X = 110, Y = -60, Z = -110;

    static void scene(Minecraft mc) {
        add(10, () -> {
            cmd("jjk domain endall");
            cmd("jjk ne purge");
            cmd("gamerule doMobSpawning false");
            cmd("difficulty easy");
            cmd("time set 14000");
            cmd("jjk reset");
            cmd(String.format(Locale.ROOT, "execute in minecraft:overworld run tp @s %.1f %.1f %.1f 0 10", X, Y, Z));
            mc.options.setCameraType(FP);
            mc.options.hideGui = false;
        });
        add(30, () -> cmd(String.format(Locale.ROOT, "summon jjkcraft:jar_head %.1f %.1f %.1f {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f],Tags:[\"pg\"]}", X, Y, Z + 4)));
        add(20, () -> {
            SorcererData d = mc.player.getData(ModAttachments.SORCERER);
            log("SMOKE progression: start awakened=" + d.awakened() + " grade=" + d.gradeIndex + " xp=" + d.xp);
            shot("pg_01_non_sorcerer_sees_shimmer");
        });
        // one ordinary blow from the player kills it (the /damage source is a player attack by the player)
        add(6, () -> cmd("execute as @e[tag=pg] run damage @s 100 minecraft:player_attack by @p"));
        add(14, () -> shot("pg_02_awakening"));
        add(50, () -> {
            SorcererData d = mc.player.getData(ModAttachments.SORCERER);
            log(d.awakened() ? "SMOKE progression ok: awakened by a Grade 4 kill, technique " + d.technique
                    : "SMOKE FAIL progression: killing a Grade 4 curse did not awaken");
            shot("pg_03_grade4_bar");
        });
        // exorcise Grade 4 curses until the XP alone promotes to Grade 3 (no exam at this step)
        for (int round = 0; round < 6; round++) {
            final int r = round;
            add(4, () -> {
                for (int i = 0; i < 8; i++)
                    cmd(String.format(Locale.ROOT, "summon jjkcraft:jar_head %.1f %.1f %.1f {NoAI:1b,PersistenceRequired:1b,Rotation:[180f,0f],Tags:[\"pgk\"]}",
                            X - 3.5 + i, Y, Z + 5 + (i % 2)));
            });
            add(r == 2 ? 6 : 10, () -> {
                if (r == 2) shot("pg_04_exorcising");
                cmd("execute as @e[tag=pgk] run damage @s 100 minecraft:player_attack by @p");
            });
            add(20, () -> {
                SorcererData d = mc.player.getData(ModAttachments.SORCERER);
                log("SMOKE progression: after round " + r + " grade=" + d.gradeIndex + " xp=" + d.xp);
            });
        }
        add(4, () -> {
            SorcererData d = mc.player.getData(ModAttachments.SORCERER);
            log(d.gradeIndex >= 1 ? "SMOKE progression ok: promoted to Grade 3 by exorcisms, xp " + d.xp
                    : "SMOKE FAIL progression: 48 Grade 4 exorcisms did not reach Grade 3 (xp " + d.xp + ")");
            cmd("jjk info");
        });
        add(10, () -> shot("pg_05_promoted_grade3"));
        add(4, () -> shot("pg_06_grade3_bar"));
        add(4, () -> cmd("kill @e[tag=pgk]"));
    }
}
