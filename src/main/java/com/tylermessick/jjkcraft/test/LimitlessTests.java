package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.BlackFlash;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Hit;
import com.tylermessick.jjkcraft.move.limitless.InfinitySystem;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Executors;
import com.tylermessick.jjkcraft.move.MoveExecutor;
import com.tylermessick.jjkcraft.move.Moves;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * M2 acceptance for Limitless: Infinity stops an arrow a block out (it slows, hangs, and drops when Infinity ends), and
 * stops melee and technique hits; a Black Flash lands through it.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LimitlessTests {
    private LimitlessTests() {}

    private static final Vec3 LOOK = new Vec3(0, 0, -1);

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void infinityStopsArrow(GameTestHelper h) {
        ServerPlayer p = CastTests.sorcerer(h, "limitless", 5);
        // up in the air above the test plot, so the arrow's 7-block run crosses nothing of a neighbouring test
        p.setPos(h.absoluteVec(new Vec3(2.5, 11, 2.5)));
        Reject r = CastPipeline.press(p, "z", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Infinity should switch on, got " + r);
        h.assertTrue(InfinitySystem.active(p), "Infinity holder must be active after the toggle");
        h.assertTrue(p.getData(ModAttachments.SORCERER).infinityOn, "SorcererData.infinityOn must be set");

        // an arrow fired straight at the chest from 7 blocks
        Vec3 chest = p.position().add(0, 1.2, 0);
        Arrow arrow = new Arrow(EntityType.ARROW, h.getLevel());
        arrow.setPos(chest.add(0, 0.2, -7));
        arrow.setDeltaMovement(0, 0, 1.6);
        h.getLevel().addFreshEntity(arrow);

        h.runAtTickTime(30, () -> {
            AABB body = p.getBoundingBox();
            double gap = Math.sqrt(body.distanceToSqr(arrow.position()));
            h.assertTrue(arrow.isAlive(), "the arrow should still exist, hanging in the air");
            h.assertTrue(arrow.getDeltaMovement().length() < 0.05, "the arrow must have stopped, speed " + arrow.getDeltaMovement().length()
                    + " at gap " + gap);
            h.assertTrue(arrow.getZ() < body.minZ, "the arrow must stop in front of the body, z " + arrow.getZ() + " vs " + body.minZ);
            h.assertTrue(gap > 0.6 && gap < 1.5, "the arrow should hang about 1 block out, gap " + gap);
            h.assertTrue(arrow.getY() > p.getY() + 0.8, "the arrow must hang in the air, not fall, y " + (arrow.getY() - p.getY()));
            h.assertTrue(InfinitySystem.holding(p) >= 1, "Infinity should be holding the arrow");
            // switching off (here through the cleanup a technique change or logout runs) lets it go: it drops
            CastPipeline.cleanup(p, false);
        });
        h.runAtTickTime(40, () -> {
            h.assertFalse(InfinitySystem.active(p), "Infinity should be off after cleanup");
            h.assertFalse(arrow.isNoGravity(), "a released arrow falls again");
            h.assertTrue(arrow.getDeltaMovement().y < 0, "a released arrow drops, vy " + arrow.getDeltaMovement().y);
            arrow.discard();
            CastTests.done(h, p);
        });
    }

    /**
     * Infinity on a sturdy mob (the system takes any LivingEntity; the real infinity_field executor switches it on), so
     * damage reaches it without PvP rules or a fake player's spawn protection in the way.
     */
    @GameTest(template = "empty", timeoutTicks = 80)
    public static void blackFlashBypassesInfinity(GameTestHelper h) {
        ServerPlayer striker = CastTests.sorcerer(h, "straw_doll", 5);
        SorcererData sd = striker.getData(ModAttachments.SORCERER);
        sd.reinforcing = true;
        IronGolem golem = h.spawn(EntityType.IRON_GOLEM, 2, 1, 3);
        golem.setNoAi(true);
        striker.setPos(golem.position().add(0, 0, -1.6));
        MoveDef inf = Moves.get(h.getLevel().registryAccess(), "infinity").orElseThrow();
        Ctx ctx = new Ctx(golem, inf, LOOK, -1, false, 7);
        MoveExecutor ex = Executors.create("infinity_field");
        h.assertTrue(ex != null && !Executors.isPlaceholder("infinity_field"), "infinity_field must be the real executor");
        ex.start(ctx);
        h.assertTrue(InfinitySystem.active(golem), "Infinity must be on for the golem");
        float hp = golem.getHealth();
        // a punch, an arrow and an untagged technique hit all stop at the shell
        golem.invulnerableTime = 0;
        golem.hurt(golem.damageSources().playerAttack(striker), 6f);
        golem.invulnerableTime = 0;
        golem.hurt(golem.damageSources().arrow(new Arrow(EntityType.ARROW, h.getLevel()), striker), 5f);
        h.assertTrue(golem.getHealth() == hp, "melee and arrows must not pass Infinity, hp " + golem.getHealth() + " of " + hp);
        h.assertTrue(Hit.strike(striker, null, golem, 5f, List.of()) == 0f, "an untagged technique hit must not pass Infinity");
        // tagged hits pass: soul is in Infinity's bypass list
        float soul = Hit.strike(striker, null, golem, 2f, List.of(Hit.SOUL));
        h.assertTrue(soul > 0f, "a soul hit bypasses Infinity, dealt " + soul);
        float before = golem.getHealth();
        // the Black Flash itself: damage queued to the cinematic's impact mark, then it lands through Infinity
        BlackFlash.trigger(striker, golem, 8f, 1);
        h.runAtTickTime(24, () -> {
            h.assertTrue(InfinitySystem.active(golem), "Infinity was still on when the Black Flash landed");
            h.assertTrue(golem.getHealth() < before - 4f, "Black Flash must land through Infinity: hp " + golem.getHealth() + " was " + before);
            ex.stop(ctx, MoveExecutor.StopReason.CLEANUP);
            h.assertFalse(InfinitySystem.active(golem), "stopping the toggle switches Infinity off");
            golem.discard();
            sd.reinforcing = false;
            CastTests.done(h, striker);
        });
    }
}
