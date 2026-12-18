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
import net.minecraft.world.entity.monster.Zombie;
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

        float hp = p.getHealth();
        h.runAtTickTime(30, () -> {
            AABB body = p.getBoundingBox();
            double gap = Math.sqrt(body.distanceToSqr(arrow.position()));
            h.assertTrue(arrow.isAlive(), "the arrow should still exist, hanging in the air");
            h.assertTrue(arrow.getDeltaMovement().length() < 0.05, "the arrow must have stopped, speed " + arrow.getDeltaMovement().length());
            h.assertTrue(arrow.getZ() < body.minZ, "the arrow must stop in front of the body, z " + arrow.getZ() + " vs " + body.minZ);
            h.assertTrue(gap > 0.6 && gap < 1.5, "the arrow should hang about 1 block out, gap " + gap);
            h.assertTrue(arrow.getY() > p.getY() + 0.8, "the arrow must hang in the air, not fall, y " + (arrow.getY() - p.getY()));
            h.assertTrue(InfinitySystem.holding(p) >= 1, "Infinity should be holding the arrow");
            // the damage paths are closed too: an arrow hit and a mob's punch do nothing
            Zombie z = h.spawn(EntityType.ZOMBIE, 1, 1, 1);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().arrow(arrow, null), 5f);
            p.invulnerableTime = 0;
            p.hurt(p.damageSources().mobAttack(z), 4f);
            h.assertTrue(p.getHealth() == hp, "Infinity must stop arrow and melee damage, hp " + p.getHealth() + " of " + hp);
            float dealt = Hit.strike(z, null, p, 6f, List.of());
            h.assertTrue(dealt == 0f, "Infinity must stop a technique hit without a bypass tag, dealt " + dealt);
            z.discard();
            // switching off (here through the cleanup a technique change or logout runs) lets it go: it drops
            CastPipeline.cleanup(p, false);
        });
        h.runAtTickTime(42, () -> {
            h.assertFalse(InfinitySystem.active(p), "Infinity should be off");
            h.assertFalse(arrow.isNoGravity(), "a released arrow falls again");
            h.assertTrue(arrow.getY() < p.getY() + 1.4 || arrow.getDeltaMovement().y < 0, "a released arrow drops");
            arrow.discard();
            CastTests.done(h, p);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void blackFlashBypassesInfinity(GameTestHelper h) {
        ServerPlayer gojo = CastTests.sorcerer(h, "limitless", 5);
        ServerPlayer striker = CastTests.sorcerer(h, "straw_doll", 5);
        striker.setPos(gojo.position().add(0, 0, -1.6));
        SorcererData sd = striker.getData(ModAttachments.SORCERER);
        sd.reinforcing = true;
        gojo.tickCount = striker.tickCount = 400; // past respawn protection, so PvP technique damage counts
        h.assertTrue(CastPipeline.press(gojo, "z", false, LOOK, -1) == Reject.NONE, "Infinity should switch on");
        float hp = gojo.getHealth();
        // a plain punch and an untagged technique hit stop at the shell
        gojo.invulnerableTime = 0;
        gojo.hurt(gojo.damageSources().playerAttack(striker), 6f);
        h.assertTrue(gojo.getHealth() == hp, "a normal punch must not pass Infinity, hp " + gojo.getHealth());
        h.assertTrue(Hit.strike(striker, null, gojo, 5f, List.of()) == 0f, "an untagged technique hit must not pass Infinity");
        // tagged hits pass: soul and black_flash are in Infinity's bypass list
        float soul = Hit.strike(striker, null, gojo, 2f, List.of(Hit.SOUL));
        h.assertTrue(soul > 0f, "a soul hit bypasses Infinity, dealt " + soul);
        float before = gojo.getHealth();
        // the Black Flash itself: damage queued to the cinematic's impact mark, then it lands through Infinity
        BlackFlash.trigger(striker, gojo, 8f, 1);
        h.runAtTickTime(20, () -> {
            h.assertTrue(InfinitySystem.active(gojo), "Infinity was still on when the Black Flash landed");
            h.assertTrue(gojo.getHealth() < before - 1f, "Black Flash must land through Infinity: hp " + gojo.getHealth() + " was " + before);
            sd.reinforcing = false;
            CastPipeline.reset(striker);
            com.tylermessick.jjkcraft.core.TechniqueHolders.get(striker.server).release(striker.getUUID());
            CastTests.done(h, gojo);
        });
    }
}
