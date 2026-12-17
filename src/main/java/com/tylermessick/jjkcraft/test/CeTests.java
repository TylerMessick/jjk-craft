package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.GameData;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M0 acceptance: CE regen at Grade 4 is 2 CE/s out of combat and halved in combat. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CeTests {
    private CeTests() {}

    private static SorcererData fresh(Player p) {
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.origin = Origin.SORCERER;
        d.gradeIndex = 0;
        d.ce = 0;
        d.zoneUntil = 0;
        return d;
    }

    @GameTest(template = "empty")
    public static void regenOutOfCombat(GameTestHelper h) {
        h.assertTrue(GameData.loaded(), "grades.json not loaded");
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        SorcererData d = fresh(p);
        long start = 100_000;
        d.lastCombatTick = start - 10_000;
        for (int i = 0; i < 200; i++) CeSystem.step(p, d, start + i);
        h.assertTrue(Math.abs(d.ce - 20f) <= 1f, "expected 20 CE after 200t at Grade 4 out of combat, got " + d.ce);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void regenHalvedInCombat(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        SorcererData d = fresh(p);
        long start = 100_000;
        for (int i = 0; i < 200; i++) {
            CeSystem.markCombat(p, start + i); // trading blows every tick
            CeSystem.step(p, d, start + i);
        }
        h.assertTrue(Math.abs(d.ce - 10f) <= 1f, "expected 10 CE after 200t in combat, got " + d.ce);
        // Zone lifts the in-combat halving
        d.ce = 0;
        d.zoneUntil = start + 10_000;
        for (int i = 0; i < 200; i++) {
            CeSystem.markCombat(p, start + i);
            CeSystem.step(p, d, start + i);
        }
        h.assertTrue(Math.abs(d.ce - 20f) <= 1f, "expected 20 CE in combat inside The Zone, got " + d.ce);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void regenCapsAtMaxAndSkipsHeavenlyRestriction(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        SorcererData d = fresh(p);
        d.ce = 99.5f;
        for (int i = 0; i < 100; i++) CeSystem.step(p, d, 100_000 + i);
        h.assertTrue(d.ce == GameData.grade(0).maxCe(), "CE should cap at max, got " + d.ce);
        d.origin = Origin.HEAVENLY_RESTRICTION;
        CeSystem.step(p, d, 100_200);
        h.assertTrue(d.ce == 0f, "Heavenly Restriction holds no CE");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void spendRefusesWhenShort(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        SorcererData d = fresh(p);
        d.ce = 30;
        h.assertFalse(CeSystem.spend(d, 40), "spent more CE than held");
        h.assertTrue(d.ce == 30, "failed spend must not change CE");
        h.assertTrue(CeSystem.spend(d, 25) && Math.abs(d.ce - 5) < 1e-4, "spend 25 of 30 leaves 5");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void dataRoundTripsThroughNbt(GameTestHelper h) {
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        SorcererData d = fresh(p);
        d.technique = JjkCraft.id("ratio");
        d.gradeIndex = 3;
        d.ce = 123.5f;
        d.fingers = 7;
        d.cooldowns.put(JjkCraft.id("collapse"), 999L);
        var tag = d.serializeNBT(h.getLevel().registryAccess());
        SorcererData e = new SorcererData();
        e.deserializeNBT(h.getLevel().registryAccess(), tag);
        h.assertTrue(e.origin == Origin.SORCERER && JjkCraft.id("ratio").equals(e.technique) && e.gradeIndex == 3
                && e.ce == 123.5f && e.fingers == 7 && e.cooldowns.get(JjkCraft.id("collapse")) == 999L, "NBT round trip lost data");
        h.succeed();
    }
}
