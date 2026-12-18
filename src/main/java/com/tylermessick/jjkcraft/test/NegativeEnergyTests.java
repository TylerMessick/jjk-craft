package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.CeMath;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.world.CurseExorcisedEvent;
import com.tylermessick.jjkcraft.world.NegativeEnergy;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * M4 acceptance for the Negative Energy map (Design tab): villagers raise a chunk's value (+1 each) and so do deaths
 * (+10), and exorcising a curse lowers it, pays the killer Sorcerer XP by grade and posts a CurseExorcisedEvent.
 * Every comparison is made within one tick, so night, other tests and the lazy recount cannot shift it.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NegativeEnergyTests {
    private NegativeEnergyTests() {}

    static final AtomicReference<CurseExorcisedEvent> LAST = new AtomicReference<>();
    private static boolean listening;

    static void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener(CurseExorcisedEvent.class, LAST::set);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void villagersRaiseValue(GameTestHelper h) {
        ServerLevel l = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2), pos = h.absolutePos(rel);
        NegativeEnergy.clear(l, pos);
        NegativeEnergy.recount(l, pos);
        NegativeEnergy.Breakdown b0 = NegativeEnergy.breakdown(l, pos);
        List<Villager> vs = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Villager v = h.spawn(EntityType.VILLAGER, rel);
            v.setNoAi(true);
            vs.add(v);
        }
        NegativeEnergy.recount(l, pos);
        NegativeEnergy.Breakdown b1 = NegativeEnergy.breakdown(l, pos);
        h.assertTrue(b1.villagers() - b0.villagers() == 5, "5 villagers add 5, got " + b0.villagers() + " -> " + b1.villagers());
        h.assertTrue(b1.value() == Math.min(NegativeEnergy.MAX, b0.value() + 5), "value " + b0.value() + " -> " + b1.value() + " for 5 villagers");
        // a villager dying here adds 10 (and one villager fewer once recounted)
        vs.get(0).kill();
        NegativeEnergy.recount(l, pos);
        NegativeEnergy.Breakdown b2 = NegativeEnergy.breakdown(l, pos);
        h.assertTrue(b2.deaths() - b1.deaths() == NegativeEnergy.PER_DEATH, "a villager death adds 10, got " + b1.deaths() + " -> " + b2.deaths());
        h.assertTrue(b2.value() == Math.min(NegativeEnergy.MAX, b1.value() + NegativeEnergy.PER_DEATH - 1),
                "value " + b1.value() + " -> " + b2.value() + " for a death and one villager fewer");
        vs.forEach(v -> v.discard());
        NegativeEnergy.clear(l, pos);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void exorcismLowersValue(GameTestHelper h) {
        listen();
        ServerLevel l = h.getLevel();
        BlockPos rel = new BlockPos(2, 2, 2), pos = h.absolutePos(rel);
        NegativeEnergy.clear(l, pos);
        for (int i = 0; i < 4; i++) NegativeEnergy.addDeath(l, pos);
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 0);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.xp = 0;
        CurseEntity c = h.spawn(CurseEntities.type("fly_head"), rel);
        c.setNoAi(true);
        int grade = c.grade();
        int v0 = NegativeEnergy.value(l, pos);
        h.assertTrue(v0 >= 4 * NegativeEnergy.PER_DEATH, "4 deaths put the chunk at 40 or more, got " + v0);
        LAST.set(null);
        c.hurt(p.damageSources().playerAttack(p), 10000f);
        h.assertTrue(c.isDeadOrDying(), "the curse dies");
        int v1 = NegativeEnergy.value(l, pos);
        int relief = Math.round(NegativeEnergy.reliefFor(grade));
        h.assertTrue(v1 == v0 - relief, "exorcising a grade " + grade + " curse takes " + relief + " off: " + v0 + " -> " + v1);
        h.assertTrue(d.xp == CeMath.xpForCurseKill(grade), "the killer gets " + CeMath.xpForCurseKill(grade) + " XP, got " + d.xp);
        CurseExorcisedEvent ev = LAST.get();
        h.assertTrue(ev != null && ev.player() == p && ev.grade() == grade && ev.curseId().equals("fly_head") && ev.pos().equals(c.blockPosition()),
                "a CurseExorcisedEvent names the curse, its grade, the killer and the place");
        // a pinned chunk drops by the same relief
        NegativeEnergy.pin(l, pos, 50);
        CurseEntity c2 = h.spawn(CurseEntities.type("fly_head"), rel);
        c2.setNoAi(true);
        c2.hurt(p.damageSources().playerAttack(p), 10000f);
        int v2 = NegativeEnergy.value(l, pos);
        h.assertTrue(v2 == 50 - Math.round(NegativeEnergy.reliefFor(c2.grade())), "a pinned 50 drops by the relief, got " + v2);
        NegativeEnergy.clear(l, pos);
        CounterTests.finish(h, p);
    }
}
