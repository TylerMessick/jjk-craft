package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.entity.TrainingDummy;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.strawdoll.Remnants;
import com.tylermessick.jjkcraft.registry.ModRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M2 acceptance: Resonance is refused without a Remnant (nothing spent) and, with one, curses its owner through a wall. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StrawDollTests {
    private StrawDollTests() {}

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void resonanceNeedsRemnant(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "straw_doll", 1);
        p.setPos(h.absoluteVec(new Vec3(2.5, 1, 0.5)));
        SorcererData d = p.getData(ModAttachments.SORCERER);
        MoveDef res = Moves.get(p.registryAccess(), "resonance").orElse(null);
        h.assertTrue(res != null, "move resonance missing from the registry");

        TrainingDummy dummy = h.spawn(ModRegistries.TRAINING_DUMMY.get(), new BlockPos(2, 1, 4));
        // a wall between caster and target: Resonance goes through it
        for (int y = 1; y <= 2; y++) for (int x = 0; x <= 4; x++) h.setBlock(new BlockPos(x, y, 2), Blocks.STONE);
        Vec3 look = new Vec3(0, 0, 1);

        float ce = d.ce;
        Reject none = CastPipeline.press(p, "c", false, look, -1);
        h.assertTrue(none == Reject.NEEDS, "Resonance without a Remnant must be refused with NEEDS, got " + none);
        h.assertTrue(d.ce == ce, "a refused Resonance must not spend CE");
        h.assertTrue(!d.cooldowns.containsKey(Moves.key(res)), "a refused Resonance must not start its cooldown");
        h.assertTrue(CastPipeline.phase(p) == null, "a refused Resonance leaves the caster idle");

        p.getInventory().add(Remnants.make(dummy));
        h.assertTrue(Remnants.slotOf(p, dummy.getUUID()) >= 0, "the Remnant should be in the inventory");
        float hp = dummy.getHealth();
        Reject ok = CastPipeline.press(p, "c", false, look, -1);
        h.assertTrue(ok == Reject.NONE, "Resonance with a Remnant of a target in range should cast, got " + ok);
        h.assertTrue(d.ce < ce, "Resonance spends its CE");
        h.assertTrue(d.cooldowns.containsKey(Moves.key(res)), "Resonance starts its cooldown");
        float expected = res.params().get("damage").getAsFloat() * 1.15f * 0.95f; // grade 3 output 1.15, a little slack
        h.runAtTickTime(40, () -> {
            h.assertTrue(dummy.getHealth() <= hp - expected,
                    "Resonance must land about 16 HP of soul damage through the wall, health went " + hp + " -> " + dummy.getHealth());
            h.assertTrue(Remnants.slotOf(p, dummy.getUUID()) < 0, "Resonance spends the Remnant");
            CastTests.done(h, p);
        });
    }
}
