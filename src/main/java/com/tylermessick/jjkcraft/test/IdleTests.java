package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.domain.Counters;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.Moves;
import com.tylermessick.jjkcraft.move.idle.SoulTouchAura;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * M5 Idle Transfiguration: Soul Touch ignores armor; the technique's passive halves anything that does not hit the
 * soul; Self-Embodiment of Perfection's sure-hit stacks and transfigures at five, never touches its owner, and Domain
 * Amplification blocks it.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IdleTests {
    private IdleTests() {}

    @GameTest(template = "empty", timeoutTicks = 60)
    public static void soulTouchIgnoresArmor(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "idle_transfiguration", 1);
        p.setPos(h.absoluteVec(new Vec3(2.5, 1, 0.5)));
        p.setYRot(0);
        p.setXRot(0);
        CastPipeline.TEST_PLAYERS.put(p.getUUID(), p);
        Zombie z = h.spawn(EntityType.ZOMBIE, new BlockPos(2, 1, 2));
        z.setNoAi(true);
        z.getAttribute(Attributes.ARMOR).setBaseValue(30);
        z.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
        z.setHealth(60);
        float[] hp0 = {0};
        float expected = Hit.scaled(p, Moves.get(p.registryAccess(), "soul_touch").orElseThrow(), z, 10f);
        h.runAtTickTime(2, () -> {
            hp0[0] = z.getHealth();
            Reject r = CastPipeline.press(p, "z", false, new Vec3(0, 0, 1), -1);
            h.assertTrue(r == Reject.NONE, "Soul Touch should cast, got " + r);
        });
        h.runAtTickTime(20, () -> {
            float lost = hp0[0] - z.getHealth();
            h.assertTrue(lost >= expected * 0.95f, "Soul Touch ignores 30 armor: expected about " + expected + ", lost " + lost);
            var slow = z.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            h.assertTrue(slow != null && slow.getAmplifier() == 1, "and gives slowness II, got " + slow);
            CastPipeline.TEST_PLAYERS.remove(p.getUUID());
            z.discard();
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void idlePassiveHalvesNonSoul(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "idle_transfiguration", 1);
        Zombie z = h.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 1));
        z.setNoAi(true);
        float hp = p.getHealth();
        p.hurt(h.getLevel().damageSources().generic(), 6f);
        float plain = hp - p.getHealth();
        h.assertTrue(Math.abs(plain - 3f) < 0.05f, "a plain hit on an Idle Transfiguration user is halved: 6 -> " + plain);
        p.setHealth(p.getMaxHealth());
        p.invulnerableTime = 0;
        float hp2 = p.getHealth();
        Hit.strike(z, null, p, 6f, List.of(Hit.SOUL, Hit.RAW));
        float soul = hp2 - p.getHealth();
        h.assertTrue(Math.abs(soul - 6f) < 0.05f, "a soul hit lands in full: 6 -> " + soul);
        z.discard();
        CastTests.done(h, p);
    }

    @GameTest(template = "empty", timeoutTicks = 40)
    public static void perfectionSureHitTransfiguresAtFiveStacks(GameTestHelper h) {
        ServerPlayer owner = CastTests.sorcerer(h, "idle_transfiguration", 4);
        IronGolem g = h.spawn(EntityType.IRON_GOLEM, new BlockPos(3, 1, 3));
        g.setNoAi(true);
        long now = h.getLevel().getGameTime();
        DomainContentTests.View v = new DomainContentTests.View(DomainContentTests.def(h, "self_embodiment_of_perfection"), owner, h.getLevel(),
                h.absoluteVec(new Vec3(2.5, 1, 2.5)), 12, now, now + 400);
        h.assertTrue(v.sureHit() instanceof SoulTouchAura, "soul_touch_aura must be registered for Self-Embodiment of Perfection");
        v.sureHit().start(v, v.params());
        float mine = owner.getHealth();
        v.sureHit().apply(v, owner, v.params());
        h.assertTrue(owner.getHealth() == mine && SoulTouchAura.stacks(owner) == 0, "the owner is immune to its own sure-hit");
        for (int i = 0; i < 4; i++) {
            g.invulnerableTime = 0;
            v.sureHit().apply(v, g, v.params());
        }
        h.assertTrue(g.isAlive() && SoulTouchAura.stacks(g) == 4, "four soul touches stack to 4, stacks " + SoulTouchAura.stacks(g) + " alive " + g.isAlive());
        var slow = g.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
        h.assertTrue(slow != null && slow.getAmplifier() == 3, "slowness stacks with the touches, got " + slow);
        h.assertTrue(g.getHealth() <= g.getMaxHealth() - 4 * 8 * 0.9f, "each touch is 8 HP through armor, health " + g.getHealth());
        v.sureHit().apply(v, g, v.params());
        h.assertTrue(!g.isAlive() || g.isDeadOrDying(), "at 5 stacks a mob is transfigured and dies");
        // Domain Amplification fully blocks the sure-hit (the core asks Counters before every apply)
        ServerPlayer amp = CastTests.sorcerer(h, "ten_shadows", 3);
        amp.getData(ModAttachments.SORCERER).amplificationOn = true;
        h.assertTrue(Counters.blocksSureHit(amp, owner), "Domain Amplification blocks Self-Embodiment of Perfection");
        amp.getData(ModAttachments.SORCERER).amplificationOn = false;
        v.sureHit().stop(v, v.params());
        CastPipeline.reset(amp);
        com.tylermessick.jjkcraft.core.TechniqueHolders.get(amp.server).release(amp.getUUID());
        CastTests.done(h, owner);
    }
}
