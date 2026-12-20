package com.tylermessick.jjkcraft.test;

import com.tylermessick.jjkcraft.JjkCraft;
import com.tylermessick.jjkcraft.core.Awakening;
import com.tylermessick.jjkcraft.core.CeSystem;
import com.tylermessick.jjkcraft.core.ModAttachments;
import com.tylermessick.jjkcraft.core.Origin;
import com.tylermessick.jjkcraft.core.SorcererData;
import com.tylermessick.jjkcraft.core.TechniqueHolders;
import com.tylermessick.jjkcraft.data.MoveDef;
import com.tylermessick.jjkcraft.move.CastPipeline;
import com.tylermessick.jjkcraft.move.CastPipeline.Reject;
import com.tylermessick.jjkcraft.move.Ctx;
import com.tylermessick.jjkcraft.move.Moves;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import com.mojang.authlib.GameProfile;
import net.minecraft.world.damagesource.DamageSource;
import net.neoforged.neoforge.common.util.FakePlayer;
import java.util.UUID;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M2 acceptance: the cast pipeline refuses casts on cooldown and short of CE, and refunds half the CE on an interrupt. */
@GameTestHolder(JjkCraft.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CastTests {
    private CastTests() {}

    private static final Vec3 LOOK = new Vec3(0, 0, 1);

    /**
     * A test server player holding {@code technique} at {@code grade}, CE full. A NeoForge fake player (packets go
     * nowhere, no login, so Epic Fight's login sync is not triggered) that can still take damage.
     */
    static ServerPlayer sorcerer(GameTestHelper h, String technique, int grade) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), "jjk-test-" + technique);
        ServerPlayer p = new FakePlayer(h.getLevel(), profile) {
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return false;
            }
        };
        p.setPos(h.absoluteVec(new Vec3(2.5, 1, 2.5)));
        try { // a new player is spawn-invulnerable for 60 ticks and a FakePlayer never ticks it down
            var f = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            f.setAccessible(true);
            f.setInt(p, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        SorcererData d = p.getData(ModAttachments.SORCERER);
        d.origin = Origin.SORCERER;
        d.gradeIndex = grade;
        Awakening.setTechnique(p, d, JjkCraft.id(technique));
        d.ce = CeSystem.maxCe(d);
        return p;
    }

    /** Lets the cast pipeline tick this test player's running casts (a FakePlayer is not in the server's player list). */
    static ServerPlayer live(ServerPlayer p) {
        CastPipeline.TEST_PLAYERS.put(p.getUUID(), p);
        return p;
    }

    static void done(GameTestHelper h, ServerPlayer p) {
        CastPipeline.TEST_PLAYERS.remove(p.getUUID());
        CastPipeline.reset(p);
        TechniqueHolders.get(p.server).release(p.getUUID());
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectsOnCooldown(GameTestHelper h) {
        ServerPlayer p = sorcerer(h, "limitless", 5);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        MoveDef blue = Moves.get(p.registryAccess(), "blue").orElse(null);
        h.assertTrue(blue != null, "move blue missing from the registry");
        Reject first = CastPipeline.press(p, "x", false, LOOK, -1);
        h.assertTrue(first == Reject.NONE, "first Blue should cast, got " + first);
        long now = p.level().getGameTime();
        Long ready = d.cooldowns.get(Moves.key(blue));
        h.assertTrue(ready != null && ready == now + blue.cooldownT(), "cooldown must be set to now + cooldown_t, got " + ready);
        float ce = d.ce;
        Reject second = CastPipeline.press(p, "x", false, LOOK, -1);
        h.assertTrue(second == Reject.COOLDOWN, "second Blue inside the cooldown must be refused with COOLDOWN, got " + second);
        h.assertTrue(d.ce == ce, "a refused cast must not spend CE");
        // once the cooldown has passed the same move casts again
        d.cooldowns.put(Moves.key(blue), now);
        CastPipeline.reset(p);
        h.assertTrue(CastPipeline.press(p, "x", false, LOOK, -1) == Reject.NONE, "Blue should cast again after its cooldown");
        done(h, p);
    }

    @GameTest(template = "empty")
    public static void rejectsLowCe(GameTestHelper h) {
        ServerPlayer p = sorcerer(h, "limitless", 5);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        MoveDef red = Moves.get(p.registryAccess(), "red").orElseThrow();
        float cost = Moves.cost(d, red);
        h.assertTrue(cost > 0, "Red must cost CE");
        d.ce = cost - 1f;
        Reject r = CastPipeline.press(p, "c", false, LOOK, -1);
        h.assertTrue(r == Reject.LOW_CE, "Red with " + d.ce + " CE (needs " + cost + ") must be refused with LOW_CE, got " + r);
        h.assertTrue(d.ce == cost - 1f, "a refused cast must not spend CE");
        h.assertTrue(!d.cooldowns.containsKey(Moves.key(red)), "a refused cast must not start the cooldown");
        h.assertTrue(CastPipeline.phase(p) == null, "a refused cast leaves the caster idle");
        // a toggle needs at least one tick of drain
        d.ce = 0f;
        Reject t = CastPipeline.press(p, "z", false, LOOK, -1);
        h.assertTrue(t == Reject.LOW_CE, "Infinity at 0 CE must be refused, got " + t);
        done(h, p);
    }

    @GameTest(template = "empty")
    public static void refundOnInterrupt(GameTestHelper h) {
        ServerPlayer p = sorcerer(h, "limitless", 5);
        SorcererData d = p.getData(ModAttachments.SORCERER);
        MoveDef red = Moves.get(p.registryAccess(), "red").orElseThrow();
        float before = d.ce;
        float cost = Moves.cost(d, red);
        Reject r = CastPipeline.press(p, "c", false, LOOK, -1);
        h.assertTrue(r == Reject.NONE, "Red should start charging, got " + r);
        h.assertTrue(CastPipeline.phase(p) == Ctx.Phase.CHARGING, "Red is a charge move, phase was " + CastPipeline.phase(p));
        h.assertTrue(Math.abs(d.ce - (before - cost)) < 0.01f, "charging Red spends its cost up front");
        // a small hit does not interrupt
        p.hurt(p.damageSources().fellOutOfWorld(), p.getMaxHealth() * 0.1f);
        h.assertTrue(CastPipeline.phase(p) == Ctx.Phase.CHARGING, "a 10% hit must not interrupt the charge");
        // a big one (cumulative 25%+ of max HP while charging) does
        p.invulnerableTime = 0;
        p.hurt(p.damageSources().fellOutOfWorld(), p.getMaxHealth() * 0.2f);
        h.assertTrue(CastPipeline.phase(p) == null, "taking 25%+ of max HP while charging must interrupt, phase " + CastPipeline.phase(p));
        float expected = before - cost + cost * CastPipeline.INTERRUPT_REFUND;
        h.assertTrue(Math.abs(d.ce - expected) < 0.01f, "interrupt refunds 50% of the CE: expected " + expected + ", got " + d.ce);
        done(h, p);
    }
}
