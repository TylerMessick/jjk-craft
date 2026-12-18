package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.BlackFlash;
import com.tylermessick.jjkcraft.combat.BlackFlash.Result;
import com.tylermessick.jjkcraft.combat.BlackFlash.Window;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M1 acceptance: the Black Flash window is 2t at Grade 4, judged on the server with ping compensation. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BlackFlashTests {
    private BlackFlashTests() {}

    private static int g4Window(GameTestHelper h) {
        SorcererData d = h.makeMockPlayer(GameType.SURVIVAL).getData(ModAttachments.SORCERER);
        d.origin = Origin.SORCERER;
        d.gradeIndex = 0;
        d.zoneUntil = 0;
        return BlackFlash.window(d, 1000);
    }

    @GameTest(template = "empty")
    public static void hitsInsideWindow(GameTestHelper h) {
        int win = g4Window(h);
        h.assertTrue(win == 2, "Grade 4 window should be 2t, got " + win);
        Window w = new Window(1, 1000, win, 6f);
        h.assertTrue(BlackFlash.judge(w, 1001, 1001) == Result.HIT, "T+1 must land");
        h.assertTrue(BlackFlash.judge(w, 1002, 1002) == Result.HIT, "T+2 must land");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void missesOutsideWindow(GameTestHelper h) {
        Window w = new Window(1, 1000, g4Window(h), 6f);
        h.assertTrue(BlackFlash.judge(w, 1003, 1003) == Result.LATE, "T+3 is late");
        h.assertTrue(BlackFlash.judge(w, 1000, 1000) == Result.IGNORED, "the contact's own input is not a follow-up");
        h.assertTrue(BlackFlash.judge(null, 1001, 1001) == Result.NONE, "no window, no Black Flash");
        // Special grade and The Zone widen it
        SorcererData d = h.makeMockPlayer(GameType.SURVIVAL).getData(ModAttachments.SORCERER);
        d.origin = Origin.SORCERER;
        d.gradeIndex = 5;
        h.assertTrue(BlackFlash.window(d, 1000) == 4, "Special grade window should be 4t");
        d.zoneUntil = 5000;
        h.assertTrue(BlackFlash.window(d, 1000) == 5, "The Zone adds 1t");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void pingCompensation(GameTestHelper h) {
        Window w = new Window(1, 1000, g4Window(h), 6f);
        // pressed at T+2 on the client, arrived at T+4 (100 ms ping): lands
        h.assertTrue(BlackFlash.judge(w, 1004, 1002) == Result.HIT, "client stamp 2t late must still land");
        h.assertTrue(BlackFlash.effectiveTick(1004, 1002) == 1002, "the earlier of the two ticks is used");
        // a stamp outside the 3t tolerance is not trusted
        h.assertTrue(BlackFlash.judge(w, 1008, 1002) == Result.LATE, "stamps more than 3t off fall back to the server tick");
        h.assertTrue(BlackFlash.effectiveTick(1008, 1002) == 1008, "untrusted stamp ignored");
        h.succeed();
    }
}
