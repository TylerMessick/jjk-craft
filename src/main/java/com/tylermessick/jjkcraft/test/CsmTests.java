package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.techb.TechB;
import com.tylermessick.jjkcraft.move.techb.TechBData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M5-b Cursed Spirit Manipulation: only a weakened curse can be absorbed; it leaves the world and fills a roster slot. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CsmTests {
    private CsmTests() {}

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void absorbStoresWeakCurse(GameTestHelper h) {
        ServerPlayer p = CastTests.live(CastTests.sorcerer(h, "cursed_spirit_manipulation", 5));
        CurseEntity c = h.spawn(CurseEntities.type("fly_head"), new Vec3(2.5, 1.2, 4.5));
        c.setNoAi(true);
        Vec3 look = new Vec3(0, 0, 1);
        h.runAtTickTime(3, () -> {
            p.setYRot(0);
            p.setXRot(25);
            Reject strong = CastPipeline.press(p, "z", false, p.getLookAngle(), -1);
            h.assertTrue(strong == Reject.NEEDS, "a curse at full health cannot be absorbed, got " + strong);
            c.setHealth(c.getMaxHealth() * 0.1f);
            Reject ok = CastPipeline.press(p, "z", false, p.getLookAngle(), -1);
            h.assertTrue(ok == Reject.NONE, "a curse under 20% health is absorbed, got " + ok);
        });
        h.runAtTickTime(45, () -> {
            TechBData b = TechB.data(p);
            h.assertTrue(c.isRemoved(), "the absorbed curse leaves the world");
            h.assertTrue(b.roster.size() == 1 && "fly_head".equals(b.roster.get(0).curse), "the roster holds the curse: " + b.roster.size());
            CastTests.done(h, p);
        });
    }
}
