package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.data.CurseDef;
import com.tylermessick.jjkcraft.entity.SpellFx;
import com.tylermessick.jjkcraft.entity.curse.CurseBehaviors;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.entity.curse.CurseEntity;
import com.tylermessick.jjkcraft.entity.curse.high.HighClips;
import com.tylermessick.jjkcraft.entity.curse.high.HighCurse;
import com.tylermessick.jjkcraft.entity.curse.high.HighCurses;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Grade 2, Grade 1 and Special curses: every one has data, a behaviour and a contact frame for every attack clip, its
 * hp inside its grade's band; a Special turns at half health into phase two with its aura.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CursesHighTests {
    private CursesHighTests() {}

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void everyHighCurseIsComplete(GameTestHelper h) {
        var reg = h.getLevel().registryAccess().registryOrThrow(com.tylermessick.jjkcraft.data.JjkRegistries.CURSE);
        h.assertTrue(HighCurses.ALL.size() == 17, "17 high-grade curses, got " + HighCurses.ALL.size());
        for (String id : HighCurses.ALL.keySet()) {
            h.assertTrue(CurseEntities.TYPES.containsKey(id), id + " has no entity type");
            CurseDef d = reg.get(JjkCraft.id(id));
            h.assertTrue(d != null, id + " has no curse data");
            h.assertTrue(CurseBehaviors.get(d.ai()) instanceof HighCurse, id + " ai " + d.ai() + " is not registered");
            float lo = d.grade() == 2 ? 50 : d.grade() == 4 ? 120 : 250, hi = d.grade() == 2 ? 80 : d.grade() == 4 ? 180 : 400;
            h.assertTrue(d.hp() >= lo && d.hp() <= hi, id + " hp " + d.hp() + " outside its grade band " + lo + "-" + hi);
            for (CurseDef.Attack a : d.attacks()) {
                h.assertTrue(HighClips.CONTACT.containsKey(id + "/" + a.anim()), id + " attack " + a.id() + ": clip " + a.anim() + " has no contact frame");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void specialTurnsAtHalfHealth(GameTestHelper h) {
        CurseEntity c = h.spawn(CurseEntities.type("veil_keeper"), new BlockPos(1, 2, 1));
        c.setNoAi(true);
        h.runAfterDelay(2, () -> {
            float max = c.getMaxHealth();
            h.assertTrue(max == 360, "veil keeper's data hp applies, got " + max);
            c.hurt(c.damageSources().generic(), max * 0.8f);
            h.assertTrue(Math.abs(c.getHealth() - max * 0.5f) < 0.01f, "the blow that crosses half health stops at half, got " + c.getHealth());
            h.assertTrue(c.state().getInt("phase") == 2, "phase two begins");
            h.runAfterDelay(30, () -> {
                long auras = h.getLevel().getEntitiesOfClass(SpellFx.class, c.getBoundingBox().inflate(4), f -> "ch_aura".equals(f.kind())).size();
                h.assertTrue(auras == 1, "one phase-two aura follows it, found " + auras);
                c.discard();
                h.succeed();
            });
        });
    }
}
