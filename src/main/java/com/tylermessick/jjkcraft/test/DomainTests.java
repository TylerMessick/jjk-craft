package com.tylermessick.jjkcraft.test;

import com.mojang.authlib.GameProfile;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.combat.Freeze;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.data.DomainDef;
import com.tylermessick.jjkcraft.data.JjkRegistries;
import com.tylermessick.jjkcraft.domain.DomainCells;
import com.tylermessick.jjkcraft.domain.DomainInstance;
import com.tylermessick.jjkcraft.domain.DomainManager;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.net.S2CDomainState;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/**
 * M3 acceptance (Build spec section 11): occupants come back to where they entered, the barrier breaks from outside at
 * exactly 120 damage (and not from 120 on the inside), and the burnout after a domain blocks technique moves.
 * Each test has its own batch so no domain catches another test's entities. Bodies stand at relative y 2: the
 * template's stone floor is the block at relative y 1, and an entry spot inside a block is (rightly) moved up. The GameTest server has no
 * jjkcraft:domain dimension, so cells go into the test level (DomainCells' fallback), on the same code path.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DomainTests {
    private DomainTests() {}

    /** GameTestHelper.runAfterDelay can run a step twice in one tick; every delayed step here runs once. */
    static Runnable once(Runnable r) {
        boolean[] ran = {false};
        return () -> {
            if (ran[0]) return;
            ran[0] = true;
            r.run();
        };
    }

    static ServerPlayer caster(GameTestHelper h, String technique, int grade, Vec3 rel) {
        FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "jjk-dom-" + technique)) {
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return false;
            }
        };
        p.setPos(h.absoluteVec(rel));
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.origin = Origin.SORCERER;
        d.gradeIndex = grade;
        d.technique = JjkCraft.id(technique); // set directly: two test casters may share a technique
        d.ce = CeSystem.maxCe(d);
        return p;
    }

    static DomainDef def(GameTestHelper h, String id) {
        DomainDef d = JjkRegistries.domain(h.getLevel().getServer(), id).orElse(null);
        h.assertTrue(d != null, "domain " + id + " missing from the registry");
        return d;
    }

    @GameTest(template = "empty", batch = "domain_return", timeoutTicks = 200)
    public static void occupantsReturnToEntry(GameTestHelper h) {
        ServerPlayer owner = caster(h, "limitless", 4, new Vec3(2.5, 2, 2.5));
        Pig pig = h.spawn(EntityType.PIG, new Vec3(4.5, 2, 3.5));
        pig.setNoAi(true);
        Vec3 ownerEntry = owner.position(), pigEntry = pig.position();
        DomainInstance d = DomainManager.cast(owner, def(h, "unlimited_void"), 4, 0, 0f);
        h.assertTrue(d.phase() == S2CDomainState.CASTING, "the cast must start CASTING, is " + DomainInstance.phaseName(d.phase()));
        h.runAfterDelay(DomainInstance.CAST_T + 2, once(() -> {
            h.assertTrue(d.phase() == S2CDomainState.BUILDING, "after 12t the domain builds, is " + DomainInstance.phaseName(d.phase()));
            DomainCells.Cell cell = d.cell();
            h.assertTrue(cell != null, "a closed domain takes a cell");
            h.assertTrue(d.occupants().contains(pig), "the pig in range is an occupant: " + d.occupants());
            h.assertTrue(cell.box().contains(pig.position()), "the pig is in the cell, at " + pig.position());
            h.assertTrue(cell.box().contains(owner.position()), "the owner is in the cell, at " + owner.position());
            Vec3 relPig = pig.position().subtract(owner.position()), relEntry = pigEntry.subtract(ownerEntry);
            h.assertTrue(relPig.distanceTo(relEntry) < 0.01, "offsets kept: " + relPig + " vs " + relEntry);
            h.assertTrue(d.outerBarrier() != null && d.innerBarrier() != null, "both barrier shells spawned");
            DomainManager.end(d, DomainInstance.End.COMMAND);
            h.assertTrue(d.phase() == S2CDomainState.COLLAPSE, "end collapses, is " + DomainInstance.phaseName(d.phase()));
            h.assertTrue(pig.position().distanceTo(pigEntry) < 0.01, "the pig is back at its entry: " + pig.position() + " vs " + pigEntry);
            h.assertTrue(owner.position().distanceTo(ownerEntry) < 0.01, "the owner is back: " + owner.position() + " vs " + ownerEntry);
            AABB box = cell.box();
            h.runAfterDelay(DomainInstance.COLLAPSE_T + 10, once(() -> {
                h.assertTrue(!cell.wiping(), "the cell is wiped within the collapse");
                int blocks = 0;
                for (int x = (int) box.minX; x < box.maxX; x += 3)
                    for (int y = (int) box.minY; y < box.maxY; y += 3)
                        for (int z = (int) box.minZ; z < box.maxZ; z += 3)
                            if (!h.getLevel().getBlockState(new net.minecraft.core.BlockPos(x, y, z)).isAir()) blocks++;
                h.assertTrue(blocks == 0, "nothing is left in the cell, found " + blocks + " blocks");
                h.assertTrue(h.getLevel().getEntities((Entity) null, box, e -> true).isEmpty(), "no entity is left in the cell");
                h.assertTrue(d.outerBarrier() == null, "the outer shell is gone after the collapse");
                h.succeed();
            }));
        }));
    }

    @GameTest(template = "empty", batch = "domain_barrier", timeoutTicks = 200)
    public static void barrierBreaksFromOutsideAt120(GameTestHelper h) {
        ServerPlayer owner = caster(h, "limitless", 4, new Vec3(2.5, 2, 2.5));
        DomainInstance d = DomainManager.cast(owner, def(h, "unlimited_void"), 4, 0, 0f);
        h.runAfterDelay(DomainInstance.CAST_T + DomainInstance.BUILD_T + 3, once(() -> {
            h.assertTrue(d.phase() == S2CDomainState.ACTIVE, "the domain is ACTIVE, is " + DomainInstance.phaseName(d.phase()));
            long now = h.getLevel().getGameTime();
            // 120 from inside is far from the inside's 400
            DomainManager.hitBarrier(d.innerBarrier(), 120f, null, now);
            h.assertTrue(d.phase() == S2CDomainState.ACTIVE, "120 from inside does not break it");
            DomainManager.hitBarrier(d.outerBarrier(), 119f, null, now);
            h.assertTrue(d.phase() == S2CDomainState.ACTIVE, "119 from outside does not break it");
            h.assertTrue(Math.abs(d.outerHp() - 1f) < 1e-3, "the outside has 1 hp left, has " + d.outerHp());
            h.assertTrue(Math.abs(d.outerBarrier().hpFraction() - 1f / 120f) < 1e-4, "the shell shows its hp fraction");
            DomainManager.hitBarrier(d.outerBarrier(), 1f, null, now);
            h.assertTrue(d.phase() == S2CDomainState.COLLAPSE, "120 from outside breaks it, is " + DomainInstance.phaseName(d.phase()));
            h.assertTrue(d.endReason() == DomainInstance.End.BROKEN, "ended by the broken barrier, " + d.endReason());
            h.assertTrue(Freeze.isFrozen(owner), "a broken barrier stuns the owner");
            SorcererData sd = owner.getData(ModAttachments.SORCERER);
            h.assertTrue(sd.burnedOut(now), "the owner burns out");
            h.runAfterDelay(DomainInstance.STUN_T + 2, once(() -> {
                h.assertTrue(!Freeze.isFrozen(owner), "the stun lasts 40t");
                h.succeed();
            }));
        }));
    }

    @GameTest(template = "empty", batch = "domain_burnout", timeoutTicks = 200)
    public static void burnoutBlocksTechnique(GameTestHelper h) {
        ServerPlayer owner = caster(h, "limitless", 5, new Vec3(2.5, 2, 2.5));
        Reject before = DomainManager.validate(owner);
        h.assertTrue(before == Reject.NONE, "a Special-grade Limitless user with full CE can expand, got " + before);
        DomainInstance d = DomainManager.cast(owner, def(h, "unlimited_void"), 5, 0, 0f);
        h.runAfterDelay(DomainInstance.CAST_T + DomainInstance.BUILD_T + 3, once(() -> {
            h.assertTrue(d.phase() == S2CDomainState.ACTIVE, "ACTIVE, is " + DomainInstance.phaseName(d.phase()));
            d.setRemaining(1);
            h.runAfterDelay(3, once(() -> {
                long now = h.getLevel().getGameTime();
                SorcererData sd = owner.getData(ModAttachments.SORCERER);
                h.assertTrue(d.endReason() == DomainInstance.End.TIMER, "the timer ended it, " + d.endReason());
                long left = sd.burnoutUntil - now;
                h.assertTrue(left > 390 && left <= 400, "Special burnout is 400t, " + left + "t left");
                Reject blue = CastPipeline.press(owner, "x", false, new Vec3(0, 0, 1), -1);
                h.assertTrue(blue == Reject.BURNOUT, "Blue during burnout is refused with BURNOUT, got " + blue);
                Reject again = DomainManager.validate(owner);
                h.assertTrue(again == Reject.BURNOUT, "a second domain during burnout is refused, got " + again);
                CastPipeline.reset(owner);
                h.succeed();
            }));
        }));
    }
}
