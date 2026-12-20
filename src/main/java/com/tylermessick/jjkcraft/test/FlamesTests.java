package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.flames.AreaDot;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * M5 Disaster Flames: the kit's fire ignores Fire Resistance (Flame Breath held on a body that has it), and Coffin of the
 * Iron Mountain's sure-hit burns every occupant through Fire Resistance but never its owner.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FlamesTests {
    private FlamesTests() {}

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void flameBreathIgnoresFireResistance(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "disaster_flames", 2);
        p.setPos(h.absoluteVec(new Vec3(2.5, 1, 0.5)));
        p.setYRot(0);
        p.setXRot(0);
        CastPipeline.TEST_PLAYERS.put(p.getUUID(), p);
        IronGolem golem = h.spawn(EntityType.IRON_GOLEM, new BlockPos(2, 1, 3));
        golem.setNoAi(true);
        golem.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 400, 0));
        float[] hp0 = {0};
        h.runAtTickTime(2, () -> {
            hp0[0] = golem.getHealth();
            Reject r = CastPipeline.press(p, "c", true, new Vec3(0, 0, 1), -1);
            h.assertTrue(r == Reject.NONE, "Flame Breath should start, got " + r);
        });
        h.runAtTickTime(28, () -> {
            float lost = hp0[0] - golem.getHealth();
            h.assertTrue(golem.hasEffect(MobEffects.FIRE_RESISTANCE), "the golem still has Fire Resistance");
            h.assertTrue(lost >= 2.5f, "a second of Flame Breath must burn through Fire Resistance (about 4 HP), lost " + lost);
            CastPipeline.release(p, "c");
        });
        h.runAtTickTime(36, () -> {
            h.assertTrue(CastPipeline.phase(p) == null || CastPipeline.phase(p) != com.tylermessick.jjkcraft.move.Ctx.Phase.ACTIVE,
                    "releasing the key ends the breath");
            CastPipeline.TEST_PLAYERS.remove(p.getUUID());
            golem.discard();
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void coffinSureHitBurnsOccupantsNotOwner(GameTestHelper h) {
        ServerPlayer owner = CastTests.sorcerer(h, "disaster_flames", 4);
        Zombie z = h.spawn(EntityType.ZOMBIE, new BlockPos(3, 1, 3));
        z.setNoAi(true);
        z.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 400, 0));
        long now = h.getLevel().getGameTime();
        DomainContentTests.View v = new DomainContentTests.View(DomainContentTests.def(h, "coffin_of_the_iron_mountain"), owner, h.getLevel(),
                h.absoluteVec(new Vec3(2.5, 1, 2.5)), 12, now, now + 400);
        h.assertTrue(v.sureHit() instanceof AreaDot, "area_dot must be registered for Coffin of the Iron Mountain");
        v.sureHit().start(v, v.params());
        float hp = z.getHealth(), mine = owner.getHealth();
        float expected = Hit.scaled(owner, null, z, 7f);
        v.sureHit().apply(v, z, v.params());
        v.sureHit().apply(v, owner, v.params());
        h.assertTrue(hp - z.getHealth() >= expected * 0.95f, "the sure-hit burns through Fire Resistance: expected about " + expected + ", lost " + (hp - z.getHealth()));
        h.assertTrue(z.getRemainingFireTicks() > 0, "and sets the occupant ablaze");
        h.assertTrue(owner.getHealth() == mine && owner.getRemainingFireTicks() <= 0, "the owner is never touched by its own domain");
        v.sureHit().stop(v, v.params());
        z.discard();
        CastTests.done(h, owner);
    }
}
