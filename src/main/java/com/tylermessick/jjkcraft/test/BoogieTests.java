package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.boogie.Boogie;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M5-b Boogie Woogie: a swap is instant and each body keeps its own momentum; the clap swaps the crosshair target. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BoogieTests {
    private BoogieTests() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void swapPreservesVelocity(GameTestHelper h) {
        ServerPlayer p = CastTests.live(CastTests.sorcerer(h, "boogie_woogie", 5));
        Pig pig = h.spawn(EntityType.PIG, new Vec3(2.5, 1, 4.5));
        pig.setNoAi(true);
        Vec3 pp = p.position(), gp = pig.position();
        Vec3 vp = new Vec3(0.05, 0.2, -0.1), vg = new Vec3(0.3, 0, 0.15);
        p.setDeltaMovement(vp);
        pig.setDeltaMovement(vg);
        Boogie.swap(p, pig);
        h.assertTrue(p.position().distanceTo(gp) < 1e-3 && pig.position().distanceTo(pp) < 1e-3, "positions are exchanged");
        h.assertTrue(p.getDeltaMovement().distanceTo(vp) < 1e-6, "the caster keeps its velocity, got " + p.getDeltaMovement());
        h.assertTrue(pig.getDeltaMovement().distanceTo(vg) < 1e-6, "the target keeps its velocity, got " + pig.getDeltaMovement());
        // now through the cast: Swap Self takes whatever is under the crosshair
        Boogie.swap(p, pig);
        pig.setDeltaMovement(Vec3.ZERO);
        p.setYRot(0);
        p.setXRot(30);
        Vec3 before = pig.position();
        Reject r = CastPipeline.press(p, "z", false, p.getLookAngle(), -1);
        h.assertTrue(r == Reject.NONE, "Swap Self with the pig in sight should cast, got " + r);
        h.runAtTickTime(15, () -> {
            h.assertTrue(p.position().distanceTo(before) < 0.6, "the caster stands where the pig stood: " + p.position() + " vs " + before);
            CastTests.done(h, p);
        });
    }
}
