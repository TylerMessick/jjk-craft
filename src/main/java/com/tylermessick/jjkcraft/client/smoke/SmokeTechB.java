package com.tylermessick.jjkcraft.client.smoke;

import com.tylermessick.jjkcraft.client.cast.CastClient;
import com.tylermessick.jjkcraft.client.cast.CastKeys;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import java.util.function.Consumer;

import static com.tylermessick.jjkcraft.client.smoke.SmokeDriver.*;

/**
 * M5 smoke section: Cursed Speech, Ratio, Boogie Woogie, Cursed Spirit Manipulation (owner m5-b). Shots cs_, ra_, bw_,
 * sm_ NN_*. Its own arena round (-60, -60, -60): 400 HP husks that cannot walk as targets, a stone-brick wall for
 * Collapse and a stepped slope for the angled casts. Every move is cast at least once and shot at its contact frame;
 * the voice, the cleaver dash, the swap and the serpent's ram are also cast at an angle up the slope.
 */
final class SmokeTechB {
    private SmokeTechB() {}

    static final double OX = -60, OY = -60, OZ = -60;
    static final CameraType BACK = CameraType.THIRD_PERSON_BACK, FRONT = CameraType.THIRD_PERSON_FRONT;

    record Shot(int t, CameraType cam, String name) {}

    static Shot s(int t, CameraType cam, String name) {
        return new Shot(t, cam, name);
    }

    /** Presses {@code slot} (held {@code hold} ticks), takes each shot {@code t} ticks after the press, then checks the cast. */
    static void cast(Minecraft mc, String slot, String expect, int hold, Shot... shots) {
        int[] before = new int[1];
        TreeMap<Integer, List<Runnable>> ev = new TreeMap<>();
        ev.computeIfAbsent(0, k -> new ArrayList<>()).add(() -> {
            before[0] = CastClient.startedCount;
            CastKeys.force(slot, true);
            log("SMOKE cast " + slot + " -> " + expect);
        });
        ev.computeIfAbsent(hold, k -> new ArrayList<>()).add(() -> CastKeys.force(slot, false));
        int end = hold + 4;
        for (Shot sh : shots) {
            ev.computeIfAbsent(Math.max(1, sh.t - 1), k -> new ArrayList<>()).add(() -> mc.options.setCameraType(sh.cam));
            ev.computeIfAbsent(sh.t, k -> new ArrayList<>()).add(() -> shot(sh.name));
            end = Math.max(end, sh.t + 2);
        }
        ev.computeIfAbsent(end, k -> new ArrayList<>()).add(() -> checkCast(expect, before[0]));
        add(2, () -> mc.options.setCameraType(shots.length > 0 ? shots[0].cam : BACK));
        List<Integer> keys = new ArrayList<>(ev.keySet());
        for (int i = 0; i < keys.size(); i++) {
            int t = keys.get(i);
            int next = i + 1 < keys.size() ? keys.get(i + 1) : t + 4;
            List<Runnable> rs = ev.get(t);
            add(next - t, () -> rs.forEach(Runnable::run));
        }
    }

