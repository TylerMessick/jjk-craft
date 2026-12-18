package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.CurseGrades;
import com.tylermessick.jjkcraft.entity.curse.low.CurseLowSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * M4 Grade 4 / Grade 3 curses (m4-curses-low): every one has data in its grade's health band with its own behaviour and
 * sounds registered; Jar Head's jar breaks at half health (armour gone); Roppongi Lump tears into two smaller lumps.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CursesLowTests {
    private CursesLowTests() {}

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void dataAndBehaviours(GameTestHelper h) {
        var reg = h.getLevel().registryAccess().registryOrThrow(JjkRegistries.CURSE);
        for (String id : CurseLowSounds.CURSES) {
            CurseDef d = reg.get(JjkCraft.id(id));
            h.assertTrue(d != null, id + " has curse data");
            int tier = CurseGrades.tier(d.grade());
            h.assertTrue(tier <= 1, id + " is Grade 4 or 3");
            h.assertTrue(tier == 0 ? d.hp() >= 6 && d.hp() <= 14 : d.hp() >= 24 && d.hp() <= 40, id + " hp " + d.hp() + " in its grade's band");
            h.assertTrue(CurseBehaviors.has(d.ai()), id + " behaviour " + d.ai() + " registered");
            h.assertTrue(!d.attacks().isEmpty(), id + " has attacks");
            h.assertTrue(CurseEntities.TYPES.containsKey(id), id + " has an entity type");
            for (String l : new String[]{"ambient", "attack", "hurt", "death"})
                h.assertTrue(BuiltInRegistries.SOUND_EVENT.containsKey(JjkCraft.id("curse." + id + "." + l)), id + " sound " + l);
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void jarHeadShatters(GameTestHelper h) {
        CurseEntity c = h.spawn(CurseEntities.type("jar_head"), new BlockPos(2, 2, 2));
        c.setNoAi(true);
        h.runAfterDelay(3, () -> {
            h.assertTrue(c.getAttributeValue(Attributes.ARMOR) > 0, "the jar is armour at first");
            c.hurt(h.getLevel().damageSources().generic(), c.getMaxHealth() * 0.6f);
            h.assertTrue(c.state().getBoolean("broken"), "the jar breaks at half health");
            h.assertTrue(c.getAttributeValue(Attributes.ARMOR) == 0, "no armour once broken");
            c.discard();
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void lumpSplits(GameTestHelper h) {
        CurseEntity c = h.spawn(CurseEntities.type("roppongi_lump"), new BlockPos(2, 2, 2));
        c.setNoAi(true);
        h.runAfterDelay(3, () -> c.hurt(h.getLevel().damageSources().generic(), c.getMaxHealth() * 0.55f));
        h.runAfterDelay(30, () -> {
            AABB box = new AABB(h.absolutePos(new BlockPos(2, 2, 2))).inflate(6);
            var lumps = h.getLevel().getEntitiesOfClass(CurseEntity.class, box, x -> "roppongi_lump".equals(x.curseId()) && x.isAlive());
            h.assertTrue(lumps.size() == 2, "two lumps after the split, found " + lumps.size());
            for (CurseEntity l : lumps) {
                h.assertTrue(l.getScale() < 0.8f, "each half is smaller");
                h.assertTrue(l.getHealth() <= l.getMaxHealth() && l.getMaxHealth() <= 15, "each half has at most half the health");
                l.discard();
            }
            h.succeed();
        });
    }
}
