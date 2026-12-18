package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.Zone;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M1 acceptance: each Black Flash adds 600t of The Zone, capped at 1800t. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ZoneTests {
    private ZoneTests() {}

    @GameTest(template = "empty")
    public static void stacksTo1800(GameTestHelper h) {
        SorcererData d = new SorcererData();
        long now = 50_000;
        Zone.extend(d, now);
        h.assertTrue(d.zoneUntil - now == 600, "first Black Flash gives 600t, got " + (d.zoneUntil - now));
        Zone.extend(d, now);
        h.assertTrue(d.zoneUntil - now == 1200, "second stacks to 1200t");
        for (int i = 0; i < 5; i++) Zone.extend(d, now);
        h.assertTrue(d.zoneUntil - now == 1800, "capped at 1800t, got " + (d.zoneUntil - now));
        Zone.extend(d, now + 1700);
        h.assertTrue(d.zoneUntil - (now + 1700) == 700, "100t left + 600t = 700t");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void zoneKeepsRegenInCombat(GameTestHelper h) {
        var p = h.makeMockPlayer(GameType.SURVIVAL);
        SorcererData d = new SorcererData();
        d.origin = Origin.SORCERER;
        long now = 50_000;
        Zone.extend(d, now);
        for (int i = 0; i < 100; i++) {
            d.lastCombatTick = now + i;
            CeSystem.step(p, d, now + i);
        }
        h.assertTrue(Math.abs(d.ce - 10f) <= 0.5f, "in The Zone regen is not halved: expected 10, got " + d.ce);
        h.succeed();
    }
}
