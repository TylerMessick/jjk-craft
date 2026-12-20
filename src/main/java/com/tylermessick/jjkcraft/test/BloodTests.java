package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;

/** M5 Blood Manipulation: Piercing Blood pierces exactly three bodies along its line and costs HP with its CE. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BloodTests {
    private BloodTests() {}

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void piercingBloodPiercesThreeAndCostsHp(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "blood_manipulation", 1);
        p.setPos(h.absoluteVec(new Vec3(2.5, 1, 0.5)));
        p.setYRot(0);
        p.setXRot(0);
        CastPipeline.TEST_PLAYERS.put(p.getUUID(), p);
        List<TrainingDummy> line = new ArrayList<>();
        // one block apart: the empty test plot is only a few blocks deep, and past its edge the beam meets the next plot
        for (int i = 0; i < 4; i++) line.add(h.spawn(ModRegistries.TRAINING_DUMMY.get(), new BlockPos(2, 1, 1 + i)));
        float[] hp0 = new float[4];
        float self = p.getHealth();
        h.runAtTickTime(2, () -> {
            // stand on the same floor the dummies landed on, so the palms are at chest height to them
            p.setPos(p.getX(), line.get(0).getY(), p.getZ());
            for (int i = 0; i < 4; i++) hp0[i] = line.get(i).getHealth();
            Reject r = CastPipeline.press(p, "z", false, new Vec3(0, 0, 1), -1);
            h.assertTrue(r == Reject.NONE, "Piercing Blood should start charging, got " + r);
            h.assertTrue(p.getHealth() <= self - 1.99f, "Piercing Blood costs 2 HP with its CE, health " + self + " -> " + p.getHealth());
        });
        // an early release (no cinematic) fires two ticks later
        h.runAtTickTime(12, () -> CastPipeline.release(p, "z"));
        h.runAtTickTime(30, () -> {
            int hit = 0;
            for (int i = 0; i < 3; i++) {
                if (line.get(i).getHealth() < hp0[i]) hit++;
            }
            StringBuilder dbg = new StringBuilder();
            for (int i = 0; i < 4; i++) dbg.append(String.format(" [%d %.1f->%.1f at %s]", i, hp0[i], line.get(i).getHealth(), h.relativeVec(line.get(i).position())));
            dbg.append(" caster ").append(h.relativeVec(p.position())).append(" yRot ").append(p.getYRot()).append(" body ").append(p.yBodyRot);
            h.assertTrue(hit == 3, "the beam must pierce the first three dummies, hit " + hit + dbg);
            h.assertTrue(line.get(3).getHealth() == hp0[3], "the fourth body in line is past the pierce limit and untouched");
            CastPipeline.TEST_PLAYERS.remove(p.getUUID());
            for (TrainingDummy d : line) d.discard();
            CastTests.done(h, p);
        });
    }
}
