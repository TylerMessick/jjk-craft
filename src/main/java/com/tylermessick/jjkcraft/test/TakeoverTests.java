package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.move.shrine.Takeover;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Takeover (M5): a body under Takeover cannot die; reaching 1 HP hands it back. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TakeoverTests {
    private TakeoverTests() {}

    @GameTest(template = "empty")
    public static void cannotDieDuringTakeover(GameTestHelper h) {
        ServerPlayer p = FingerTests.eater(h, Origin.VESSEL);
        var d = p.getData(ModAttachments.SORCERER);
        d.fingers = 20;
        p.setHealth(p.getMaxHealth());
        // the roll: hit under 6 HP with 15+ fingers starts it (forced roll)
        var roll = Takeover.ROLL;
        Takeover.ROLL = () -> 0.0;
        try {
            p.setHealth(8f);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().magic(), 4f);
            h.assertTrue(Takeover.active(p), "a hit under 6 HP with 20 fingers rolls Takeover (health " + p.getHealth() + ")");
        } finally {
            Takeover.ROLL = roll;
        }
        p.setHealth(10f);
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().magic(), 500f);
        h.assertTrue(p.isAlive() && !p.isDeadOrDying(), "the body survives a 500 HP hit during Takeover");
        h.assertTrue(Math.abs(p.getHealth() - 1f) < 0.01f, "health stops at 1, is " + p.getHealth());
        h.assertTrue(!Takeover.active(p), "reaching 1 HP ends the Takeover");
        // with fewer than 15 fingers no roll can start it (a fresh player: no after-Takeover grace in the way)
        ServerPlayer q = FingerTests.eater(h, Origin.VESSEL);
        q.getData(ModAttachments.SORCERER).fingers = 14;
        Takeover.ROLL = () -> 0.0;
        try {
            q.setHealth(5f);
            q.invulnerableTime = 0;
            q.hurt(q.damageSources().magic(), 1f);
            h.assertTrue(q.getHealth() < 5f, "the 14-finger Vessel was hit");
            h.assertTrue(!Takeover.active(q), "14 fingers never roll Takeover");
        } finally {
            Takeover.ROLL = roll;
        }
        h.succeed();
    }
}