    /** Runs {@code fn} on the integrated server with the caster's server player. */
    static void srv(Minecraft mc, Consumer<ServerPlayer> fn) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p != null) fn.accept(p);
        });
    }

    /** Puts the caster at (x, y, z) looking at (tx, ty, tz). */
    static void stand(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x, dy = ty - (y + 1.62), dz = tz - z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        cmd(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", x, y, z, yaw, pitch));
    }

    static void husk(double x, double y, double z) {
        cmd(String.format(Locale.ROOT,
                "summon minecraft:husk %.1f %.1f %.1f {PersistenceRequired:1b,Rotation:[90f,0f],Tags:[\"jjk_tb\"],attributes:[{id:\"minecraft:generic.max_health\",base:400},{id:\"minecraft:generic.movement_speed\",base:0.0}],Health:400f}",
                x, y, z));
    }

    /** Everything that is not a player or an effect, near the arena, out of the way. */
    static void clearTargets() {
        cmd(String.format(Locale.ROOT, "tp @e[type=!minecraft:player,type=!jjkcraft:spell_fx,x=%.0f,y=%.0f,z=%.0f,distance=..50] 0 -200 0", OX, OY, OZ));
    }

    static void fresh(String tech) {
        cmd("jjk technique jjkcraft:" + tech);
        cmd("jjk debug grade 5");
        cmd("jjk debug ce 100");
        cmd("jjk debug cooldowns");
    }

    static void again() {
        cmd("jjk debug cooldowns");
        cmd("jjk debug ce 100");
    }

    static int fxCount(Minecraft mc, String kind) {
        int n = 0;
        if (mc.level == null) return 0;
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof SpellFx f && kind.equals(f.kind())) n++;
        return n;
    }

    static void scene(Minecraft mc) {
        add(1, () -> log("SMOKE section SmokeTechB"));
        add(6, () -> {
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f -90 0", OX, OY, OZ));
            cmd("time set 6000");
            cmd("weather clear");
            cmd("difficulty easy");
        });
        add(20, () -> {
            cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:air", OX - 6, OY, OZ - 24, OX + 20, OY + 10, OZ + 20));
            cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:grass_block", OX - 6, OY - 1, OZ - 24, OX + 20, OY - 1, OZ + 20));
            // the slope for the angled casts: five steps rising toward +X
            for (int i = 0; i < 5; i++)
                cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:stone_bricks", OX + 6 + i, OY, OZ + 8, OX + 6 + i, OY + i, OZ + 14));
            // the wall for Collapse: 11 wide, 8 high, 2 thick
            cmd(String.format(Locale.ROOT, "fill %.0f %.0f %.0f %.0f %.0f %.0f minecraft:stone_bricks", OX + 4, OY, OZ - 20, OX + 5, OY + 7, OZ - 10));
            SmokeTenShadows.efTargetGuide(false);
        });
        speech(mc);
        ratio(mc);
        boogie(mc);
        spirits(mc);
        add(10, () -> {
            clearTargets();
            cmd("time set 13000");
            cmd("difficulty peaceful");
            mc.options.setCameraType(BACK);
            SmokeTenShadows.efTargetGuide(true);
            srv(mc, p -> {
                TechBData b = TechB.data(p);
                b.roster.clear();
                b.silenceUntil = 0;
                p.getData(ModAttachments.SORCERER).throatStrain = 0;
                TechB.sync(p, true);
            });
            cmd("tp @s 20 -60 0 -90 0");
        });
    }

    // ---------------------------------------------------------------- Cursed Speech

    private static void speech(Minecraft mc) {
        add(6, () -> {
            fresh("cursed_speech");
            husk(OX + 6, OY, OZ);
            husk(OX + 7, OY, OZ + 2);
            stand(OX, OY, OZ, OX + 6, OY + 1, OZ + 1);
        });
        add(14, () -> { mc.options.setCameraType(BACK); shot("cs_00_techbar_strain"); });
        cast(mc, "z", "dont_move", 2, s(5, FRONT, "cs_01_dont_move_seal"), s(8, BACK, "cs_02_dont_move_voice"), s(16, BACK, "cs_03_dont_move_bind"));
        add(30, SmokeTechB::again);
        cast(mc, "x", "blast_away", 2, s(7, BACK, "cs_04_blast_away_voice"), s(13, BACK, "cs_05_blast_away_thrown"));
        add(30, () -> {
            clearTargets();
            husk(OX + 6, OY, OZ);
            husk(OX + 7, OY, OZ + 2);
            again();
            stand(OX, OY, OZ, OX + 6, OY, OZ + 0.5);
        });
        cast(mc, "c", "get_crushed", 2, s(8, BACK, "cs_06_get_crushed_falls"), s(12, BACK, "cs_07_get_crushed_impact"));
        add(20, () -> { again(); stand(OX, OY, OZ, OX + 6, OY + 1, OZ + 1); });
        cast(mc, "v", "sleep", 2, s(9, BACK, "cs_08_sleep_voice"), s(30, BACK, "cs_09_sleep_drowse"));
        add(20, () -> { again(); srv(mc, p -> p.getData(ModAttachments.SORCERER).throatStrain = 0); });
        // Explode, FULL cinematic: the seal close-up, the word, the detonation, after
        cast(mc, "b", "explode", 2, s(6, BACK, "cs_10_explode_seal"), s(17, BACK, "cs_11_explode_word"), s(21, BACK, "cs_12_explode_blast"),
                s(28, BACK, "cs_13_explode_after"));
        add(30, () -> {
            again();
            srv(mc, p -> p.getData(ModAttachments.SORCERER).throatStrain = 0);
            // angled and on the slope: Don't Move up the steps at a husk standing three steps up
            clearTargets();
            husk(OX + 8, OY + 3, OZ + 11);
            stand(OX - 1, OY, OZ + 17, OX + 8, OY + 4, OZ + 11);
        });
        cast(mc, "z", "dont_move", 2, s(8, BACK, "cs_14_dont_move_angled_slope"), s(16, BACK, "cs_15_bind_on_slope"));
        // the overflow: strain 95, a command that would pass 100 breaks the voice
        add(30, () -> {
            cmd("jjk debug cooldowns");
            srv(mc, p -> {
                p.getData(ModAttachments.SORCERER).throatStrain = 95;
                TechB.sync(p, true);
            });
            mc.options.setCameraType(FRONT);
        });
        add(4, () -> shot("cs_16_strain_95_hud"));
        rejected(mc, "cs_17_overflow_cough", "z", "SILENCED");
        add(4, () -> mc.options.setCameraType(BACK));
        add(4, () -> shot("cs_18_silenced_hud"));
        add(4, () -> srv(mc, p -> {
            TechB.data(p).silenceUntil = 0;
            p.getData(ModAttachments.SORCERER).throatStrain = 0;
            TechB.sync(p, true);
        }));
    }

    // ---------------------------------------------------------------- Ratio

    private static void ratio(Minecraft mc) {
        add(6, () -> {
            clearTargets();
            fresh("ratio");
            husk(OX + 6, OY, OZ);
            stand(OX, OY, OZ, OX + 6, OY + 1.4, OZ);
        });
        add(14, () -> { mc.options.setCameraType(BACK); shot("ra_00_techbar"); });
        cast(mc, "z", "ratio_mark", 2, s(7, BACK, "ra_01_mark_ruler"), s(15, FRONT, "ra_02_mark_line"));
        // a blow on the line: step in and strike at seven tenths
        add(10, () -> stand(OX + 4.4, OY, OZ, OX + 6, OY + 1.95 * 0.7, OZ));
        add(4, () -> {
            var hs = mc.level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, mc.player.getBoundingBox().inflate(6));
            if (!hs.isEmpty()) {
                mc.gameMode.attack(mc.player, hs.get(0));
                mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
        });
        add(2, () -> { mc.options.setCameraType(BACK); shot("ra_03_line_critical"); log("SMOKE ratio line crits seen=" + fxCount(mc, "ra_crit")); });
        // Overtime: refused by day, then at night the tie comes off
        add(10, () -> stand(OX, OY, OZ, OX + 6, OY + 1.4, OZ));
        rejected(mc, "ra_04_overtime_daytime", "x", "NEEDS");
        add(4, () -> cmd("time set 14000"));
        cast(mc, "x", "overtime", 2, s(5, FRONT, "ra_05_overtime_tie"), s(11, FRONT, "ra_06_overtime_tie_off"), s(30, BACK, "ra_07_overtime_held"));
        add(4, () -> CastKeys.force("x", true));
        add(3, () -> CastKeys.force("x", false));
        add(6, () -> cmd("time set 6000"));
        // Collapse at the wall, FULL cinematic, a husk by the wall
        add(6, () -> {
            again();
            clearTargets();
            husk(OX + 3, OY, OZ - 13);
            stand(OX + 1.2, OY, OZ - 15, OX + 4, OY + 2.2, OZ - 15);
        });
        cast(mc, "c", "collapse", 2, s(5, BACK, "ra_08_collapse_grid"), s(14, BACK, "ra_09_collapse_strike"), s(18, BACK, "ra_10_collapse_shatter"),
                s(25, BACK, "ra_11_collapse_shrapnel"), s(40, BACK, "ra_12_collapse_rubble"));
        // Cleaver Rush at the husk, then again at an angle up the slope
        add(20, () -> {
            again();
            clearTargets();
            husk(OX + 5, OY, OZ);
            stand(OX, OY, OZ, OX + 5, OY + 1, OZ);
        });
        cast(mc, "v", "cleaver_rush", 2, s(7, BACK, "ra_13_cleave_1"), s(13, BACK, "ra_14_cleave_2"), s(19, FRONT, "ra_15_cleave_3"),
                s(28, BACK, "ra_16_cleave_line"));
        add(20, () -> {
            again();
            clearTargets();
            husk(OX + 8, OY + 3, OZ + 11);
            stand(OX + 4, OY + 1, OZ + 15, OX + 8, OY + 4, OZ + 11);
        });
        cast(mc, "v", "cleaver_rush", 2, s(19, BACK, "ra_17_cleaver_angled_slope"), s(28, BACK, "ra_18_cleaver_slope_line"));
    }

    // ---------------------------------------------------------------- Boogie Woogie

    private static void boogie(Minecraft mc) {
        add(10, () -> {
            clearTargets();
            fresh("boogie_woogie");
            husk(OX + 7, OY, OZ);
            husk(OX + 5, OY, OZ + 4);
            stand(OX, OY, OZ, OX + 7, OY + 1, OZ);
        });
        add(14, () -> { mc.options.setCameraType(BACK); shot("bw_00_techbar"); });
        cast(mc, "z", "swap_self", 2, s(4, FRONT, "bw_01_clap"), s(6, BACK, "bw_02_swap_self"), s(10, BACK, "bw_03_swap_after"));
        // tag both husks with a look, then Swap Pair
        add(10, () -> { cmd("jjk debug cooldowns"); stand(OX, OY, OZ, OX + 7, OY + 1, OZ); });
        add(14, () -> stand(OX, OY, OZ, OX + 5, OY + 1, OZ + 4));
        add(14, () -> { mc.options.setCameraType(BACK); shot("bw_04_two_tagged"); log("SMOKE boogie tags=" + fxCount(mc, "bw_tag")); });
        cast(mc, "x", "swap_pair", 2, s(6, BACK, "bw_05_swap_pair"));
        // Fake Clap: the same clap, nothing swaps; mobs on the caster flinch aside
        add(10, () -> { cmd("jjk debug cooldowns"); stand(OX, OY, OZ, OX + 6, OY + 1, OZ + 2); });
        cast(mc, "c", "fake_clap", 2, s(5, FRONT, "bw_06_fake_clap"), s(12, BACK, "bw_07_fake_clap_flinch"));
        // Brother Rush on a husk eight blocks out
        add(10, () -> {
            again();
            clearTargets();
            husk(OX + 8, OY, OZ);
            stand(OX, OY, OZ, OX + 8, OY + 1, OZ);
        });
        cast(mc, "v", "brother_rush", 2, s(4, BACK, "bw_08_rush_pebble_swap"), s(8, BACK, "bw_09_rush_punch_1"), s(13, BACK, "bw_10_rush_behind"),
                s(17, BACK, "bw_11_rush_punch_2"), s(27, BACK, "bw_12_rush_last_punch"));
        // Swap Self at an angle onto the slope
        add(16, () -> {
            cmd("jjk debug cooldowns");
            clearTargets();
            husk(OX + 8, OY + 3, OZ + 11);
            stand(OX - 1, OY, OZ + 17, OX + 8, OY + 4, OZ + 11);
        });
        cast(mc, "z", "swap_self", 2, s(6, BACK, "bw_13_swap_angled_slope"), s(12, BACK, "bw_14_swapped_onto_slope"));
    }

    // ---------------------------------------------------------------- Cursed Spirit Manipulation

    private static void spirits(Minecraft mc) {
        add(10, () -> {
            clearTargets();
            fresh("cursed_spirit_manipulation");
            cmd(String.format(Locale.ROOT, "summon jjkcraft:jar_head %.1f %.1f %.1f {NoAI:1b,Rotation:[90f,0f],PersistenceRequired:1b}", OX + 3.5, OY, OZ));
            stand(OX, OY, OZ, OX + 3.5, OY + 0.7, OZ);
        });
        add(10, () -> cmd("data merge entity @e[type=jjkcraft:jar_head,limit=1,sort=nearest] {Health:1f}"));
        add(8, () -> { mc.options.setCameraType(BACK); shot("sm_00_techbar_empty_roster"); });
        cast(mc, "z", "absorb", 2, s(8, BACK, "sm_01_absorb_pull"), s(13, BACK, "sm_02_absorb_into_palm"), s(19, FRONT, "sm_03_absorb_swallow"));
        // a stocked roster for the rest: the Prism Serpent and a few more
        add(10, () -> srv(mc, p -> {
            TechBData b = TechB.data(p);
            for (String id : new String[]{"school_bell", "prism_serpent", "smile_curse", "fly_head"}) {
                CurseEntity c = CurseEntities.type(id).create(p.level());
                if (c == null) continue;
                b.roster.add(new TechBData.Entry(id, c.grade()));
                c.discard();
            }
            // Roster Swap moves the selection on by one, onto the school bell that Release then sends out
            int bell = 0;
            for (int i = 0; i < b.roster.size(); i++) if ("school_bell".equals(b.roster.get(i).curse)) bell = i;
            b.selected = Math.floorMod(bell - 1, b.roster.size());
            TechB.sync(p, true);
        }));
        add(6, () -> { mc.options.setCameraType(BACK); shot("sm_04_roster_hud"); });
        cast(mc, "c", "roster_swap", 2, s(5, FRONT, "sm_05_roster_swap"));
        add(6, () -> {
            cmd("jjk debug ce 100");
            husk(OX + 9, OY, OZ + 2);
            stand(OX, OY, OZ, OX + 4, OY, OZ);
        });
        cast(mc, "x", "release", 2, s(6, BACK, "sm_06_release_rift"), s(15, BACK, "sm_07_release_rises"), s(45, BACK, "sm_08_released_ally"));
        // Prism Serpent: ride and ram along +X, then at an angle up toward the slope
        add(10, () -> {
            again();
            stand(OX, OY, OZ, OX + 12, OY + 1.4, OZ);
        });
        cast(mc, "v", "prism_serpent", 2, s(9, BACK, "sm_09_serpent_surge"), s(18, BACK, "sm_10_serpent_ram"), s(34, BACK, "sm_11_serpent_after"));
        add(30, () -> {
            again();
            stand(OX - 2, OY, OZ + 18, OX + 9, OY + 4, OZ + 10);
        });
        cast(mc, "v", "prism_serpent", 2, s(16, BACK, "sm_12_serpent_angled_slope"));
        // Maximum: Uzumaki, FULL cinematic: the curses pour out, the vortex, the blast
        add(40, () -> {
            again();
            husk(OX + 12, OY, OZ);
            stand(OX, OY, OZ, OX + 12, OY + 1.4, OZ);
        });
        cast(mc, "b", "uzumaki", 2, s(8, BACK, "sm_13_uzumaki_pour"), s(20, BACK, "sm_14_uzumaki_vortex"), s(30, BACK, "sm_15_uzumaki_full_vortex"),
                s(36, BACK, "sm_16_uzumaki_blast"), s(46, BACK, "sm_17_uzumaki_after"));
        add(10, () -> shot("sm_18_roster_spent_hud"));
    }
}
