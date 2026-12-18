package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.domain.CounterSystem;
import com.tylermessick.jjkcraft.domain.Rct;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * M3 acceptance for Reverse Cursed Technique (Build spec section 5): healing at rctHealPerTick for 2 CE per HP,
 * Fatigue +1 per 20 ticks of healing and the 400-tick lock at 60, cleanse, and clearing domain burnout once per burnout.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RctTests {
    private RctTests() {}

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void fatigueLocksAt60(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 3);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        p.setHealth(4f);
        d.rctFatigue = 59;
        h.assertTrue(Rct.hold(p, true) == Reject.NONE, "RCT must start at Semi-1");
        long t0 = h.getTick();
        h.runAtTickTime(t0 + 25, () -> {
            long now = p.level().getGameTime();
            h.assertTrue(d.rctFatigue == 60, "20 more ticks of healing take Fatigue to 60, got " + d.rctFatigue);
            h.assertTrue(d.rctLockUntil > now + 370 && d.rctLockUntil <= now + 400, "at 60 RCT locks for 400 ticks, until " + (d.rctLockUntil - now));
            h.assertFalse(Rct.holding(p), "the lock ends the held RCT");
            h.assertTrue(Rct.hold(p, true) == Reject.COOLDOWN, "RCT is refused while locked");
            float hp = p.getHealth();
            h.runAtTickTime(t0 + 35, () -> {
                h.assertTrue(p.getHealth() == hp, "no healing while locked");
                // a Black Flash puts Fatigue back to 0 (combat): the lock ends with it
                d.rctFatigue = 0;
                h.runAtTickTime(t0 + 37, () -> {
                    h.assertTrue(d.rctLockUntil <= p.level().getGameTime(), "Fatigue reset by a Black Flash ends the lock");
                    h.assertTrue(Rct.hold(p, true) == Reject.NONE, "RCT works again after the reset");
                    CounterTests.finish(h, p);
                });
            });
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void healsAtRateForCe(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 3);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        p.setHealth(4f);
        float ce0 = d.ce;
        h.assertTrue(Rct.hold(p, true) == Reject.NONE, "RCT starts");
        long t0 = h.getTick();
        h.runAtTickTime(t0 + 22, () -> {
            float healed = p.getHealth() - 4f, spent = ce0 - d.ce;
            h.assertTrue(healed > 3.9f && healed < 4.9f, "Semi-1 heals 4 HP a second, healed " + healed);
            h.assertTrue(Math.abs(spent - 2 * healed) < 0.05f, "2 CE per HP: healed " + healed + " for " + spent);
            h.assertTrue(d.rctFatigue == 1, "a second of healing is 1 Fatigue, got " + d.rctFatigue);
            Rct.hold(p, false);
            h.assertFalse(Rct.holding(p), "releasing H stops RCT");
            CounterTests.finish(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void lowGradeCannotRct(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 2);
        h.assertTrue(Rct.hold(p, true) == Reject.LOCKED, "RCT unlocks at Semi-1");
        h.assertTrue(Rct.cleanse(p) == Reject.LOCKED, "cleanse unlocks at Grade 1");
        CounterTests.finish(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void cleanseClearsEffects(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 4);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        p.addEffect(new MobEffectInstance(MobEffects.POISON, 400, 1));
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 400, 1));
        p.addEffect(new MobEffectInstance(MobEffects.WITHER, 400, 0));
        p.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 400, 0));
        float ce0 = d.ce;
        h.assertTrue(Rct.cleanse(p) == Reject.NONE, "cleanse at Grade 1");
        h.assertFalse(p.hasEffect(MobEffects.POISON) || p.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) || p.hasEffect(MobEffects.WITHER),
                "poison, slowness and wither must be gone");
        h.assertTrue(p.hasEffect(MobEffects.NIGHT_VISION), "other effects stay");
        h.assertTrue(Math.abs(ce0 - d.ce - 80f) < 0.01f, "cleanse costs 80 CE, spent " + (ce0 - d.ce));
        h.assertTrue(Rct.cleanse(p) == Reject.COOLDOWN, "cleanse has a 200-tick cooldown");
        CounterTests.finish(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void burnoutClearOncePerDomain(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 5);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        long now = p.level().getGameTime();
        h.assertTrue(Rct.clearBurnout(p) == Reject.STATE, "nothing to clear without burnout");
        d.burnoutUntil = now + 400;
        float ce0 = d.ce;
        h.assertTrue(Rct.clearBurnout(p) == Reject.NONE, "Special clears burnout");
        h.assertFalse(d.burnedOut(p.level().getGameTime()), "burnout must be gone");
        h.assertTrue(Math.abs(ce0 - d.ce - 100f) < 0.01f, "costs 100 CE, spent " + (ce0 - d.ce));
        // the same domain's burnout again: once per domain
        d.burnoutUntil = now + 400;
        h.assertTrue(Rct.clearBurnout(p) == Reject.COOLDOWN, "once per domain burnout");
        // the next domain's burnout can be cleared
        d.burnoutUntil = now + 900;
        h.assertTrue(Rct.clearBurnout(p) == Reject.NONE, "a new burnout can be cleared");
        ServerPlayer g1 = CastTests.sorcerer(h, "ten_shadows", 4);
        g1.getData(ModAttachments.SORCERER).burnoutUntil = now + 400;
        h.assertTrue(Rct.clearBurnout(g1) == Reject.LOCKED, "only Special clears burnout");
        CounterTests.finish(h, p, g1);
    }
}
