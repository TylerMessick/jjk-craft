package com.tylermessick.jjkcraft.test;

import com.mojang.authlib.GameProfile;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.hub.ExaminerEntity;
import com.tylermessick.jjkcraft.hub.Exams;
import com.tylermessick.jjkcraft.hub.HubData;
import com.tylermessick.jjkcraft.hub.HubReg;
import com.tylermessick.jjkcraft.hub.Mission;
import com.tylermessick.jjkcraft.hub.Missions;
import com.tylermessick.jjkcraft.hub.Progression;
import com.tylermessick.jjkcraft.world.CurseSpawner;
import com.tylermessick.jjkcraft.world.NegativeEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The whole climb, played through the game's own rules with no debug command and no direct write to a player's origin,
 * grade or XP: a fresh non-sorcerer kills a Grade 4 curse and awakens, then takes Jujutsu High missions day after day,
 * goes to each mission's area at night, fights what the spawner would put there, turns missions in, and takes every
 * grade exam when its XP allows, until Special grade. Each mission area is checked to really spawn curses of the
 * mission's grade. Logs the pacing (curses, missions, exams and in-game days per grade).
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ProgressionTests {
    private ProgressionTests() {}

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void climbFromAwakeningToSpecial(GameTestHelper h) {
        ServerLevel L = h.getLevel();
        FakePlayer p = new FakePlayer(L, new GameProfile(UUID.randomUUID(), "jjk-climb")) {
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return false;
            }
        };
        p.setPos(h.absoluteVec(new Vec3(1.5, 1, 1.5)));
        SorcererData d = p.getData(ModAttachments.SORCERER);
        h.assertTrue(!d.awakened(), "a new player starts as a non-sorcerer");
        List<CurseDef> defs = CurseSpawner.defs(L);
        h.assertTrue(!defs.isEmpty(), "no curse data");
        L.setDayTime(18000);   // night: curses come out after dark

        // 1. Awakening: a Grade 4 curse where the player stands, killed with a plain weapon
        BlockPos here = p.blockPosition();
        Optional<CurseDef> first = CurseSpawner.choose(defs, NegativeEnergy.value(L, here), 0, s -> true, L.random, false);
        h.assertTrue(first.isPresent() && CurseGrades.tier(first.get().grade()) == 0,
                "the spawner should put a Grade 4 curse in a quiet field at night, got " + first.map(CurseDef::id).orElse("none"));
        // a curse whose timed defence outlasts the fight is discarded, not killed; meet another one, as a player would
        String met = "";
        for (int tries = 0; tries < 6 && !d.awakened(); tries++) {
            CurseDef g4 = tries == 0 ? first.get()
                    : CurseSpawner.choose(defs, NegativeEnergy.value(L, here), 0, s -> true, L.random, false).orElse(first.get());
            met += g4.id() + " ";
            for (CurseEntity c : CurseSpawner.spawnGroup(L, g4, here)) fight(p, c);
        }
        // a Heavenly Restriction awakening has no technique by design (body and tools instead); every other origin has one
        boolean hr = d.origin == com.tylermessick.jjkcraft.core.Origin.HEAVENLY_RESTRICTION;
        h.assertTrue(d.awakened() && (hr || d.technique != null), "killing a Grade 4 curse should awaken the player (met " + met.trim() + ", origin " + d.origin + ")");
        h.assertTrue(d.gradeIndex == 0, "awakening starts at Grade 4");
        String tech = hr ? "heavenly_restriction" : d.technique.getPath();
        h.assertTrue(hr || JjkRegistries.moves(L.registryAccess()).stream().anyMatch(m -> m.technique().equals(tech)),
                "awakened into " + tech + ", a technique with no moves in this build");

        // 2. The climb
        int[] kills = new int[6], missions = new int[6], examTries = new int[6];
        long[] daysAt = new long[6];
        long startDay = L.getDayTime() / 24000L;
        int lastGrade = 0;
        StringBuilder unlocks = new StringBuilder();
        for (int guard = 0; guard < 4000 && d.gradeIndex < 5; guard++) {
            // an exam is due: walk up to the examiner and win
            String due = Progression.examDue(d);
            if (due != null) {
                ExaminerEntity ex = HubReg.EXAMINER.get().create(L);
                Vec3 at = p.position().add(2, 0, 2);
                ex.moveTo(at.x, at.y, at.z, 0, 0);
                L.addFreshEntity(ex);
                int before = d.gradeIndex;
                h.assertTrue(Exams.start(p, ex, due), "exam " + due + " did not start");
                examTries[before]++;
                for (int i = 0; i < 400 && Exams.inExam(p); i++) {
                    ex.invulnerableTime = 0;
                    ex.hurt(p.damageSources().playerAttack(p), 10 + 4 * before);
                }
                ex.discard();
                h.assertTrue(d.gradeIndex == before + 1, "winning " + due + " should promote from " + before);
            }
            if (d.gradeIndex != lastGrade) {
                daysAt[d.gradeIndex] = L.getDayTime() / 24000L - startDay;
                unlocks.append(' ').append(d.gradeIndex).append(':').append(unlocked(L, d)).append(" moves");
                lastGrade = d.gradeIndex;
                continue;
            }
            // the board: take today's next open exorcise mission; if none is left, sleep to the next night
            Missions.refresh(p);
            HubData hd = p.getData(HubReg.HUB);
            if (hd.activeMission() == null) {
                int pick = -1;
                for (int i = 0; i < hd.offers.size(); i++)
                    if ((hd.doneMask & (1 << i)) == 0 && "exorcise".equals(hd.offers.get(i).type())) { pick = i; break; }
                if (pick < 0 || !Missions.take(p, pick)) {
                    L.setDayTime((L.getDayTime() / 24000L + 1) * 24000L + 18000);
                    continue;
                }
            }
            Mission m = hd.activeMission();
            BlockPos c = L.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.center());
            L.getChunk(c);
            int ne = NegativeEnergy.value(L, c);
            Optional<CurseDef> there = CurseSpawner.choose(defs, ne, 0, s -> true, L.random, false);
            int want = CurseGrades.tier(m.grade());
            h.assertTrue(there.isPresent() && CurseGrades.tier(there.get().grade()) == want,
                    "mission area for a grade-" + m.grade() + " curse has Negative Energy " + ne + " at night and would spawn "
                            + there.map(CurseDef::id).orElse("nothing"));
            // the spawner may pick any curse of that tier; the mission counts the exact grade index
            CurseDef def = there.get();
            if (def.grade() != m.grade()) def = defs.stream().filter(x -> x.grade() == m.grade()).findFirst().orElse(def);
            for (CurseEntity e : CurseSpawner.spawnGroup(L, def, c)) {
                fight(p, e);
                kills[d.gradeIndex]++;
            }
            if (hd.progress >= m.count()) {
                h.assertTrue(Missions.turnIn(p), "a finished mission should turn in");
                missions[d.gradeIndex]++;
            }
        }
        long days = L.getDayTime() / 24000L - startDay;
        StringBuilder t = new StringBuilder("PROGRESSION climb: days " + days + ";");
        for (int g = 0; g < 5; g++)
            t.append(" grade ").append(g).append(" -> curses ").append(kills[g]).append(", missions ").append(missions[g])
                    .append(", exams ").append(examTries[g]).append(", reached on day ").append(daysAt[g + 1]).append(';');
        t.append(" unlocked by grade:").append(unlocks);
        JjkCraft.LOG.info(t.toString());
        h.assertTrue(d.gradeIndex == 5, "the climb should reach Special grade through play, stopped at " + d.gradeIndex + " (" + t + ")");
        h.assertTrue(unlocked(L, d) == totalMoves(L, d), "at Special every move of the technique and every counter is unlocked");
        h.succeed();
    }

    /** Hits the curse as the player until it dies (a few tries for curses that dodge or sink between blows). */
    private static void fight(ServerPlayer p, CurseEntity c) {
        for (int i = 0; i < 300 && c.isAlive(); i++) {
            c.invulnerableTime = 0;
            c.hurt(p.damageSources().playerAttack(p), 40);
            if (i % 20 == 19) c.tick();   // lets timed defences (sinking, shells) run out
        }
        if (c.isAlive()) c.discard();
    }

    private static int unlocked(ServerLevel L, SorcererData d) {
        int n = 0;
        for (MoveDef m : JjkRegistries.moves(L.registryAccess()))
            if (owned(m, d) && m.unlock().fingers() == 0 && m.unlock().grade() <= d.gradeIndex) n++;
        return n;
    }

    private static int totalMoves(ServerLevel L, SorcererData d) {
        int n = 0;
        for (MoveDef m : JjkRegistries.moves(L.registryAccess())) if (owned(m, d) && m.unlock().fingers() == 0) n++;
        return n;
    }

    private static boolean owned(MoveDef m, SorcererData d) {
        return "any".equals(m.technique()) || (d.technique != null && m.technique().equals(d.technique.getPath()));
    }

}
