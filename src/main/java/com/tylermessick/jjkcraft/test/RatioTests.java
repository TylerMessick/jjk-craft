package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.ratio.RatioMarks;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** M5-b Ratio: a blow its marker lands on the 7:3 line is a 2x critical; the same blow off the line is not. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RatioTests {
    private RatioTests() {}

    private static void aim(ServerPlayer p, Vec3 at) {
        Vec3 d = at.subtract(p.getEyePosition());
        p.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        p.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z))));
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void lineHitIsCritical(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "ratio", 0);
        TrainingDummy dummy = h.spawn(ModRegistries.TRAINING_DUMMY.get(), new BlockPos(2, 1, 4));
        RatioMarks.mark(p, dummy, 400, 0.7f, 0.11f, 0.22f, 2f, -1);
        double hgt = dummy.getBbHeight();
        aim(p, dummy.position().add(0, hgt * 0.7, 0));
        float hp0 = dummy.getHealth();
        float onLine = Hit.strike(p, null, dummy, 2f, List.of(Hit.MELEE));
        aim(p, dummy.position().add(0, hgt * 0.15, 0));
        float off = Hit.strike(p, null, dummy, 2f, List.of(Hit.MELEE));
        h.assertTrue(off > 0, "the blow off the line still lands, dealt " + off + " (hp " + hp0 + ")");
        h.assertTrue(Math.abs(onLine - 2 * off) < 0.05f, "on the line the blow is a 2x critical: on " + onLine + ", off " + off);
        CastTests.done(h, p);
    }
}
