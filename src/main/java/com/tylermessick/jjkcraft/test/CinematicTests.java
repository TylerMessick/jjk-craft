package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.cinematic.CinematicData;
import com.tylermessick.jjkcraft.cinematic.CinematicLock;
import com.tylermessick.jjkcraft.combat.Freeze;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** M1 acceptance: the Cinematic Lock queues damage to the impact mark, and PvP cinematics are SHORT and capped. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CinematicTests {
    private CinematicTests() {}

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void lockAppliesDamageAtImpactMark(GameTestHelper h) {
        var z = h.spawn(EntityType.HUSK, new BlockPos(2, 1, 2));
        z.setNoAi(true);
        Player caster = h.makeMockPlayer(GameType.SURVIVAL);
        float max = z.getMaxHealth();
        CinematicData data = CinematicData.get("test/impact").orElse(null);
        h.assertTrue(data != null, "test cinematic missing");
        CinematicLock.Active a = CinematicLock.begin("test/impact", caster, List.of(z),
                () -> z.hurt(z.damageSources().generic(), 5f));
        h.assertTrue(a != null && a.mode == CinematicLock.Mode.FULL, "a PvE cinematic plays FULL");
        h.assertTrue(a.impactAt == 10, "impact mark at 0.5 s = 10t, got " + a.impactAt);
        h.runAtTickTime(3, () -> {
            z.hurt(z.damageSources().generic(), 4f); // ordinary damage during the lock is ignored
            h.assertTrue(z.getHealth() == max, "locked participant took non-cinematic damage");
            h.assertTrue(Freeze.isLocked(z), "target must be locked during the cinematic");
        });
        h.runAtTickTime(8, () -> h.assertTrue(z.getHealth() == max, "damage landed before the impact mark"));
        h.runAtTickTime(14, () -> h.assertTrue(z.getHealth() == max - 5f, "queued damage missing after impact, hp=" + z.getHealth()));
        h.runAtTickTime(40, () -> {
            h.assertFalse(Freeze.isLocked(z), "lock must release after the cinematic");
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void pvpForcesShort(GameTestHelper h) {
        Player caster = h.makeMockPlayer(GameType.SURVIVAL);
        Player other = h.makeMockPlayer(GameType.SURVIVAL);
        var z = h.spawn(EntityType.HUSK, new BlockPos(2, 1, 2));
        long now = h.getLevel().getGameTime();
        h.assertTrue(CinematicLock.mode(caster, List.<Entity>of(caster, other), now, "full") == CinematicLock.Mode.SHORT,
                "a player participant forces SHORT");
        h.assertTrue(CinematicLock.mode(caster, List.<Entity>of(caster, z), now, "full") == CinematicLock.Mode.FULL,
                "PvE stays FULL");
        h.assertTrue(CinematicLock.mode(caster, List.<Entity>of(caster, z), now, "off") == CinematicLock.Mode.OFF, "server cap off");
        CinematicLock.Active a = CinematicLock.begin("test/long", caster, List.of(other), () -> {});
        h.assertTrue(a != null && a.mode == CinematicLock.Mode.SHORT, "PvP cinematic must be SHORT");
        h.assertTrue(a.endAt <= CinematicLock.PVP_MAX_T, "PvP cinematic capped at 50t, got " + a.endAt);
        // FULL once per 900t per caster: a second PvE cinematic right away is SHORT
        CinematicLock.Active b = CinematicLock.begin("test/impact", other, List.of(z), () -> {});
        h.assertTrue(b != null && b.mode == CinematicLock.Mode.FULL, "first PvE cinematic for this caster is FULL");
        h.assertTrue(CinematicLock.mode(other, List.<Entity>of(other, z), now, "full") == CinematicLock.Mode.SHORT,
                "FULL plays once per 900t per caster");
        h.succeed();
    }
}
