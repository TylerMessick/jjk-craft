package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.domain.Clash;
import com.tylermessick.jjkcraft.domain.DomainInstance;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * M3 acceptance (Build spec section 11): two domains cast within reach of each other and 120t of each other clash;
 * pressing every beat on both sides, the higher refinement wins and builds with the loser inside; equal refinement
 * ends in a tie at the timeout and both domains collapse with burnout. Presses go through Clash.press at the beat
 * tick, the same path a C2S_ClashPress takes.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClashTests {
    private ClashTests() {}

    /** Both sides press dead on every beat until the clash is over; then {@code after} runs. */
    private static void pressEveryBeat(GameTestHelper h, Clash c, Runnable after) {
        boolean[] ran = {false};
        h.onEachTick(() -> {
            if (ran[0]) return;
            long now = h.getLevel().getGameTime();
            long t = now - c.start;
            if (!c.done() && t > 0 && t % Clash.BEAT_T == 0) {
                c.press(true, now);
                if (!c.done()) c.press(false, now);
            }
            if (c.done()) {
                ran[0] = true;
                after.run();
            }
        });
    }

    @GameTest(template = "empty", batch = "clash_refinement", timeoutTicks = 260)
    public static void higherRefinementWinsEqualPresses(GameTestHelper h) {
        // A: Unlimited Void at Grade 1 (12 + 4 = 16); B: Chimera Shadow Garden at Special (7 + 6 = 13)
        ServerPlayer a = DomainTests.caster(h, "limitless", 4, new Vec3(1.5, 1, 1.5));
        ServerPlayer b = DomainTests.caster(h, "ten_shadows", 5, new Vec3(3.5, 1, 3.5));
        DomainInstance da = DomainManager.cast(a, DomainTests.def(h, "unlimited_void"), 4, 0, 0f);
        h.runAfterDelay(3, DomainTests.once(() -> {
            DomainInstance db = DomainManager.cast(b, DomainTests.def(h, "chimera_shadow_garden"), 5, 0, 0f);
            Clash c = Clash.of(db);
            h.assertTrue(c != null && Clash.of(da) == c, "casting within reach 3t apart starts a clash: da " + da + " db " + db
                    + " clash(da) " + (Clash.of(da) == null ? "-" : Clash.of(da).a + "/" + Clash.of(da).b) + " clash(db) " + (c == null ? "-" : c.a + "/" + c.b));
            h.assertTrue(da.phase() == S2CDomainState.CLASH && db.phase() == S2CDomainState.CLASH, "both are in CLASH");
            h.assertTrue(c.a == da && c.b == db, "the first domain is side A");
            h.assertTrue(da.refinement() == 16 && db.refinement() == 13, "refinements 16 and 13, got " + da.refinement() + " and " + db.refinement());
            pressEveryBeat(h, c, () -> {
                h.assertTrue(c.winner() == 0, "equal presses: the higher refinement (A) wins, winner " + c.winner() + " bar " + c.bar());
                h.assertTrue(c.bar() > 0, "the bar leans to A: " + c.bar());
                h.assertTrue(db.phase() == S2CDomainState.NONE, "the loser's domain is cancelled, is " + DomainInstance.phaseName(db.phase()));
                long now = h.getLevel().getGameTime();
                h.assertTrue(b.getData(ModAttachments.SORCERER).burnedOut(now), "the loser burns out");
                h.assertTrue(!a.getData(ModAttachments.SORCERER).burnedOut(now), "the winner does not burn out yet");
                h.assertTrue(a.getData(ModAttachments.SORCERER).clashWins == 1, "the win counts toward mastery");
                h.assertTrue(da.phase() == S2CDomainState.BUILDING, "the winner proceeds to BUILDING, is " + DomainInstance.phaseName(da.phase()));
                h.assertTrue(da.occupants().contains(b), "the loser is inside the winner's domain: " + da.occupants());
                DomainManager.finish(da);
                h.assertTrue(b.position().distanceTo(h.absoluteVec(new Vec3(3.5, 1, 3.5))) < 0.01, "the loser is returned after");
                h.succeed();
            });
        }));
    }

    @GameTest(template = "empty", batch = "clash_tie", timeoutTicks = 260)
    public static void timeoutTieCollapsesBoth(GameTestHelper h) {
        ServerPlayer a = DomainTests.caster(h, "limitless", 4, new Vec3(1.5, 1, 1.5));
        ServerPlayer b = DomainTests.caster(h, "limitless", 4, new Vec3(3.5, 1, 3.5));
        DomainInstance da = DomainManager.cast(a, DomainTests.def(h, "unlimited_void"), 4, 0, 0f);
        h.runAfterDelay(5, DomainTests.once(() -> {
            DomainInstance db = DomainManager.cast(b, DomainTests.def(h, "unlimited_void"), 4, 0, 0f);
            Clash c = Clash.of(db);
            h.assertTrue(c != null, "a clash starts: da " + da + " db " + db + " clash(da) " + (Clash.of(da) == null ? "-" : Clash.of(da).a + "/" + Clash.of(da).b));
            long start = c.start;
            pressEveryBeat(h, c, () -> {
                long now = h.getLevel().getGameTime();
                h.assertTrue(c.winner() == 2, "equal refinement and presses tie, winner " + c.winner() + " bar " + c.bar());
                h.assertTrue(Math.abs(c.bar()) < Clash.TIE_BAND, "the bar ends near the middle: " + c.bar());
                h.assertTrue(now - start >= (long) Clash.BEATS * Clash.BEAT_T, "a tie is decided at the timeout, after " + (now - start) + "t");
                h.assertTrue(da.phase() == S2CDomainState.NONE && db.phase() == S2CDomainState.NONE, "both domains collapse: "
                        + DomainInstance.phaseName(da.phase()) + ", " + DomainInstance.phaseName(db.phase()));
                h.assertTrue(a.getData(ModAttachments.SORCERER).burnedOut(now) && b.getData(ModAttachments.SORCERER).burnedOut(now), "both burn out");
                h.assertTrue(da.cell() == null && db.cell() == null, "neither keeps a cell");
                h.succeed();
            });
        }));
    }
}
