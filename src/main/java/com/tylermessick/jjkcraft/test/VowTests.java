package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.sentencing.ActionLog;
import com.tylermessick.jjkcraft.vow.VowSystem;
import com.tylermessick.jjkcraft.vow.Vows;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Binding vows (Build spec section 5): a broken vow locks every technique move for 24000 ticks. The time vow breaks
 * on a technique cast by day; its bonus is x1.30 at night; dropping a vow within a day is breaking it; vows open at
 * Grade 2. The clock is the test's own (Vows.DAY_TIME), never the shared level's.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VowTests {
    private VowTests() {}

    private static final Vec3 LOOK = new Vec3(0, 0, 1);

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void breakLocksTechniques(GameTestHelper h) {
        long[] clock = {14000};   // night (20:00)
        var prevClock = Vows.DAY_TIME;
        Vows.DAY_TIME = pl -> clock[0];
        try {
            ServerPlayer low = CastTests.sorcerer(h, "limitless", 1);
            h.assertTrue(VowSystem.bind(low, "time_vow", "") == VowSystem.Result.LOW_GRADE, "vows open at Grade 2");
            CastPipeline.reset(low);
            com.tylermessick.jjkcraft.core.TechniqueHolders.get(low.server).release(low.getUUID());

            ServerPlayer p = CastTests.sorcerer(h, "deadly_sentencing", 2);
            SorcererData d = p.getData(ModAttachments.SORCERER);
            h.assertTrue(VowSystem.bind(p, "time_vow", "") == VowSystem.Result.OK, "a Grade 2 sorcerer binds the time vow");
            h.assertTrue(Vows.has(p, "time_vow"), "the vow is on the player's data");
            var strike = Moves.get(p.registryAccess(), "gavel_strike").orElseThrow();
            h.assertTrue(Math.abs(Vows.mult(p, strike, null) - 1.30f) < 1e-4, "time vow: Output x1.30 at night, got " + Vows.mult(p, strike, null));
            // by night the technique works
            h.assertTrue(CastPipeline.press(p, "z", false, LOOK, -1) == Reject.NONE, "a technique by night keeps the vow");
            CastPipeline.reset(p);
            d.cooldowns.clear();
            // by day: the cast breaks the vow; every technique move is locked for a day
            clock[0] = 3000;
            long now = p.level().getGameTime();
            Reject r = CastPipeline.press(p, "z", false, LOOK, -1);
            h.assertTrue(r == Reject.LOCKED, "a technique by day breaks the time vow and is refused, got " + r);
            h.assertFalse(Vows.has(p, "time_vow"), "a broken vow is gone");
            h.assertTrue(d.vowLockUntil == now + Vows.LOCK_T, "the lock runs 24000 ticks, until " + d.vowLockUntil + " (now " + now + ")");
            h.assertTrue(ActionLog.recent(p).stream().anyMatch(e -> e.kind() == ActionLog.Kind.VOW_BROKEN), "the break goes on the record");
            // every technique move, by night too
            clock[0] = 15000;
            for (String slot : new String[]{"z", "x", "c"}) {
                Reject lr = CastPipeline.press(p, slot, false, LOOK, -1);
                h.assertTrue(lr == Reject.LOCKED, "slot " + slot + " must be locked after a broken vow, got " + lr);
            }
            h.assertTrue(VowSystem.bind(p, "life_vow", "") == VowSystem.Result.LOCKED, "no new vow while a broken one weighs");
            // the lock runs out: techniques work again
            d.vowLockUntil = now - 1;
            h.assertTrue(CastPipeline.press(p, "z", false, LOOK, -1) == Reject.NONE, "the moves work again once the lock is over");
            CastPipeline.reset(p);
            // releasing a vow within a day of binding it is breaking it
            h.assertTrue(VowSystem.bind(p, "life_vow", "") == VowSystem.Result.OK, "the life vow binds");
            h.assertTrue(VowSystem.drop(p, "life_vow") == VowSystem.Result.OK, "the life vow drops");
            h.assertTrue(d.vowLockUntil > p.level().getGameTime(), "dropped within a day: broken, techniques locked");
            d.vowLockUntil = 0;
            CastTests.done(h, p);
        } finally {
            Vows.DAY_TIME = prevClock;
        }
    }

    /** The life vow: Output x1.50 at 8 HP or less, x0.80 at full health. */
    @GameTest(template = "empty", timeoutTicks = 40)
    public static void lifeVowScalesOutput(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "deadly_sentencing", 3);
        h.assertTrue(VowSystem.bind(p, "life_vow", "") == VowSystem.Result.OK, "the life vow binds");
        p.setHealth(p.getMaxHealth());
        h.assertTrue(Math.abs(Vows.mult(p, null, null) - 0.8f) < 1e-4, "at full health x0.80");
        p.setHealth(6f);
        h.assertTrue(Math.abs(Vows.mult(p, null, null) - 1.5f) < 1e-4, "at 8 HP or less x1.50");
        p.getData(ModAttachments.SORCERER).vows.clear();
        CastTests.done(h, p);
    }
}
