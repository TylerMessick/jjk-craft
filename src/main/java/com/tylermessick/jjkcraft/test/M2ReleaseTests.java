package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicData;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.tenshadows.Shikigami;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Owned;
import com.tylermessick.jjkcraft.move.limitless.InfinitySystem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * M2 release gate (Build spec section 11), shared checks over the technique moves:
 * every M2 cinematic plays SHORT within the PvP cap with its impact inside the cut, and FULL against mobs;
 * what a technique leaves in the world goes when the caster dies or logs out (both run CastPipeline.cleanup(p, false)).
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class M2ReleaseTests {
    private M2ReleaseTests() {}

    private static final Vec3 LOOK = new Vec3(0, 0, 1);
    private static final List<String> M2_CINEMATICS = List.of("hollow_purple", "resonance");

    @GameTest(template = "empty")
    public static void cinematicsShortInPvp(GameTestHelper h) {
        for (String id : M2_CINEMATICS) {
            CinematicData data = CinematicData.get(id).orElse(null);
            h.assertTrue(data != null, "cinematic " + id + " missing");
            h.assertTrue(data.shortEnd() > data.shortStart(), id + " needs a SHORT range");
            h.assertTrue(data.impact() >= data.shortStart() && data.impact() <= data.shortEnd(),
                    id + ": the impact mark (" + data.impact() + " s) must lie inside the SHORT cut");
            h.assertTrue(data.ticks(true) <= CinematicLock.PVP_MAX_T, id + ": SHORT must fit the PvP cap of "
                    + CinematicLock.PVP_MAX_T + "t, is " + data.ticks(true) + "t");
            // a player participant forces SHORT; the impact still lands inside it
            Player caster = h.makeMockPlayer(GameType.SURVIVAL);
            Player victim = h.makeMockPlayer(GameType.SURVIVAL);
            CinematicLock.Active a = CinematicLock.begin(id, caster, List.<Entity>of(victim), () -> {});
            h.assertTrue(a != null && a.mode == CinematicLock.Mode.SHORT, id + " against a player must play SHORT");
            h.assertTrue(a.endAt <= CinematicLock.PVP_MAX_T, id + " in PvP capped at 50t, got " + a.endAt);
            h.assertTrue(a.impactAt == data.impactTick(true) && a.impactAt <= a.endAt,
                    id + ": PvP impact at " + a.impactAt + "t, expected " + data.impactTick(true) + "t inside " + a.endAt + "t");
            // against a mob it plays FULL
            Player solo = h.makeMockPlayer(GameType.SURVIVAL);
            var mob = h.spawn(EntityType.HUSK, new BlockPos(2, 1, 2));
            CinematicLock.Active b = CinematicLock.begin(id, solo, List.<Entity>of(mob), () -> {});
            h.assertTrue(b != null && b.mode == CinematicLock.Mode.FULL, id + " against a mob plays FULL");
            h.assertTrue(b.endAt == data.ticks(false), id + " FULL runs its whole length");
            mob.discard();
        }
        h.succeed();
    }

    /**
     * Death, logout or a technique change while a move's cinematic is still before its impact mark: the lock plays
     * out, but the move itself must never start (no Hollow Purple fired by a caster who is gone).
     */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void cleanupBeforeImpactCancelsMove(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 5);
        Reject r = CastPipeline.press(p, "b", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Hollow Purple should cast, got " + r);
        h.assertTrue(CinematicLock.isActive(p), "Hollow Purple plays its cinematic");
        // same tick (a test fake player is not in the player list, so its pipeline state would not survive a tick)
        CastPipeline.cleanup(p, false);
        int impact = CinematicData.get("hollow_purple").map(d -> d.impactTick(false)).orElse(34);
        h.runAfterDelay(impact + 8, () -> {
            h.assertTrue(Owned.entities(p.getUUID(), Entity.class).isEmpty(),
                    "the move started after its caster was cleaned up: " + Owned.entities(p.getUUID(), Entity.class).size() + " owned");
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void limitlessCleansUpOnDeath(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 5);
        h.assertTrue(CastPipeline.press(p, "z", false, LOOK, -1) == Reject.NONE, "Infinity should switch on");
        h.assertTrue(InfinitySystem.active(p), "Infinity must be on");
        Reject r = CastPipeline.press(p, "v", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Maximum Blue should cast beside Infinity, got " + r);
        h.runAfterDelay(16, () -> {
            CastPipeline.cleanup(p, false); // what death and logout run
            h.assertFalse(InfinitySystem.active(p), "Infinity must switch off on death and logout");
            h.assertTrue(CastPipeline.phase(p) == null, "no cast may stay running");
            h.assertTrue(Owned.entities(p.getUUID(), SpellFx.class).isEmpty(), "no Limitless shape may stay");
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void shikigamiGoOnDeath(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "ten_shadows", 5);
        Reject r = CastPipeline.press(p, "z", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Divine Dogs should cast, got " + r);
        h.runAfterDelay(12, () -> {
            List<Shikigami> out = Owned.entities(p.getUUID(), Shikigami.class);
            h.assertTrue(!out.isEmpty(), "the dogs should be out");
            CastPipeline.cleanup(p, false);
            for (Shikigami s : out) h.assertTrue(s.isRemoved(), "a shikigami must go when its summoner dies or logs out");
            h.assertTrue(Owned.entities(p.getUUID(), Entity.class).isEmpty(), "nothing of Ten Shadows may stay owned");
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void nailsGoOnDeath(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "straw_doll", 5);
        Reject r = CastPipeline.press(p, "z", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Nail Volley should cast, got " + r);
        h.runAfterDelay(6, () -> {
            List<SpellFx> fx = Owned.entities(p.getUUID(), SpellFx.class);
            h.assertTrue(!fx.isEmpty(), "the hammer prop and nails should be out");
            CastPipeline.cleanup(p, false);
            for (SpellFx f : fx) h.assertTrue(f.isRemoved(), "nails and props must go when the caster dies or logs out");
            h.assertTrue(CastPipeline.phase(p) == null, "no cast may stay running");
            CastTests.done(h, p);
        });
    }
}
