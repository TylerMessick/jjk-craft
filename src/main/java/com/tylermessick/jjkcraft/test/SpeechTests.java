package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.speech.Speech;
import com.tylermessick.jjkcraft.move.techb.TechB;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M5-b Cursed Speech: Throat Strain overflow (Design tab: at 100 the caster coughs blood, takes 6 HP, loses speech 30 s). */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpeechTests {
    private SpeechTests() {}

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void strainOverflowSilences(GameTestHelper h) {
        ServerPlayer p = CastTests.live(CastTests.sorcerer(h, "cursed_speech", 5));
        SorcererData d = p.getData(ModAttachments.SORCERER);
        Vec3 look = new Vec3(0, 0, 1);
        // a command within the limit lands and adds its strain
        Reject ok = CastPipeline.press(p, "z", false, look, -1);
        h.assertTrue(ok == Reject.NONE, "Don't Move with no strain should cast, got " + ok);
        h.runAtTickTime(20, () -> {
            h.assertTrue(d.throatStrain == 15, "Don't Move adds 15 strain, strain is " + d.throatStrain);
            CastPipeline.reset(p);
            d.cooldowns.clear();
            d.throatStrain = 90;
            float hp = p.getHealth(), ce = d.ce;
            Reject over = CastPipeline.press(p, "z", false, look, -1);
            h.assertTrue(over == Reject.SILENCED, "90 + 15 strain must overflow and refuse the command, got " + over);
            h.assertTrue(TechB.data(p).silenced(p.level().getGameTime()), "an overflow silences the caster");
            h.assertTrue(Math.abs(p.getHealth() - (hp - Speech.OVERFLOW_HP)) < 0.01f, "an overflow costs 6 HP: " + hp + " -> " + p.getHealth());
            h.assertTrue(d.ce == ce, "the broken command spends no CE");
            d.throatStrain = 0;
            Reject quiet = CastPipeline.press(p, "x", false, look, -1);
            h.assertTrue(quiet == Reject.SILENCED, "while silenced every command is refused, got " + quiet);
            CastTests.done(h, p);
        });
    }
}
