package com.tylermessick.jjkcraft.test;

import com.mojang.authlib.GameProfile;
import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.boss.DisasterBoss;
import com.tylermessick.jjkcraft.boss.Patchwork;
import com.tylermessick.jjkcraft.boss.RerollToken;
import com.tylermessick.jjkcraft.boss.Rootmaw;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.entity.curse.CurseEntities;
import com.tylermessick.jjkcraft.move.Hit;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * M6 acceptance (Build spec section 10): BossTests.phaseChangeAtThreshold per boss and BossTests.scalesWithPlayers. Plus
 * Rootmaw's bark turning plain hits, Patchwork's soul resistance, and the signature drops.
 */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BossTests {
    private BossTests() {}

    static DisasterBoss spawn(GameTestHelper h, String id) {
        DisasterBoss b = (DisasterBoss) CurseEntities.type(id).create(h.getLevel());
        Vec3 at = h.absoluteVec(new Vec3(2.5, 1, 2.5));
        b.moveTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(b);
        return b;
    }

    /** Phase 2 starts at 2/3 HP and Phase 3 at 1/3, each with the change (no damage taken while it plays). */
    static void phases(GameTestHelper h, String id, float hp) {
        DisasterBoss b = spawn(h, id);
        h.runAfterDelay(3, () -> {
            h.assertTrue(Math.abs(b.getMaxHealth() - hp) < 0.5f, id + " max HP should be " + hp + " alone, got " + b.getMaxHealth());
            b.setHealth(b.getMaxHealth() * 0.68f);
        });
        h.runAfterDelay(50, () -> h.assertTrue(b.phase() == 1, id + " still Phase 1 above 2/3"));
        h.runAfterDelay(52, () -> b.setHealth(b.getMaxHealth() * 0.65f));
        h.runAfterDelay(56, () -> {
            h.assertTrue(b.phase() == 2 && b.inPhaseChange(), id + " Phase 2 starts at 2/3 HP with its change");
            float now = b.getHealth();
            b.invulnerableTime = 0;
            b.hurt(h.getLevel().damageSources().magic(), 20);
            h.assertTrue(b.getHealth() == now, id + " takes no damage during the phase change");
            b.finishPhase();
            b.setHealth(b.getMaxHealth() * 0.34f);
        });
        h.runAfterDelay(60, () -> h.assertTrue(b.phase() == 2, id + " still Phase 2 above 1/3"));
        h.runAfterDelay(62, () -> b.setHealth(b.getMaxHealth() * 0.32f));
        h.runAfterDelay(66, () -> {
            h.assertTrue(b.phase() == 3 && b.inPhaseChange(), id + " Phase 3 starts at 1/3 HP");
            CinematicLock.stop(b);
            b.discard();
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "bosses")
    public static void phaseChangeAtThresholdRootmaw(GameTestHelper h) { phases(h, "rootmaw", 600); }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "bosses")
    public static void phaseChangeAtThresholdTidewyrm(GameTestHelper h) { phases(h, "tidewyrm", 700); }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "bosses")
    public static void phaseChangeAtThresholdCindercrown(GameTestHelper h) { phases(h, "cindercrown", 650); }

    @GameTest(template = "empty", timeoutTicks = 200, batch = "bosses")
    public static void phaseChangeAtThresholdPatchwork(GameTestHelper h) { phases(h, "patchwork", 600); }

    /** HP +60% per extra player within 48 blocks, keeping the fraction; players further off do not count. */
    @GameTest(template = "empty", timeoutTicks = 120, batch = "bosses")
    public static void scalesWithPlayers(GameTestHelper h) {
        DisasterBoss b = spawn(h, "tidewyrm");
        List<FakePlayer> ps = new ArrayList<>();
        h.runAfterDelay(3, () -> {
            b.setHealth(b.getMaxHealth() * 0.5f);
            for (int i = 0; i < 3; i++) {
                FakePlayer p = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "jjk-boss" + i));
                p.setPos(h.absoluteVec(new Vec3(1.5 + i, 1, i == 2 ? 70 : 4.5)));   // the third stands 70 blocks off
                DisasterBoss.TEST_FIGHTERS.put(p.getUUID(), p);
                ps.add(p);
            }
            b.updateBar();
        });
        h.runAfterDelay(6, () -> {
            try {
                h.assertTrue(b.fighters().size() == 2, "two players within 48 blocks, got " + b.fighters().size());
                h.assertTrue(Math.abs(b.effectiveMaxHp() - DisasterBoss.scaledHp(700, 2)) < 0.5f, "one extra player: 700 * 1.6, got " + b.effectiveMaxHp());
                h.assertTrue(Math.abs(b.getHealth() / b.getMaxHealth() - 0.5f) < 0.01f, "the HP fraction is kept");
                b.finishSpawn();
                float before = b.getHealth();
                b.invulnerableTime = 0;
                b.hurt(h.getLevel().damageSources().magic(), 16);
                h.assertTrue(Math.abs(before - b.getHealth() - 10) < 0.3f, "16 damage counts as 10 against 1.6x HP: lost " + (before - b.getHealth()));
                h.assertTrue(Math.abs(DisasterBoss.scaledHp(600, 4) - 1680f) < 0.5f, "three extra players: +180%");
            } finally {
                ps.forEach(p -> DisasterBoss.TEST_FIGHTERS.remove(p.getUUID()));
                b.discard();
            }
            h.succeed();
        });
    }

    /** Rootmaw's bark: plain hits do 35% until a soul hit cracks a plate; Patchwork halves non-soul hits. */
    @GameTest(template = "empty", timeoutTicks = 120, batch = "bosses")
    public static void barkAndSoulResistance(GameTestHelper h) {
        Rootmaw r = (Rootmaw) spawn(h, "rootmaw");
        Patchwork pw = (Patchwork) spawn(h, "patchwork");
        h.runAfterDelay(DisasterBoss.SPAWN_T + 4, () -> {
            float before = r.getHealth();
            r.invulnerableTime = 0;
            r.hurt(h.getLevel().damageSources().magic(), 20);
            h.assertTrue(Math.abs(before - r.getHealth() - 20 * Rootmaw.BARK_FACTOR) < 0.6f, "bark turns a plain hit to 35%: lost " + (before - r.getHealth()));
            int plates = r.plates();
            r.invulnerableTime = 0;
            Hit.strike(null, null, r, 10, List.of(Hit.SOUL));
            h.assertTrue(r.plates() == plates - 1, "a soul hit cracks a plate");
            float p0 = pw.getHealth();
            pw.invulnerableTime = 0;
            pw.hurt(h.getLevel().damageSources().magic(), 20);
            h.assertTrue(Math.abs(p0 - pw.getHealth() - 20 * Patchwork.SOUL_RESIST) < 0.6f, "Patchwork halves a non-soul hit: lost " + (p0 - pw.getHealth()));
            r.discard();
            pw.discard();
            h.succeed();
        });
    }

    /** Cindercrown drops a Reroll Token set to Disaster Flames (and the finger the ledger holds for it). */
    @GameTest(template = "empty", timeoutTicks = 160, batch = "bosses")
    public static void dropsRerollToken(GameTestHelper h) {
        DisasterBoss b = spawn(h, "cindercrown");
        h.runAfterDelay(4, b::kill);
        h.runAfterDelay(80, () -> {
            var items = h.getLevel().getEntitiesOfClass(ItemEntity.class, b.getBoundingBox().inflate(6));
            boolean token = items.stream().anyMatch(i -> "disaster_flames".equals(RerollToken.technique(i.getItem())));
            h.assertTrue(token, "a Reroll Token (Disaster Flames) dropped: " + items.stream().map(i -> i.getItem().toString()).toList());
            items.forEach(ItemEntity::discard);
            h.succeed();
        });
    }
}
